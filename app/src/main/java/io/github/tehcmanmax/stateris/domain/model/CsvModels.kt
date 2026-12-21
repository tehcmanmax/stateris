package io.github.tehcmanmax.stateris.domain.model

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.security.MessageDigest

data class ParsedCsvRow(
    val lineNumber: Int,
    val timestampMillis: Long,
    val way: TransactionWay,
    val baseAmount: String,
    val baseSymbol: String,
    val baseName: String,
    val baseType: AssetType,
    val quoteAmount: String?,
    val quoteCurrency: String?,
    val exchange: String?,
    val sentFrom: String?,
    val sentTo: String?,
    val feeAmount: String?,
    val feeCurrency: String?,
    val broker: String?,
    val notes: String?,
    val syncBaseHolding: Boolean,
    /** True when the paid/received quote currency should also move (e.g. BTC spent when buying ETH with BTC). */
    val affectsQuoteHolding: Boolean = syncBaseHolding,
    val dedupKey: String,
    val isDuplicate: Boolean = false
)

data class CsvImportWarning(
    val lineNumber: Int,
    val message: String,
    val rawLine: String
)

data class CsvImportPreview(
    val fileName: String,
    val detectedFormat: String,
    val skippedHeaderLines: Int,
    val rows: List<ParsedCsvRow>,
    val warnings: List<CsvImportWarning>,
    val duplicateCount: Int,
    val uniqueAssets: List<String>
) {
    /** Net quantity change per symbol that importing all non-duplicate rows would cause. */
    val netChanges: List<Pair<String, java.math.BigDecimal>>
        get() = TransactionCsvBalances.netChanges(rows.filterNot { it.isDuplicate })

    val importableCount: Int get() = rows.count { !it.isDuplicate }
}

@Serializable
data class BackupPayload(
    val schemaVersion: Int = BackupIntegrity.CURRENT_BACKUP_SCHEMA_VERSION,
    val exportedAtIso: String,
    val appVersion: String,
    val portfolios: List<BackupPortfolio> = emptyList(),
    val assets: List<BackupAsset> = emptyList(),
    val transactions: List<BackupTransaction> = emptyList(),
    val wallets: List<BackupWallet> = emptyList(),
    val alerts: List<BackupAlert> = emptyList(),
    val integritySha256: String? = null
)

object BackupIntegrity {
    const val CURRENT_BACKUP_SCHEMA_VERSION = 1

    private val canonicalJson = Json {
        encodeDefaults = true
        prettyPrint = false
    }

    fun computeChecksum(payload: BackupPayload): String {
        val normalized = payload.copy(integritySha256 = null)
        val encoded = canonicalJson.encodeToString(BackupPayload.serializer(), normalized)
        val digest = MessageDigest.getInstance("SHA-256").digest(encoded.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    fun verify(payload: BackupPayload) {
        if (payload.schemaVersion > CURRENT_BACKUP_SCHEMA_VERSION) {
            throw IllegalArgumentException(
                "Unsupported backup schema version ${payload.schemaVersion} (max supported: $CURRENT_BACKUP_SCHEMA_VERSION)"
            )
        }
        val expected = payload.integritySha256 ?: return
        val actual = computeChecksum(payload)
        if (!actual.equals(expected.trim(), ignoreCase = true)) {
            throw IllegalArgumentException(
                "Backup integrity check failed: file may be corrupted or modified"
            )
        }
    }
}

@Serializable
data class BackupPortfolio(
    val id: Long,
    val name: String,
    val colorHex: Long,
    val iconName: String,
    val isDefault: Boolean,
    val createdAt: Long
)

@Serializable
data class BackupAsset(
    val id: String,
    val symbol: String,
    val name: String,
    val type: String,
    val coinGeckoId: String? = null,
    val binanceSymbol: String? = null,
    val yahooSymbol: String? = null,
    val contractAddress: String? = null,
    val blockchain: String? = null,
    val imageUrl: String? = null,
    val currentPriceUsd: Double = 0.0,
    val isWatchlisted: Boolean = false,
    val isCustom: Boolean = false,
    val accentColor: Long = 0xFF3B82F6L
)

@Serializable
data class BackupTransaction(
    val portfolioId: Long,
    val assetId: String,
    val way: String,
    val baseAmount: String,
    val quoteAmount: String? = null,
    val quoteCurrency: String? = null,
    val unitPriceUsd: String? = null,
    val feeAmount: String? = null,
    val feeCurrency: String? = null,
    val feeUsd: String? = null,
    val exchange: String? = null,
    val sentFrom: String? = null,
    val sentTo: String? = null,
    val broker: String? = null,
    val notes: String? = null,
    val syncHolding: Boolean = false,
    val timestampMillis: Long,
    val walletId: Long? = null,
    val externalTxId: String? = null,
    val isAutoDetected: Boolean = false,
    val txHash: String? = null,
    val walletAddress: String? = null,
    val walletBlockchain: String? = null
)

@Serializable
data class BackupWallet(
    val portfolioId: Long,
    val label: String,
    val blockchain: String,
    val address: String,
    val autoSyncEnabled: Boolean = true,
    val notifyOnInflow: Boolean = true
)

@Serializable
data class BackupAlert(
    val assetId: String,
    val condition: String,
    val targetValue: Double,
    val enabled: Boolean = true,
    val repeating: Boolean = false
)
