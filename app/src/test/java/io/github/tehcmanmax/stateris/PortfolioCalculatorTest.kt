package io.github.tehcmanmax.stateris

import io.github.tehcmanmax.stateris.data.local.AssetEntity
import io.github.tehcmanmax.stateris.data.local.TransactionEntity
import io.github.tehcmanmax.stateris.domain.engine.PortfolioCalculator
import io.github.tehcmanmax.stateris.domain.model.AssetType
import io.github.tehcmanmax.stateris.domain.model.CostBasisMethod
import io.github.tehcmanmax.stateris.domain.model.TransactionWay
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigDecimal

class PortfolioCalculatorTest {

    private val btc = AssetEntity(
        id = "bitcoin", symbol = "BTC", name = "Bitcoin", type = AssetType.CRYPTO,
        currentPriceUsd = 100_000.0, change24hPct = 5.0
    )
    private val usdc = AssetEntity(
        id = "usd-coin", symbol = "USDC", name = "USD Coin", type = AssetType.CRYPTO,
        currentPriceUsd = 1.0, change24hPct = 0.0
    )
    private val aapl = AssetEntity(
        id = "stock:AAPL", symbol = "AAPL", name = "Apple Inc.", type = AssetType.STOCK,
        currentPriceUsd = 220.0, change24hPct = 2.0
    )

    private val assets = listOf(btc, usdc, aapl).associateBy { it.id }

    @Test
    fun `cost basis methods diverge accurately on partial sell`() {
        // Lot 1: Buy 1 BTC @ $40,000; Lot 2: Buy 1 BTC @ $80,000; Sell 1 BTC @ $100,000
        val txs = listOf(
            TransactionEntity(id = 1, portfolioId = 1, assetId = "bitcoin", way = TransactionWay.BUY, baseAmount = "1", quoteAmount = "40000", quoteCurrency = "USD", timestampMillis = 1000L),
            TransactionEntity(id = 2, portfolioId = 1, assetId = "bitcoin", way = TransactionWay.BUY, baseAmount = "1", quoteAmount = "80000", quoteCurrency = "USD", timestampMillis = 2000L),
            TransactionEntity(id = 3, portfolioId = 1, assetId = "bitcoin", way = TransactionWay.SELL, baseAmount = "1", quoteAmount = "100000", quoteCurrency = "USD", timestampMillis = 3000L)
        )

        val wac = PortfolioCalculator.computeSummary(txs, assets, CostBasisMethod.WAC)
        assertEquals(60_000.0, wac.totalCostBasisUsd.toDouble(), 0.01)
        assertEquals(40_000.0, wac.realizedPnlUsd.toDouble(), 0.01)
        assertEquals(40_000.0, wac.unrealizedPnlUsd.toDouble(), 0.01)

        val fifo = PortfolioCalculator.computeSummary(txs, assets, CostBasisMethod.FIFO)
        assertEquals(80_000.0, fifo.totalCostBasisUsd.toDouble(), 0.01)
        assertEquals(60_000.0, fifo.realizedPnlUsd.toDouble(), 0.01)
        assertEquals(20_000.0, fifo.unrealizedPnlUsd.toDouble(), 0.01)

        val lifo = PortfolioCalculator.computeSummary(txs, assets, CostBasisMethod.LIFO)
        assertEquals(40_000.0, lifo.totalCostBasisUsd.toDouble(), 0.01)
        assertEquals(20_000.0, lifo.realizedPnlUsd.toDouble(), 0.01)
        assertEquals(60_000.0, lifo.unrealizedPnlUsd.toDouble(), 0.01)
    }

