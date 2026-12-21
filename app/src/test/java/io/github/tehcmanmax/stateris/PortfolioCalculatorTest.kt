package io.github.tehcmanmax.stateris

import io.github.tehcmanmax.stateris.data.local.AssetEntity
import io.github.tehcmanmax.stateris.data.local.TransactionEntity
import io.github.tehcmanmax.stateris.domain.engine.PortfolioCalculator
import io.github.tehcmanmax.stateris.domain.model.AssetType
import io.github.tehcmanmax.stateris.domain.model.CostBasisMethod
import io.github.tehcmanmax.stateris.domain.model.ParsedCsvRow
import io.github.tehcmanmax.stateris.domain.model.TimeRange
import io.github.tehcmanmax.stateris.domain.model.TransactionCsvBalances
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

    @Test
    fun `hamilton allocations sum to 100 percent for equal and uneven splits`() {
        val equalAssets = listOf(
            AssetEntity(id = "a1", symbol = "A1", name = "Asset 1", type = AssetType.CRYPTO, currentPriceUsd = 100.0),
            AssetEntity(id = "a2", symbol = "A2", name = "Asset 2", type = AssetType.CRYPTO, currentPriceUsd = 100.0),
            AssetEntity(id = "a3", symbol = "A3", name = "Asset 3", type = AssetType.CRYPTO, currentPriceUsd = 100.0)
        ).associateBy { it.id }
        val equalTxs = listOf(
            TransactionEntity(id = 1, portfolioId = 1, assetId = "a1", way = TransactionWay.BUY, baseAmount = "1", quoteAmount = "100", quoteCurrency = "USD", timestampMillis = 1000L),
            TransactionEntity(id = 2, portfolioId = 1, assetId = "a2", way = TransactionWay.BUY, baseAmount = "1", quoteAmount = "100", quoteCurrency = "USD", timestampMillis = 2000L),
            TransactionEntity(id = 3, portfolioId = 1, assetId = "a3", way = TransactionWay.BUY, baseAmount = "1", quoteAmount = "100", quoteCurrency = "USD", timestampMillis = 3000L)
        )
        val equalSummary = PortfolioCalculator.computeSummary(equalTxs, equalAssets, CostBasisMethod.WAC)
        val equalSum = equalSummary.holdings.sumOf { it.allocationPct }
        assertEquals(100.0, equalSum, 1e-9)

        val sevenAssets = (1..7).map { i ->
            AssetEntity(id = "s$i", symbol = "S$i", name = "Stock $i", type = AssetType.STOCK, currentPriceUsd = 1.0)
        }.associateBy { it.id }
        val sevenWeights = listOf("1", "2", "3", "4", "5", "6", "7")
        val sevenTxs = sevenWeights.mapIndexed { idx, qty ->
            TransactionEntity(
                id = (idx + 1).toLong(),
                portfolioId = 1,
                assetId = "s${idx + 1}",
                way = TransactionWay.BUY,
                baseAmount = qty,
                quoteAmount = qty,
                quoteCurrency = "USD",
                timestampMillis = (idx + 1) * 1000L
            )
        }
        val sevenSummary = PortfolioCalculator.computeSummary(sevenTxs, sevenAssets, CostBasisMethod.WAC)
        val sevenSum = sevenSummary.holdings.sumOf { it.allocationPct }
        assertEquals(100.0, sevenSum, 1e-9)
    }

    @Test
    fun `full sell with repeating decimal average cost clamps dust to exact zero`() {
        val txs = listOf(
            TransactionEntity(id = 1, portfolioId = 1, assetId = "bitcoin", way = TransactionWay.BUY, baseAmount = "3", quoteAmount = "100", quoteCurrency = "USD", timestampMillis = 1000L),
            TransactionEntity(id = 2, portfolioId = 1, assetId = "bitcoin", way = TransactionWay.SELL, baseAmount = "1", quoteAmount = "40", quoteCurrency = "USD", timestampMillis = 2000L),
            TransactionEntity(id = 3, portfolioId = 1, assetId = "bitcoin", way = TransactionWay.SELL, baseAmount = "1", quoteAmount = "40", quoteCurrency = "USD", timestampMillis = 3000L),
            TransactionEntity(id = 4, portfolioId = 1, assetId = "bitcoin", way = TransactionWay.SELL, baseAmount = "1", quoteAmount = "40", quoteCurrency = "USD", timestampMillis = 4000L)
        )
        for (method in CostBasisMethod.entries) {
            val summary = PortfolioCalculator.computeSummary(txs, assets, method)
            assertTrue("Expected no active holdings for $method", summary.holdings.isEmpty())
            val closed = summary.closedHoldings.single()
            assertEquals(0, closed.quantity.compareTo(BigDecimal.ZERO))
            assertEquals(0, closed.costBasisUsd.compareTo(BigDecimal.ZERO))
            assertEquals(20.0, summary.realizedPnlUsd.toDouble(), 0.0001)
            assertEquals(0, summary.oversellCount)
        }
    }

    @Test
    fun `buy preserves net baseAmount and adds feeUsd to cost basis`() {
        val txs = listOf(
            TransactionEntity(
                id = 1, portfolioId = 1, assetId = "bitcoin", way = TransactionWay.BUY,
                baseAmount = "1.0", quoteAmount = "100000", quoteCurrency = "USD",
                feeAmount = "0.01", feeCurrency = "BTC", timestampMillis = 1000L
            )
        )
        val summary = PortfolioCalculator.computeSummary(txs, assets, CostBasisMethod.WAC)
        val holding = summary.holdings.single()
        assertEquals(0, holding.quantity.compareTo(BigDecimal("1.0")))
        assertEquals(0, holding.totalBoughtQty.compareTo(BigDecimal("1.0")))
        assertEquals(101_000.0, holding.costBasisUsd.toDouble(), 0.01)
        assertEquals(1_000.0, holding.totalFeesUsd.toDouble(), 0.01)
    }

    @Test
    fun `oversell increments oversellCount without crashing or negative quantity`() {
        val txs = listOf(
            TransactionEntity(id = 1, portfolioId = 1, assetId = "bitcoin", way = TransactionWay.BUY, baseAmount = "0.5", quoteAmount = "40000", quoteCurrency = "USD", timestampMillis = 1000L),
            TransactionEntity(id = 2, portfolioId = 1, assetId = "bitcoin", way = TransactionWay.SELL, baseAmount = "0.8", quoteAmount = "80000", quoteCurrency = "USD", timestampMillis = 2000L)
        )
        for (method in CostBasisMethod.entries) {
            val summary = PortfolioCalculator.computeSummary(txs, assets, method)
            assertTrue(summary.holdings.isEmpty())
            val closed = summary.closedHoldings.single()
            assertEquals(0, closed.quantity.compareTo(BigDecimal.ZERO))
            assertEquals(1, closed.oversellCount)
            assertEquals(1, summary.oversellCount)
        }
    }

    @Test
    fun `holding totals are independent of input transaction permutation`() {
        val txs = listOf(
            TransactionEntity(id = 1, portfolioId = 1, assetId = "bitcoin", way = TransactionWay.BUY, baseAmount = "0.5", quoteAmount = "30000", quoteCurrency = "USD", timestampMillis = 1000L),
            TransactionEntity(id = 2, portfolioId = 1, assetId = "stock:AAPL", way = TransactionWay.BUY, baseAmount = "10", quoteAmount = "2000", quoteCurrency = "USD", timestampMillis = 2000L),
            TransactionEntity(id = 3, portfolioId = 1, assetId = "bitcoin", way = TransactionWay.BUY, baseAmount = "0.25", quoteAmount = "20000", quoteCurrency = "USD", timestampMillis = 3000L),
            TransactionEntity(id = 4, portfolioId = 1, assetId = "bitcoin", way = TransactionWay.SELL, baseAmount = "0.25", quoteAmount = "25000", quoteCurrency = "USD", timestampMillis = 4000L),
            TransactionEntity(id = 5, portfolioId = 1, assetId = "usd-coin", way = TransactionWay.DEPOSIT, baseAmount = "1500", quoteAmount = "1500", quoteCurrency = "USD", timestampMillis = 5000L)
        )
        val forward = PortfolioCalculator.computeSummary(txs, assets, CostBasisMethod.FIFO)
        val reversed = PortfolioCalculator.computeSummary(txs.reversed(), assets, CostBasisMethod.FIFO)
        val shuffled = PortfolioCalculator.computeSummary(
            listOf(txs[3], txs[0], txs[4], txs[2], txs[1]),
            assets,
            CostBasisMethod.FIFO
        )

        for (other in listOf(reversed, shuffled)) {
            assertEquals(0, forward.totalValueUsd.compareTo(other.totalValueUsd))
            assertEquals(0, forward.totalCostBasisUsd.compareTo(other.totalCostBasisUsd))
            assertEquals(0, forward.realizedPnlUsd.compareTo(other.realizedPnlUsd))
            assertEquals(0, forward.change24hUsd.compareTo(other.change24hUsd))
            assertEquals(forward.change24hPct, other.change24hPct, 1e-9)
            assertEquals(forward.holdings.map { it.assetId to it.allocationPct }, other.holdings.map { it.assetId to it.allocationPct })
        }
    }

    @Test
    fun `non-finite currentPriceUsd and fx rates never throw`() {
        val badPrices = listOf(Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY)
        for (bad in badPrices) {
            val badAsset = btc.copy(currentPriceUsd = bad, change24hPct = bad)
            val assetMap = mapOf(badAsset.id to badAsset)
            val txs = listOf(
                TransactionEntity(
                    id = 1, portfolioId = 1, assetId = "bitcoin", way = TransactionWay.BUY,
                    baseAmount = "1", quoteAmount = "50000", quoteCurrency = "EUR",
                    feeAmount = "0.001", feeCurrency = "BTC", timestampMillis = 1000L
                )
            )
            val summary = PortfolioCalculator.computeSummary(
                txs,
                assetMap,
                CostBasisMethod.WAC,
                fxRatesFromUsd = mapOf("USD" to 1.0, "EUR" to bad)
            )
            assertEquals(1, summary.holdings.size)
            assertTrue(summary.totalValueUsd.toDouble().isFinite())
            assertTrue(summary.change24hPct.isFinite())
        }
    }

    @Test
    fun `withdraw with proceeds and base-asset fee does not double count fee in realized PnL`() {
        val txs = listOf(
            TransactionEntity(
                id = 1, portfolioId = 1, assetId = "bitcoin", way = TransactionWay.BUY,
                baseAmount = "1.0", quoteAmount = "50000", quoteCurrency = "USD",
                timestampMillis = 1000L
            ),
            TransactionEntity(
                id = 2, portfolioId = 1, assetId = "bitcoin", way = TransactionWay.WITHDRAW,
                baseAmount = "0.5", quoteAmount = "30000", quoteCurrency = "USD",
                feeAmount = "0.01", feeCurrency = "BTC", timestampMillis = 2000L
            )
        )
        val summary = PortfolioCalculator.computeSummary(txs, assets, CostBasisMethod.WAC)
        // removeQty = 0.51, costRemoved = 0.51 * 50,000 = 25,500; netProceeds = 30,000 -> realized = 4,500
        assertEquals(4_500.0, summary.realizedPnlUsd.toDouble(), 0.01)

        // When fee is paid in quote currency (USD), fee IS deducted from proceeds
        val quoteFeeTxs = listOf(
            txs[0],
            TransactionEntity(
                id = 3, portfolioId = 1, assetId = "bitcoin", way = TransactionWay.WITHDRAW,
                baseAmount = "0.5", quoteAmount = "30000", quoteCurrency = "USD",
                feeAmount = "100", feeCurrency = "USD", timestampMillis = 2000L
            )
        )
        val quoteFeeSummary = PortfolioCalculator.computeSummary(quoteFeeTxs, assets, CostBasisMethod.WAC)
        // costRemoved = 25,000; netProceeds = 29,900 -> realized = 4,900
        assertEquals(4_900.0, quoteFeeSummary.realizedPnlUsd.toDouble(), 0.01)
    }

    @Test
    fun `computeAnalytics feeBreakdown includes transactions with feeUsd only`() {
        val txs = listOf(
            TransactionEntity(
                id = 1, portfolioId = 1, assetId = "bitcoin", way = TransactionWay.BUY,
                baseAmount = "1.0", quoteAmount = "50000", quoteCurrency = "USD",
                feeAmount = null, feeCurrency = null, feeUsd = "12.50", timestampMillis = 1000L
            )
        )
        val summary = PortfolioCalculator.computeSummary(txs, assets, CostBasisMethod.WAC)
        val analytics = PortfolioCalculator.computeAnalytics(summary, txs, assets, mapOf("USD" to 1.0))
        val usdFee = analytics.feeBreakdown.single()
        assertEquals("USD", usdFee.currency)
        assertEquals(12.50, usdFee.amount.toDouble(), 0.01)
        assertEquals(12.50, usdFee.valueUsd.toDouble(), 0.01)
    }

    @Test
    fun `buildPortfolioChart handles extreme 24h change, non-finite values, and invalid sparkline`() {
        val now = 1_700_000_000_000L
        val crashAsset = btc.copy(change24hPct = -100.0, sparkline7d = emptyList())
        val nanChangeAsset = btc.copy(change24hPct = Double.NaN, sparkline7d = emptyList())
        val badSparklineAsset = btc.copy(sparkline7d = listOf(100.0, 200.0, 300.0, 0.0))

        val txs = listOf(
            TransactionEntity(
                id = 1, portfolioId = 1, assetId = "bitcoin", way = TransactionWay.BUY,
                baseAmount = "1", quoteAmount = "50000", quoteCurrency = "USD",
                timestampMillis = now - 86_400_000L
            )
        )

        for (assetVariant in listOf(crashAsset, nanChangeAsset, badSparklineAsset)) {
            val map = mapOf(assetVariant.id to assetVariant)
            val summary = PortfolioCalculator.computeSummary(txs, map, CostBasisMethod.WAC)
            for (range in listOf(TimeRange.H1, TimeRange.D1, TimeRange.W1)) {
                val chart = PortfolioCalculator.buildPortfolioChart(summary, txs, map, range, nowMillis = now)
                assertTrue(chart.isNotEmpty())
                assertTrue(chart.all { it.value.isFinite() && it.value >= 0.0 })
            }
        }
    }

    @Test
    fun `buildPortfolioChart mirrors computeSummary for negative baseAmount and base-asset fees`() {
        val now = 1_700_000_000_000L
        val day = 86_400_000L
        val txs = listOf(
            TransactionEntity(
                id = 1, portfolioId = 1, assetId = "bitcoin", way = TransactionWay.BUY,
                baseAmount = "-1.0", quoteAmount = "100000", quoteCurrency = "USD",
                feeAmount = "0.05", feeCurrency = "BTC", timestampMillis = now - 20 * day
            ),
            TransactionEntity(
                id = 2, portfolioId = 1, assetId = "bitcoin", way = TransactionWay.TRANSFER,
                baseAmount = "0.95", feeAmount = "0.05", feeCurrency = "BTC",
                timestampMillis = now - 10 * day
            ),
            TransactionEntity(
                id = 3, portfolioId = 1, assetId = "bitcoin", way = TransactionWay.WITHDRAW,
                baseAmount = "-0.1", feeAmount = "0.05", feeCurrency = "BTC",
                timestampMillis = now - 5 * day
            )
        )
        val summary = PortfolioCalculator.computeSummary(txs, assets, CostBasisMethod.WAC)
        // Net qty: 1.0 - 0.05 (transfer fee) - (0.1 + 0.05) (withdraw + fee) = 0.80 BTC -> $80,000
        assertEquals(0, summary.holdings.single().quantity.compareTo(BigDecimal("0.80")))

        val flatSeries = mapOf(
            "bitcoin" to listOf(
                io.github.tehcmanmax.stateris.domain.model.ChartPoint(now - 30 * day, 100_000.0),
                io.github.tehcmanmax.stateris.domain.model.ChartPoint(now, 100_000.0)
            )
        )
        val chart = PortfolioCalculator.buildPortfolioChart(
            summary = summary,
            transactions = txs,
            assetsById = assets,
            range = TimeRange.M1,
            assetPriceSeries = flatSeries,
            nowMillis = now
        )
        // Penultimate point (just before now, after all txs) should match 0.80 * $100,000 = $80,000
        assertEquals(80_000.0, chart[chart.size - 2].value, 0.01)
    }

    @Test
    fun `TransactionCsvBalances normalizes signed amounts consistently`() {
        val rows = listOf(
            ParsedCsvRow(
                lineNumber = 1,
                timestampMillis = 1000L,
                way = TransactionWay.BUY,
                baseAmount = "-1.0",
                baseSymbol = "BTC",
                baseName = "Bitcoin",
                baseType = AssetType.CRYPTO,
                quoteAmount = "-50000",
                quoteCurrency = "USD",
                exchange = "Kraken",
                sentFrom = null,
                sentTo = null,
                feeAmount = "-0.02",
                feeCurrency = "BTC",
                broker = null,
                notes = null,
                syncBaseHolding = true,
                affectsQuoteHolding = true,
                dedupKey = "k1"
            ),
            ParsedCsvRow(
                lineNumber = 2,
                timestampMillis = 2000L,
                way = TransactionWay.WITHDRAW,
                baseAmount = "-0.1",
                baseSymbol = "BTC",
                baseName = "Bitcoin",
                baseType = AssetType.CRYPTO,
                quoteAmount = null,
                quoteCurrency = null,
                exchange = "Kraken",
                sentFrom = null,
                sentTo = null,
                feeAmount = "-0.02",
                feeCurrency = "BTC",
                broker = null,
                notes = null,
                syncBaseHolding = false,
                affectsQuoteHolding = false,
                dedupKey = "k2"
            )
        )
        val changes = TransactionCsvBalances.netChanges(rows).toMap()
        assertEquals(0, changes["BTC"]!!.compareTo(BigDecimal("0.88")))
        assertEquals(0, changes["USD"]!!.compareTo(BigDecimal("-50000")))
    }
}
