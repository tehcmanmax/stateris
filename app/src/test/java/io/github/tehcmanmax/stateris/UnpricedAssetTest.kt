package io.github.tehcmanmax.stateris

import io.github.tehcmanmax.stateris.data.local.AssetEntity
import io.github.tehcmanmax.stateris.data.local.TransactionEntity
import io.github.tehcmanmax.stateris.domain.csv.TransactionCsvParser
import io.github.tehcmanmax.stateris.domain.engine.MarketTickers
import io.github.tehcmanmax.stateris.domain.engine.PortfolioCalculator
import io.github.tehcmanmax.stateris.domain.model.AssetType
import io.github.tehcmanmax.stateris.domain.model.CostBasisMethod
import io.github.tehcmanmax.stateris.domain.model.TransactionWay
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class UnpricedAssetTest {

    @Test
    fun `nested brackets split into symbol and name`() {
        assertEquals("GOLD" to "Gold (non expiry)", MarketTickers.splitSymbolAndName("GOLD (Gold (non expiry))"))
        assertEquals("BTC" to "Bitcoin", MarketTickers.splitSymbolAndName("BTC (Bitcoin)"))
        assertEquals("RENDER" to "RENDER", MarketTickers.splitSymbolAndName("RENDER* (RENDER)"))
        assertEquals("ETH" to "ETH", MarketTickers.splitSymbolAndName("eth"))
        // Left over from older imports: whole string stored upper-cased as the symbol
        assertEquals("GOLD" to "GOLD (NON EXPIRY)", MarketTickers.splitSymbolAndName("GOLD (GOLD (NON EXPIRY))"))
    }

    @Test
    fun `commodity and forex symbols map to real Yahoo tickers`() {
        assertEquals("GC=F", MarketTickers.yahooTicker("GOLD", AssetType.COMMODITY, null))
        assertEquals("GC=F", MarketTickers.yahooTicker("GOLD", AssetType.COMMODITY, "GOLD"))
        assertEquals("GC=F", MarketTickers.yahooTicker("GOLD (GOLD (NON EXPIRY))", AssetType.COMMODITY, null))
        assertEquals("SI=F", MarketTickers.yahooTicker("XAG", AssetType.COMMODITY, null))
        assertEquals("GLD", MarketTickers.yahooTicker("GLD", AssetType.COMMODITY, "GLD"))
        assertEquals("VWCE.DE", MarketTickers.yahooTicker("VWCE", AssetType.FUND, "VWCE.DE"))
        assertEquals("GOLD", MarketTickers.yahooTicker("GOLD", AssetType.STOCK, "GOLD")) // Barrick stays a stock
        assertEquals("EURUSD=X", MarketTickers.yahooTicker("EUR/USD", AssetType.FOREX, null))
    }

    @Test
    fun `csv import of nested-bracket commodity keeps old duplicate keys`() {
        val header = "Date,Way,Base amount,Base currency (name),Base type,Quote amount,Quote currency (name)"
        val row = "2026-05-15T10:30:00Z,BUY,1.1689,GOLD (Gold (non expiry)),COMMODITY,5177.54,USD"
        val preview = TransactionCsvParser.parse("$header\n$row", "gold.csv")
        val gold = preview.rows.single()
        assertEquals("GOLD", gold.baseSymbol)
        assertEquals("Gold (non expiry)", gold.baseName)
        assertEquals(AssetType.COMMODITY, gold.baseType)
        val legacyKey = TransactionCsvParser.buildDedupKey(
            gold.timestampMillis, TransactionWay.BUY, "GOLD (GOLD (NON EXPIRY))", "1.1689", "5177.54", "USD", null, null
        )
        assertEquals(legacyKey, gold.dedupKey)
    }

    @Test
    fun `asset without live price is valued at last trade price, not zero`() {
        val gold = AssetEntity(id = "commodity:GOLD", symbol = "GOLD", name = "Gold", type = AssetType.COMMODITY, currentPriceUsd = 0.0)
        val btc = AssetEntity(id = "bitcoin", symbol = "BTC", name = "Bitcoin", currentPriceUsd = 100_000.0)
        val assets = listOf(gold, btc).associateBy { it.id }
        val txs = listOf(
            TransactionEntity(id = 1, portfolioId = 1, assetId = gold.id, way = TransactionWay.BUY, baseAmount = "1", quoteAmount = "4000", quoteCurrency = "USD", timestampMillis = 1000L),
            TransactionEntity(id = 2, portfolioId = 1, assetId = gold.id, way = TransactionWay.BUY, baseAmount = "0.1689", quoteAmount = "1177.54", quoteCurrency = "USD", timestampMillis = 2000L),
            TransactionEntity(id = 3, portfolioId = 1, assetId = btc.id, way = TransactionWay.BUY, baseAmount = "0.1", quoteAmount = "9000", quoteCurrency = "USD", timestampMillis = 3000L)
        )
        val summary = PortfolioCalculator.computeSummary(txs, assets, CostBasisMethod.WAC)
        val g = summary.holdings.first { it.assetId == gold.id }

        assertTrue(g.isPriceEstimated)
        val lastTrade = 1177.54 / 0.1689
        assertEquals(lastTrade, g.currentPriceUsd.toDouble(), 0.01)
        assertEquals(1.1689 * lastTrade, g.marketValueUsd.toDouble(), 0.01)
        assertNotEquals(-100.0, g.unrealizedPnlPct, 0.01)
        assertEquals(g.marketValueUsd.toDouble() + 10_000.0, summary.totalValueUsd.toDouble(), 0.01)
        assertFalse(summary.holdings.first { it.assetId == btc.id }.isPriceEstimated)
    }
}
