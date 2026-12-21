package io.github.tehcmanmax.stateris

import io.github.tehcmanmax.stateris.data.local.AssetEntity
import io.github.tehcmanmax.stateris.data.local.TransactionEntity
import io.github.tehcmanmax.stateris.domain.csv.QuoteHoldingSyncMatcher
import io.github.tehcmanmax.stateris.domain.csv.TransactionCsvExporter
import io.github.tehcmanmax.stateris.domain.csv.TransactionCsvParser
import io.github.tehcmanmax.stateris.domain.model.AssetType
import io.github.tehcmanmax.stateris.domain.model.TransactionCsvBalances
import io.github.tehcmanmax.stateris.domain.model.TransactionWay
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigDecimal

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
        assertEquals(0, net.getValue("ETH").compareTo(BigDecimal("7")))
        assertEquals(0, net.getValue("BTC").compareTo(BigDecimal("0.1")))
    }

    @Test
    fun `does not double count quote when companion synced counter-rows are already in the CSV`() {
        val csv = """
            Date,Way,Base amount,Base currency (name),Base type,Quote amount,Quote currency,Exchange,Sent/Received from,Sent to,Fee amount,Fee currency (name),Broker,Notes,Sync Base Holding
            2025-08-14T23:20:05.000Z,BUY,1.0,ETH (Ethereum),CRYPTO,2500,USD,Binance,,,,,,Initial buy,false
            2025-08-14T23:20:05.000Z,SELL,0.2,ETH (Ethereum),CRYPTO,0.00768396,BTC,DGA,,,0.00005,ETH,,,true
            2025-08-14T23:20:05.000Z,BUY,0.00768198,BTC (Bitcoin),CRYPTO,909.30,USD,DGA,,,,,,SYNC-BASE-HOLDINGS_SELL_ETH/BTC,false
            2026-01-14T18:09:47.000Z,BUY,0.6427,XMR (Monero),CRYPTO,0.1491064,ETH,DGA,,,0.002,XMR,,,true
            2026-01-14T18:09:47.000Z,SELL,0.1495704,ETH (Ethereum),CRYPTO,501.77,USD,DGA,,,,,,SYNC-BASE-HOLDINGS_BUY_XMR/ETH,false
        """.trimIndent()

        val preview = TransactionCsvParser.parse(csv, "exported-with-sync-legs.csv")
        assertTrue(preview.warnings.isEmpty())
        // Sync flag column is preserved, but synthetic quote sync is suppressed because the legs are already in the file.
        assertTrue(preview.rows[1].syncBaseHolding)
        assertFalse(preview.rows[1].affectsQuoteHolding)
        assertTrue(preview.rows[3].syncBaseHolding)
        assertFalse(preview.rows[3].affectsQuoteHolding)

        val net = preview.netChanges.toMap()
        assertEquals(0, net.getValue("BTC").compareTo(BigDecimal("0.00768198")))
        assertEquals(0, net.getValue("ETH").compareTo(BigDecimal("0.6504296")))
        assertEquals(0, net.getValue("XMR").compareTo(BigDecimal("0.6427")))
    }

    @Test
    fun `round trip of Stateris exported synced transaction does not double count quote`() {
        val eth = AssetEntity(id = "ethereum", symbol = "ETH", name = "Ethereum", type = AssetType.CRYPTO)
        val btc = AssetEntity(id = "bitcoin", symbol = "BTC", name = "Bitcoin", type = AssetType.CRYPTO)
        val ts = 1_778_000_000_000L
        val txs = listOf(
            TransactionEntity(
                id = 1, portfolioId = 1, assetId = "bitcoin", way = TransactionWay.BUY,
                baseAmount = "1", quoteAmount = "60000", quoteCurrency = "USD",
                timestampMillis = ts - 86_400_000L
            ),
            TransactionEntity(
                id = 2, portfolioId = 1, assetId = "ethereum", way = TransactionWay.BUY,
                baseAmount = "10", quoteAmount = "0.5", quoteCurrency = "BTC",
                syncHolding = true, timestampMillis = ts
            ),
            TransactionEntity(
                id = 3, portfolioId = 1, assetId = "bitcoin", way = TransactionWay.WITHDRAW,
                baseAmount = "0.5", quoteCurrency = "BTC",
                notes = QuoteHoldingSyncMatcher.staterisSyncNote(TransactionWay.BUY, "ethereum"),
                syncHolding = false, timestampMillis = ts
            )
        )

        val exported = TransactionCsvExporter.exportTransactionsCsv(txs, mapOf("bitcoin" to btc, "ethereum" to eth))
        val parsed = TransactionCsvParser.parse(exported, "stateris-roundtrip.csv")

        assertTrue(parsed.warnings.isEmpty())
        assertTrue(parsed.rows[1].syncBaseHolding)
        assertFalse(parsed.rows[1].affectsQuoteHolding)
        val net = parsed.netChanges.toMap()
        assertEquals(0, net.getValue("BTC").compareTo(BigDecimal("0.5")))
        assertEquals(0, net.getValue("ETH").compareTo(BigDecimal("10")))
    }

    @Test
    fun `generic two-leg swap without sync column does not double count, while unrelated same-day trade still moves quote`() {
        val twoLegCsv = """
            Date,Way,Base amount,Base currency (name),Base type,Quote amount,Quote currency
            2026-01-01T12:00:00Z,BUY,1,ETH,CRYPTO,0.05,BTC
            2026-01-01T12:00:00Z,SELL,0.05,BTC,CRYPTO,3000,USD
        """.trimIndent()
        val twoLegPreview = TransactionCsvParser.parse(twoLegCsv, "swap.csv")
        assertFalse(twoLegPreview.rows[0].affectsQuoteHolding)
        val twoLegNet = twoLegPreview.netChanges.toMap()
        assertEquals(0, twoLegNet.getValue("ETH").compareTo(BigDecimal("1")))
        assertEquals(0, twoLegNet.getValue("BTC").compareTo(BigDecimal("-0.05")))

        val unrelatedSameDayCsv = """
            Date,Way,Base amount,Base currency (name),Base type,Quote amount,Quote currency
            2026-01-01,BUY,1,ETH,CRYPTO,0.05,BTC
            2026-01-01,SELL,2,BTC,CRYPTO,120000,USD
        """.trimIndent()
        val unrelatedPreview = TransactionCsvParser.parse(unrelatedSameDayCsv, "date-only.csv")
        assertTrue(unrelatedPreview.rows[0].affectsQuoteHolding)
        val unrelatedNet = unrelatedPreview.netChanges.toMap()
        assertEquals(0, unrelatedNet.getValue("BTC").compareTo(BigDecimal("-2.05")))

        // Turning off applyQuoteMovements in preview reflects the switch immediately.
        val noQuoteNet = TransactionCsvBalances.netChanges(unrelatedPreview.rows, applyQuoteMovements = false).toMap()
        assertEquals(0, noQuoteNet.getValue("BTC").compareTo(BigDecimal("-2")))
    }

    @Test
    fun `repair finder removes redundant synthetic sync rows but preserves legitimate manual syncs`() {
        val btc = AssetEntity(id = "bitcoin", symbol = "BTC", name = "Bitcoin", type = AssetType.CRYPTO)
        val eth = AssetEntity(id = "ethereum", symbol = "ETH", name = "Ethereum", type = AssetType.CRYPTO)
        val assets = mapOf(btc.id to btc, eth.id to eth)
        val tsImported = 1_755_213_605_000L
        val tsManual = 1_760_000_000_000L

        val txs = listOf(
            // Imported trade whose CSV already carried SYNC-BASE-HOLDINGS + an extra synthetic row from an older version
            TransactionEntity(
                id = 10, portfolioId = 1, assetId = eth.id, way = TransactionWay.SELL,
                baseAmount = "0.2001032", quoteAmount = "0.00768396288", quoteCurrency = "BTC",
                syncHolding = true, timestampMillis = tsImported, externalTxId = "csv:parent"
            ),
            TransactionEntity(
                id = 11, portfolioId = 1, assetId = btc.id, way = TransactionWay.DEPOSIT,
                baseAmount = "0.00768396288", quoteCurrency = "BTC",
                notes = QuoteHoldingSyncMatcher.staterisSyncNote(TransactionWay.SELL, eth.id),
                syncHolding = false, timestampMillis = tsImported, externalTxId = null
            ),
            TransactionEntity(
                id = 12, portfolioId = 1, assetId = btc.id, way = TransactionWay.BUY,
                baseAmount = "0.00768198144", quoteAmount = "909.30", quoteCurrency = "USD",
                notes = "SYNC-BASE-HOLDINGS_SELL_ETH/BTC",
                syncHolding = false, timestampMillis = tsImported, externalTxId = "csv:companion"
            ),
            // Legitimate manually-entered synced trade with no other companion leg
            TransactionEntity(
                id = 20, portfolioId = 1, assetId = eth.id, way = TransactionWay.BUY,
                baseAmount = "1", quoteAmount = "0.05", quoteCurrency = "BTC",
                syncHolding = true, timestampMillis = tsManual, externalTxId = null
            ),
            TransactionEntity(
                id = 21, portfolioId = 1, assetId = btc.id, way = TransactionWay.WITHDRAW,
                baseAmount = "0.05", quoteCurrency = "BTC",
                notes = QuoteHoldingSyncMatcher.staterisSyncNote(TransactionWay.BUY, eth.id),
                syncHolding = false, timestampMillis = tsManual, externalTxId = null
            )
        )

        val (deleteIds, clearParentIds) = QuoteHoldingSyncMatcher.findRedundantSyntheticSyncs(txs, assets)
        assertEquals(listOf(11L), deleteIds)
        assertEquals(listOf(10L), clearParentIds)
    }

    @Test
    fun `neutralizes spreadsheet formula injection in text fields while leaving numeric columns untouched`() {
        val btc = AssetEntity(id = "bitcoin", symbol = "BTC", name = "Bitcoin", type = AssetType.CRYPTO)
        val txs = listOf(
            TransactionEntity(
                id = 1,
                portfolioId = 1,
                assetId = "bitcoin",
                way = TransactionWay.BUY,
                baseAmount = "0.5",
                quoteAmount = "30000.00",
                quoteCurrency = "USD",
                feeAmount = "12.50",
                feeCurrency = "USD",
                exchange = "+cmd|' /C calc'!A0",
                sentFrom = "-1+1",
                sentTo = "@IMPORT(\"http://evil\")",
                broker = "\t=HYPERLINK(\"http://evil\")",
                notes = "=SUM(A1:A2)",
                timestampMillis = 1_778_000_000_000L
            ),
            TransactionEntity(
                id = 2,
                portfolioId = 1,
                assetId = "bitcoin",
                way = TransactionWay.SELL,
                baseAmount = "0.25",
                quoteAmount = "18000.00",
                quoteCurrency = "USD",
                exchange = "Kraken",
                notes = "  =1+1",
                timestampMillis = 1_778_100_000_000L
            )
        )

        val exported = TransactionCsvExporter.exportTransactionsCsv(txs, mapOf("bitcoin" to btc))
        // Exported CSV itself neutralizes formula triggers with a leading single quote
        assertTrue(exported.contains("'+cmd|' /C calc'!A0"))
        assertTrue(exported.contains("'-1+1"))
        assertTrue(exported.contains("'@IMPORT(\"\"http://evil\"\")"))
        assertTrue(exported.contains("'\t=HYPERLINK(\"\"http://evil\"\")"))
        assertTrue(exported.contains("'=SUM(A1:A2)"))
        assertTrue(exported.contains("'  =1+1"))

        val parsed = TransactionCsvParser.parse(exported, "formula-safe.csv")

        assertTrue(parsed.warnings.isEmpty())
        assertEquals(2, parsed.rows.size)

        val row0 = parsed.rows[0]
        // Round-tripping strips the single neutralization quote so fields and dedup keys stay clean
        assertEquals("+cmd|' /C calc'!A0", row0.exchange)
        assertEquals("-1+1", row0.sentFrom)
        assertEquals("@IMPORT(\"http://evil\")", row0.sentTo)
        assertEquals("\t=HYPERLINK(\"http://evil\")", row0.broker)
        assertEquals("=SUM(A1:A2)", row0.notes)

        // Numeric fields are untouched
        assertEquals("0.5", row0.baseAmount)
        assertEquals("30000", row0.quoteAmount)
        assertEquals("12.5", row0.feeAmount)

        val row1 = parsed.rows[1]
        assertEquals("Kraken", row1.exchange)
        assertEquals("  =1+1", row1.notes)
        assertEquals("0.25", row1.baseAmount)
        assertEquals("18000", row1.quoteAmount)

        // Re-importing the same export detects duplicates via matching dedup keys
        val reimported = TransactionCsvParser.parse(
            exported,
            "formula-safe.csv",
            existingExternalIds = parsed.rows.map { it.dedupKey }.toSet()
        )
        assertEquals(2, reimported.duplicateCount)
    }

    @Test
    fun `parses European decimal with leading zero and semicolon delimiter decimals`() {
        val commaCsv = """
            Date,Way,Base amount,Base currency (name),Quote amount,Quote currency
            2026-07-01T12:00:00Z,BUY,"0,125",BTC,12000,USD
        """.trimIndent()
        val commaPreview = TransactionCsvParser.parse(commaCsv, "eu-comma.csv")
        assertTrue(commaPreview.warnings.isEmpty())
        assertEquals("0.125", commaPreview.rows.single().baseAmount)

        val semiCsv = """
            Date;Way;Base amount;Base currency (name);Quote amount;Quote currency
            2026-07-01 12:00:00;BUY;0,125;BTC;1,250;USD
        """.trimIndent()
        val semiPreview = TransactionCsvParser.parse(semiCsv, "eu-semi.csv")
        assertTrue(semiPreview.warnings.isEmpty())
        assertEquals("0.125", semiPreview.rows.single().baseAmount)
        assertEquals("1.25", semiPreview.rows.single().quoteAmount)
    }

    @Test
    fun `parses unquoted mid-field quote and space-separated trailing Z timestamp`() {
        val csv = """
            Date,Way,Base amount,Base currency (name),Quote amount,Quote currency,Notes
            2026-05-15 10:30:00Z,BUY,1.5,ETH,4200,USD,Hardware 24" monitor promo
            2026-05-16 11:00:00Z,BUY,0.5,BTC,50000,USD,Second row intact
        """.trimIndent()
        val preview = TransactionCsvParser.parse(csv, "mid-quote-z.csv")
        assertTrue(preview.warnings.isEmpty())
        assertEquals(2, preview.rows.size)
        assertEquals(1_778_841_000_000L, preview.rows[0].timestampMillis)
        assertEquals("Hardware 24\" monitor promo", preview.rows[0].notes)
        assertEquals("BTC", preview.rows[1].baseSymbol)
        assertEquals("Second row intact", preview.rows[1].notes)
    }
}
