package io.github.tehcmanmax.stateris.domain.model

import java.math.BigDecimal

data class HoldingSummary(
    val assetId: String,
    val symbol: String,
    val name: String,
    val type: AssetType,
    val imageUrl: String?,
    val accentColor: Long,
    val quantity: BigDecimal,
    val currentPriceUsd: BigDecimal,
    val change24hPct: Double,
    val marketValueUsd: BigDecimal,
    val change24hUsd: BigDecimal,
    val costBasisUsd: BigDecimal,
    val averageBuyPriceUsd: BigDecimal,
    val breakEvenPriceUsd: BigDecimal,
    val unrealizedPnlUsd: BigDecimal,
    val unrealizedPnlPct: Double,
    val realizedPnlUsd: BigDecimal,
    val totalIncomeUsd: BigDecimal,
    val totalFeesUsd: BigDecimal,
    val totalBoughtQty: BigDecimal,
    val totalSoldQty: BigDecimal,
    val allocationPct: Double,
    val sparkline7d: List<Double>,
    val transactionCount: Int,
    val primarySource: String?,
    val isWatched: Boolean,
    /** True when no live quote exists and [currentPriceUsd] is the last trade price (or average cost). */
    val isPriceEstimated: Boolean = false,
    val oversellCount: Int = 0
) {
    val totalPnlUsd: BigDecimal get() = unrealizedPnlUsd + realizedPnlUsd + totalIncomeUsd
}

data class PortfolioSummary(
    val totalValueUsd: BigDecimal = BigDecimal.ZERO,
    val totalCostBasisUsd: BigDecimal = BigDecimal.ZERO,
    val netInvestedUsd: BigDecimal = BigDecimal.ZERO,
    val change24hUsd: BigDecimal = BigDecimal.ZERO,
    val change24hPct: Double = 0.0,
    val unrealizedPnlUsd: BigDecimal = BigDecimal.ZERO,
    val unrealizedPnlPct: Double = 0.0,
    val realizedPnlUsd: BigDecimal = BigDecimal.ZERO,
    val totalIncomeUsd: BigDecimal = BigDecimal.ZERO,
    val totalPnlUsd: BigDecimal = BigDecimal.ZERO,
    val totalPnlPct: Double = 0.0,
    val totalFeesUsd: BigDecimal = BigDecimal.ZERO,
    val holdings: List<HoldingSummary> = emptyList(),
    val closedHoldings: List<HoldingSummary> = emptyList(),
    val transactionCount: Int = 0,
    val oversellCount: Int = 0
)

data class ChartPoint(
    val timestampMillis: Long,
    val value: Double
)

data class AllocationSlice(
    val id: String,
    val label: String,
    val sublabel: String,
    val valueUsd: Double,
    val percentage: Double,
    val colorHex: Long
)

data class FeeBreakdownItem(
    val currency: String,
    val amount: BigDecimal,
    val valueUsd: BigDecimal
)

data class AnalyticsSnapshot(
    val summary: PortfolioSummary = PortfolioSummary(),
    val byAsset: List<AllocationSlice> = emptyList(),
    val byAssetClass: List<AllocationSlice> = emptyList(),
    val bySource: List<AllocationSlice> = emptyList(),
    val topGainers24h: List<HoldingSummary> = emptyList(),
    val topLosers24h: List<HoldingSummary> = emptyList(),
    val topWinnersAllTime: List<HoldingSummary> = emptyList(),
    val topLosersAllTime: List<HoldingSummary> = emptyList(),
    val feeBreakdown: List<FeeBreakdownItem> = emptyList(),
    val diversificationScore: Int = 0, // 0..100 based on inverse Herfindahl index
    val stablecoinRatioPct: Double = 0.0,
    val cryptoRatioPct: Double = 0.0,
    val largestPositionLabel: String = "—",
    val largestPositionPct: Double = 0.0
)

data class MarketDataHealth(
    val lastPriceRefreshMillis: Long = 0L,
    val lastPriceSource: String = "Cached",
    val lastFxSource: String = "Default",
    val fxRatesFromUsd: Map<String, Double> = mapOf("USD" to 1.0),
    val btcPriceUsd: Double = 0.0,
    val ethPriceUsd: Double = 0.0
) {
    fun rateFor(currency: DisplayCurrency): Double = when (currency) {
        DisplayCurrency.USD -> 1.0
        DisplayCurrency.BTC -> if (btcPriceUsd > 0.0) 1.0 / btcPriceUsd else 0.0
        DisplayCurrency.ETH -> if (ethPriceUsd > 0.0) 1.0 / ethPriceUsd else 0.0
        else -> fxRatesFromUsd[currency.code] ?: defaultFxFallback(currency.code)
    }

    companion object {
        fun defaultFxFallback(code: String): Double = when (code.uppercase()) {
            "USD", "USDT", "USDC", "DAI", "BUSD", "FDUSD", "USDE", "TUSD" -> 1.0
            "EUR" -> 0.92
            "GBP" -> 0.79
            "CHF" -> 0.88
            "JPY" -> 150.0
            "CAD" -> 1.38
            "AUD" -> 1.53
            "PLN" -> 4.02
            "SEK" -> 10.6
            "BRL" -> 5.7
            "INR" -> 84.5
            else -> 1.0
        }
    }
}

data class WalletSyncResult(
    val walletId: Long,
    val walletLabel: String,
    val blockchain: Blockchain,
    val newInflows: Int,
    val newOutflows: Int,
    val totalSyncedTokens: Int,
    val nativeBalance: BigDecimal,
    val providerUsed: String,
    val error: String? = null
)
