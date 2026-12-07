package io.github.tehcmanmax.stateris

import io.github.tehcmanmax.stateris.data.local.AssetEntity
import io.github.tehcmanmax.stateris.data.local.TransactionEntity
import io.github.tehcmanmax.stateris.domain.csv.TransactionCsvExporter
import io.github.tehcmanmax.stateris.domain.csv.TransactionCsvParser
import io.github.tehcmanmax.stateris.domain.model.AssetType
import io.github.tehcmanmax.stateris.domain.model.TransactionWay
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TransactionCsvTest {

    @Test
    fun `parses CSV with instruction preamble, brackets, quoted commas, and duplicates`() {
        val csv = """
            Portfolio CSV Import Template - Guide
            Delete or leave these instruction rows; Stateris skips them automatically!
            Date,Way,Base amount,Base currency (name),Base type,Quote amount,Quote currency (name),Exchange,Sent/Received from,Sent to,Fee amount,Fee currency (name),Broker,Notes,Sync Base Holding
            2026-05-15T10:30:00Z,BUY,1.5,ETH (Ethereum),CRYPTO,4200.00,USD,Kraken,,,5.00,USD,,"DCA, tranche #1",true
            2026-05-15T10:30:00Z,BUY,1.5,ETH (Ethereum),CRYPTO,4200.00,USD,Kraken,,,5.00,USD,,"DCA, tranche #1",true
            2026-06-01T14:00:00Z,BUY,10,AAPL (Apple Inc),STOCK,1850.00,USD,,,,1.00,USD,Interactive Brokers,Tech allocation,false
            2026-06-03T12:00:00Z,DEPOSIT,50,RENDER* (RENDER),CRYPTO,300,USD,,AIRDROP,MY_WALLET,,,,Ecosystem drop,false
            2026-06-05T18:15:00Z,TRANSFER,1.5,ETH (Ethereum),CRYPTO,,,,Kraken,Ledger,0.001,ETH,,Self custody,false
            bad-date,BUY,1,BTC,CRYPTO,50000,USD,,,,,,,,false
        """.trimIndent()

        val preview = TransactionCsvParser.parse(csv, "export.csv")
        assertEquals("Transaction CSV (base/quote columns)", preview.detectedFormat)
        assertEquals(2, preview.skippedHeaderLines)
        assertEquals(5, preview.rows.size)
        assertEquals(1, preview.duplicateCount)
        assertEquals(4, preview.importableCount)
        assertEquals(1, preview.warnings.size)

        val eth = preview.rows[0]
        assertEquals("ETH", eth.baseSymbol)
        assertEquals("Ethereum", eth.baseName)
        assertEquals("DCA, tranche #1", eth.notes)
        assertTrue(eth.syncBaseHolding)
        assertEquals(TransactionWay.BUY, eth.way)

        val render = preview.rows[3]
        assertEquals("RENDER", render.baseSymbol)
        assertEquals(TransactionWay.AIRDROP, render.way)

        val transfer = preview.rows[4]
        assertEquals("Kraken", transfer.sentFrom)
        assertEquals("Ledger", transfer.sentTo)
    }

    @Test
    fun `round trips exported CSV with zero data loss`() {
        val btc = AssetEntity(id = "bitcoin", symbol = "BTC", name = "Bitcoin", type = AssetType.CRYPTO)
        val sol = AssetEntity(id = "solana", symbol = "SOL", name = "Solana", type = AssetType.CRYPTO)
        val txs = listOf(
            TransactionEntity(
                id = 1, portfolioId = 1, assetId = "bitcoin", way = TransactionWay.BUY,
                baseAmount = "0.25", quoteAmount = "22500.5", quoteCurrency = "USD",
                feeAmount = "11.25", feeCurrency = "USD", exchange = "Coinbase",
                notes = "Long term, core \"stack\"", syncHolding = true,
                timestampMillis = 1_778_000_000_000L
            ),
            TransactionEntity(
                id = 2, portfolioId = 1, assetId = "solana", way = TransactionWay.STAKING,
                baseAmount = "0.42", quoteAmount = "75.6", quoteCurrency = "USD",
                sentFrom = "STAKING", sentTo = "MY_WALLET", notes = "Epoch reward",
                timestampMillis = 1_778_500_000_000L
            )
        )
        val exported = TransactionCsvExporter.exportTransactionsCsv(txs, mapOf("bitcoin" to btc, "solana" to sol))
        val parsed = TransactionCsvParser.parse(exported, "roundtrip.csv")

        assertTrue(parsed.warnings.isEmpty())
        assertEquals(2, parsed.rows.size)
        assertEquals("BTC", parsed.rows[0].baseSymbol)
        assertEquals("0.25", parsed.rows[0].baseAmount)
        assertEquals("22500.5", parsed.rows[0].quoteAmount)
        assertEquals("Long term, core \"stack\"", parsed.rows[0].notes)
        assertTrue(parsed.rows[0].syncBaseHolding)
        assertEquals(TransactionWay.STAKING, parsed.rows[1].way)
    }

    @Test
    fun `parses semicolon generic CSV with unit price column`() {
        val csv = """
            Timestamp;Side;Quantity;Asset;Price;Fee;Fee Currency
            2026-07-01 12:00:00;buy;2,5;SOL;160,00;1,50;USD
        """.trimIndent()
        val preview = TransactionCsvParser.parse(csv, "generic.csv")
        assertEquals(1, preview.rows.size)
        assertEquals("2.5", preview.rows[0].baseAmount)
        assertEquals("400", preview.rows[0].quoteAmount)
        assertEquals("1.5", preview.rows[0].feeAmount)
    }

    @Test
    fun `accepts space separated dates with timezone offset`() {
        val csv = """
            Date,Way,Base amount,Base currency (name),Base type,Quote amount,Quote currency
            2023-06-01 19:31:54-04:00,BUY,1,BTC,CRYPTO,27000,USD
        """.trimIndent()
        val preview = TransactionCsvParser.parse(csv, "offset.csv")
        assertTrue(preview.warnings.isEmpty())
        assertEquals(1_685_662_314_000L, preview.rows.single().timestampMillis)
    }

    @Test
    fun `skips unknown transaction types instead of adding them`() {
        val csv = """
            Date,Way,Base amount,Base currency (name)
            2026-01-01T00:00:00Z,SWAPPY,5,ETH
            2026-01-02T00:00:00Z,VERKAUF,1,ETH
        """.trimIndent()
        val preview = TransactionCsvParser.parse(csv, "types.csv")
        assertEquals(1, preview.rows.size)
        assertEquals(TransactionWay.SELL, preview.rows.single().way)
        assertEquals(1, preview.warnings.size)
    }

    @Test
    fun `crypto paid for a trade is subtracted when there is no sync column`() {
        val csv = """
            Date,Way,Base amount,Base currency (name),Base type,Quote amount,Quote currency
            2026-01-01T00:00:00Z,BUY,1,BTC,CRYPTO,60000,USD
            2026-01-02T00:00:00Z,BUY,10,ETH,CRYPTO,0.5,BTC
        """.trimIndent()
        val preview = TransactionCsvParser.parse(csv, "pair.csv")
        assertFalse(preview.rows[0].affectsQuoteHolding)
        assertTrue(preview.rows[1].affectsQuoteHolding)
        val net = preview.netChanges.toMap()
        assertEquals(0, net.getValue("BTC").compareTo(java.math.BigDecimal("0.5")))
        assertEquals(0, net.getValue("ETH").compareTo(java.math.BigDecimal("10")))
        assertFalse(net.containsKey("USD"))
    }

    @Test
    fun `explicit sync column decides whether the quote currency moves`() {
        val csv = """
            Date,Way,Base amount,Base currency (name),Base type,Quote amount,Quote currency,Sync Base Holding
            2026-01-02T00:00:00Z,BUY,10,ETH,CRYPTO,0.5,BTC,false
            2026-01-03T00:00:00Z,SELL,2,ETH,CRYPTO,0.1,BTC,true
            2026-01-04T00:00:00Z,WITHDRAW,1,ETH,CRYPTO,,,false
        """.trimIndent()
        val preview = TransactionCsvParser.parse(csv, "sync.csv")
        assertFalse(preview.rows[0].affectsQuoteHolding)
        assertTrue(preview.rows[1].affectsQuoteHolding)
        val net = preview.netChanges.toMap()
        assertEquals(0, net.getValue("ETH").compareTo(java.math.BigDecimal("7")))
        assertEquals(0, net.getValue("BTC").compareTo(java.math.BigDecimal("0.1")))
    }
}