    @Test
    fun `transfer preserves holding minus network fee in base asset`() {
        val txs = listOf(
            TransactionEntity(id = 1, portfolioId = 1, assetId = "bitcoin", way = TransactionWay.BUY, baseAmount = "0.50000000", quoteAmount = "30000", quoteCurrency = "USD", feeAmount = "10", feeCurrency = "USD", timestampMillis = 1000L),
            TransactionEntity(id = 2, portfolioId = 1, assetId = "bitcoin", way = TransactionWay.TRANSFER, baseAmount = "0.50000000", feeAmount = "0.00010000", feeCurrency = "BTC", sentFrom = "Kraken", sentTo = "Ledger", timestampMillis = 2000L)
        )
        val summary = PortfolioCalculator.computeSummary(txs, assets, CostBasisMethod.WAC)
        val holding = summary.holdings.single()
        assertEquals(0, holding.quantity.compareTo(BigDecimal("0.4999")))
        // Fee = $10 buy fee + 0.0001 * $100,000 = $20 total
        assertEquals(20.0, summary.totalFeesUsd.toDouble(), 0.01)
    }

    @Test
    fun `handles EUR quote conversion and dividends and analytics ratios`() {
        val fx = mapOf("USD" to 1.0, "EUR" to 0.80) // 1 EUR = 1.25 USD
        val txs = listOf(
            TransactionEntity(id = 1, portfolioId = 1, assetId = "bitcoin", way = TransactionWay.BUY, baseAmount = "0.1", quoteAmount = "6400", quoteCurrency = "EUR", exchange = "Kraken", timestampMillis = 1000L),
            TransactionEntity(id = 2, portfolioId = 1, assetId = "usd-coin", way = TransactionWay.DEPOSIT, baseAmount = "5000", quoteAmount = "5000", quoteCurrency = "USD", exchange = "Ledger", timestampMillis = 2000L),
            TransactionEntity(id = 3, portfolioId = 1, assetId = "stock:AAPL", way = TransactionWay.BUY, baseAmount = "25", quoteAmount = "5000", quoteCurrency = "USD", broker = "IBKR", timestampMillis = 3000L),
            TransactionEntity(id = 4, portfolioId = 1, assetId = "stock:AAPL", way = TransactionWay.DIVIDEND, baseAmount = "25", quoteAmount = "12.50", quoteCurrency = "USD", broker = "IBKR", timestampMillis = 4000L)
        )
        val summary = PortfolioCalculator.computeSummary(txs, assets, CostBasisMethod.WAC, fx)
        val btcHolding = summary.holdings.first { it.assetId == "bitcoin" }
        assertEquals(8000.0, btcHolding.costBasisUsd.toDouble(), 0.01)
        assertEquals(12.50, summary.totalIncomeUsd.toDouble(), 0.01)

        val analytics = PortfolioCalculator.computeAnalytics(summary, txs, assets, fx)
        // Total value = 10,000 BTC + 5,000 USDC + 5,500 AAPL = 20,500
        assertEquals(20_500.0, summary.totalValueUsd.toDouble(), 0.01)
        assertEquals(5000.0 / 20500.0 * 100.0, analytics.stablecoinRatioPct, 0.1)
        assertEquals(15000.0 / 20500.0 * 100.0, analytics.cryptoRatioPct, 0.1)
        assertTrue(analytics.diversificationScore in 20..80)
        assertEquals(2, analytics.byAssetClass.size)
    }

    @Test
    fun `fully sold asset moves to closed holdings`() {
        val txs = listOf(
            TransactionEntity(id = 1, portfolioId = 1, assetId = "bitcoin", way = TransactionWay.BUY, baseAmount = "0.2", quoteAmount = "10000", quoteCurrency = "USD", timestampMillis = 1000L),
            TransactionEntity(id = 2, portfolioId = 1, assetId = "bitcoin", way = TransactionWay.SELL, baseAmount = "0.2", quoteAmount = "16000", quoteCurrency = "USD", timestampMillis = 2000L)
        )
        val summary = PortfolioCalculator.computeSummary(txs, assets, CostBasisMethod.FIFO)
        assertTrue(summary.holdings.isEmpty())
        assertEquals(1, summary.closedHoldings.size)
        assertEquals(6000.0, summary.realizedPnlUsd.toDouble(), 0.01)
    }
}
