package io.github.tehcmanmax.stateris

import io.github.tehcmanmax.stateris.domain.model.BackupAlert
import io.github.tehcmanmax.stateris.domain.model.BackupAsset
import io.github.tehcmanmax.stateris.domain.model.BackupIntegrity
import io.github.tehcmanmax.stateris.domain.model.BackupPayload
import io.github.tehcmanmax.stateris.domain.model.BackupPortfolio
import io.github.tehcmanmax.stateris.domain.model.BackupTransaction
import io.github.tehcmanmax.stateris.domain.model.BackupWallet
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class BackupIntegrityTest {

    private val json = Json {
        ignoreUnknownKeys = true
        prettyPrint = true
        encodeDefaults = true
    }

    private fun samplePayload(): BackupPayload = BackupPayload(
        schemaVersion = BackupIntegrity.CURRENT_BACKUP_SCHEMA_VERSION,
        exportedAtIso = "2026-12-21T00:00:00Z",
        appVersion = "1.0.5",
        portfolios = listOf(
            BackupPortfolio(
                id = 1L,
                name = "Main Portfolio",
                colorHex = 0xFF3B82F6L,
                iconName = "vault",
                isDefault = true,
                createdAt = 1_700_000_000_000L
            )
        ),
        assets = listOf(
            BackupAsset(
                id = "bitcoin",
                symbol = "BTC",
                name = "Bitcoin",
                type = "CRYPTO",
                currentPriceUsd = 95000.0,
                isWatchlisted = true
            )
        ),
        transactions = listOf(
            BackupTransaction(
                portfolioId = 1L,
                assetId = "bitcoin",
                way = "BUY",
                baseAmount = "0.5",
                quoteAmount = "47500.00",
                quoteCurrency = "USD",
                exchange = "Kraken",
                timestampMillis = 1_778_000_000_000L,
                txHash = "0xabc123",
                walletAddress = "0x1111111111111111111111111111111111111111",
                walletBlockchain = "ETHEREUM"
            )
        ),
        wallets = listOf(
            BackupWallet(
                portfolioId = 1L,
                label = "Cold Vault",
                blockchain = "ETHEREUM",
                address = "0x1111111111111111111111111111111111111111"
            )
        ),
        alerts = listOf(
            BackupAlert(
                assetId = "bitcoin",
                condition = "ABOVE",
                targetValue = 100000.0,
                enabled = true,
                repeating = false
            )
        )
    )

    @Test
    fun `computeChecksum is deterministic and ignores existing integritySha256`() {
        val unsigned = samplePayload()
        val hash1 = BackupIntegrity.computeChecksum(unsigned)
        val hash2 = BackupIntegrity.computeChecksum(unsigned.copy(integritySha256 = "deadbeef"))

        assertEquals(64, hash1.length)
        assertTrue(hash1.all { it in '0'..'9' || it in 'a'..'f' })
        assertEquals(hash1, hash2)
    }

    @Test
    fun `verify succeeds for validly signed payload after JSON round-trip`() {
        val unsigned = samplePayload()
        val signed = unsigned.copy(integritySha256 = BackupIntegrity.computeChecksum(unsigned))
        val encoded = json.encodeToString(BackupPayload.serializer(), signed)
        val decoded = json.decodeFromString(BackupPayload.serializer(), encoded)

        BackupIntegrity.verify(decoded)
        assertEquals("0xabc123", decoded.transactions.single().txHash)
        assertEquals("0x1111111111111111111111111111111111111111", decoded.transactions.single().walletAddress)
        assertEquals("ETHEREUM", decoded.transactions.single().walletBlockchain)
    }

    @Test
    fun `verify rejects tampered payload`() {
        val unsigned = samplePayload()
        val signed = unsigned.copy(integritySha256 = BackupIntegrity.computeChecksum(unsigned))
        val tampered = signed.copy(
            transactions = signed.transactions.map { it.copy(baseAmount = "500.0") }
        )

        assertNotEquals(signed.integritySha256, BackupIntegrity.computeChecksum(tampered))
        try {
            BackupIntegrity.verify(tampered)
            fail("Expected IllegalArgumentException for tampered backup")
        } catch (e: IllegalArgumentException) {
            assertEquals("Backup integrity check failed: file may be corrupted or modified", e.message)
        }
    }

    @Test
    fun `verify accepts legacy payload without integritySha256`() {
        val legacyJson = """
            {
              "schemaVersion": 1,
              "exportedAtIso": "2026-01-01T00:00:00Z",
              "appVersion": "1.0.0",
              "portfolios": [],
              "assets": [],
              "transactions": [
                {
                  "portfolioId": 1,
                  "assetId": "bitcoin",
                  "way": "BUY",
                  "baseAmount": "1.0",
                  "timestampMillis": 1700000000000
                }
              ],
              "wallets": [],
              "alerts": []
            }
        """.trimIndent()

        val decoded = json.decodeFromString(BackupPayload.serializer(), legacyJson)
        assertNull(decoded.integritySha256)
        assertNull(decoded.transactions.single().txHash)
        assertNull(decoded.transactions.single().walletAddress)
        assertNull(decoded.transactions.single().walletBlockchain)

        BackupIntegrity.verify(decoded)
    }

    @Test
    fun `walletBlockchain is included in BackupTransaction checksum verification`() {
        val unsigned = samplePayload()
        val signed = unsigned.copy(integritySha256 = BackupIntegrity.computeChecksum(unsigned))
        val changedChain = signed.copy(
            transactions = signed.transactions.map { it.copy(walletBlockchain = "ARBITRUM") }
        )

        assertNotEquals(signed.integritySha256, BackupIntegrity.computeChecksum(changedChain))
        try {
            BackupIntegrity.verify(changedChain)
            fail("Expected IllegalArgumentException when walletBlockchain is altered")
        } catch (e: IllegalArgumentException) {
            assertEquals("Backup integrity check failed: file may be corrupted or modified", e.message)
        }
    }

    @Test
    fun `verify rejects unsupported future schemaVersion`() {
        val futureUnsigned = samplePayload().copy(
            schemaVersion = BackupIntegrity.CURRENT_BACKUP_SCHEMA_VERSION + 1
        )
        val futureSigned = futureUnsigned.copy(
            integritySha256 = BackupIntegrity.computeChecksum(futureUnsigned)
        )

        try {
            BackupIntegrity.verify(futureUnsigned)
            fail("Expected IllegalArgumentException for future schemaVersion (unsigned)")
        } catch (e: IllegalArgumentException) {
            assertTrue(e.message.orEmpty().contains("Unsupported backup schema version"))
        }

        try {
            BackupIntegrity.verify(futureSigned)
            fail("Expected IllegalArgumentException for future schemaVersion (signed)")
        } catch (e: IllegalArgumentException) {
            assertTrue(e.message.orEmpty().contains("Unsupported backup schema version"))
        }
    }
}
