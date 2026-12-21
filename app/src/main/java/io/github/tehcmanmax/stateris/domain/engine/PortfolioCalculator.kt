package io.github.tehcmanmax.stateris.domain.engine

import io.github.tehcmanmax.stateris.data.local.AssetEntity
import io.github.tehcmanmax.stateris.data.local.PortfolioSnapshotEntity
import io.github.tehcmanmax.stateris.data.local.TransactionEntity
import io.github.tehcmanmax.stateris.domain.model.AllocationSlice
import io.github.tehcmanmax.stateris.domain.model.AnalyticsSnapshot
import io.github.tehcmanmax.stateris.domain.model.AssetType
import io.github.tehcmanmax.stateris.domain.model.ChartPoint
import io.github.tehcmanmax.stateris.domain.model.CostBasisMethod
import io.github.tehcmanmax.stateris.domain.model.FeeBreakdownItem
import io.github.tehcmanmax.stateris.domain.model.HoldingSummary
import io.github.tehcmanmax.stateris.domain.model.MarketDataHealth
import io.github.tehcmanmax.stateris.domain.model.PortfolioSummary
import io.github.tehcmanmax.stateris.domain.model.TimeRange
import io.github.tehcmanmax.stateris.domain.model.TransactionWay
import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Pure, deterministic, exact-precision [BigDecimal] portfolio accounting engine.
 * Supports Weighted Average Cost (WAC), FIFO, and LIFO without floating-point drift.
 */
object PortfolioCalculator {

    private val MC = MathContext.DECIMAL128
    private val EPSILON = BigDecimal("0.0000000001")
    private val DUST_EPSILON = BigDecimal("0.000000000001")
    private val HUNDRED = BigDecimal("100")
    private val MIN_24H_FACTOR = BigDecimal("0.0001")

    private val STABLECOIN_SYMBOLS = setOf(
        "USDT", "USDC", "DAI", "BUSD", "TUSD", "FDUSD", "USDE", "USDD",
        "PYUSD", "FRAX", "LUSD", "GUSD", "CRVUSD", "EURC", "EURS", "RLUSD", "USDS"
    )

    private val PALETTE = listOf(
        0xFF3B82F6L, 0xFF22D3EEL, 0xFF10B981L, 0xFF8B5CF6L,
        0xFFF59E0BL, 0xFFF43F5EL, 0xFF06B6D4L, 0xFFEC4899L,
        0xFF6366F1L, 0xFF14B8A6L
    )

    private data class Lot(
        var quantity: BigDecimal,
        val unitCostUsd: BigDecimal
    )

    fun computeSummary(
        transactions: List<TransactionEntity>,
        assetsById: Map<String, AssetEntity>,
        method: CostBasisMethod,
        fxRatesFromUsd: Map<String, Double> = mapOf("USD" to 1.0)
    ): PortfolioSummary {
        if (transactions.isEmpty()) return PortfolioSummary()

        val sorted = transactions.sortedWith(compareBy<TransactionEntity> { it.timestampMillis }.thenBy { it.id })
        val byAsset = sorted.groupBy { it.assetId }
        val assetsBySymbol = assetsById.values.groupBy { it.symbol.uppercase() }

        val activeHoldings = mutableListOf<HoldingSummary>()
        val closedHoldings = mutableListOf<HoldingSummary>()

        var totalValueUsd = BigDecimal.ZERO
        var totalCostBasisUsd = BigDecimal.ZERO
        var totalChange24hUsd = BigDecimal.ZERO
        var totalUnrealizedUsd = BigDecimal.ZERO
        var totalRealizedUsd = BigDecimal.ZERO
        var totalIncomeUsd = BigDecimal.ZERO
        var totalFeesUsd = BigDecimal.ZERO
        var totalNetInvestedUsd = BigDecimal.ZERO
        var totalOversellCount = 0

        for ((assetId, txs) in byAsset) {
            val asset = assetsById[assetId] ?: continue
            val livePriceUsd = BigDecimal.valueOf(NumberFormatter.safeDouble(asset.currentPriceUsd).coerceAtLeast(0.0))
            var lastTradeUnitUsd = BigDecimal.ZERO

            val lots = ArrayDeque<Lot>()
            var wacQty = BigDecimal.ZERO
            var wacCostUsd = BigDecimal.ZERO
            var realizedUsd = BigDecimal.ZERO
            var incomeUsd = BigDecimal.ZERO
            var assetFeesUsd = BigDecimal.ZERO
            var totalBoughtQty = BigDecimal.ZERO
            var totalSoldQty = BigDecimal.ZERO
            var assetNetInvested = BigDecimal.ZERO
            var assetOversellCount = 0
            val sourceCounts = mutableMapOf<String, Int>()

            for (tx in txs) {
                val qty = NumberFormatter.safeBigDecimal(tx.baseAmount).abs()
                val source = tx.exchange?.takeIf { it.isNotBlank() }
                    ?: tx.broker?.takeIf { it.isNotBlank() }
                    ?: tx.sentTo?.takeIf { it.isNotBlank() && it != "OTHER" }
                    ?: tx.sentFrom?.takeIf { it.isNotBlank() && it != "OTHER" }
                if (source != null) {
                    sourceCounts[source] = (sourceCounts[source] ?: 0) + 1
                }

                val feeUsd = resolveFeeUsd(tx, asset, assetsBySymbol, fxRatesFromUsd)
                assetFeesUsd = assetFeesUsd.add(feeUsd, MC)

                val txTotalUsd = resolveQuoteTotalUsd(tx, qty, asset, assetsBySymbol, fxRatesFromUsd)
                val unitPriceUsd = if (qty > EPSILON && txTotalUsd > BigDecimal.ZERO) {
                    txTotalUsd.divide(qty, MC)
                } else {
                    BigDecimal.ZERO
                }

                // Remember the latest execution price as a fallback valuation (dividends carry cash per share, not a price)
                if (unitPriceUsd > BigDecimal.ZERO && tx.way != TransactionWay.DIVIDEND && tx.way != TransactionWay.TRANSFER) {
                    lastTradeUnitUsd = unitPriceUsd
                }

                // If fee was paid in the base asset itself on a deposit/transfer/withdraw
                val feeInBaseQty = if (tx.feeCurrency.equals(asset.symbol, ignoreCase = true)) {
                    NumberFormatter.safeBigDecimal(tx.feeAmount).abs()
                } else {
                    BigDecimal.ZERO
                }

                when (tx.way) {
                    TransactionWay.BUY -> {
                        if (qty <= EPSILON) continue
                        val lotTotalCost = txTotalUsd.add(feeUsd, MC)
                        val effectiveUnitCost = lotTotalCost.divide(qty, MC)
                        totalBoughtQty = totalBoughtQty.add(qty, MC)
                        assetNetInvested = assetNetInvested.add(lotTotalCost, MC)
                        if (method == CostBasisMethod.WAC) {
                            wacQty = wacQty.add(qty, MC)
                            wacCostUsd = wacCostUsd.add(lotTotalCost, MC)
                        } else {
                            lots.addLast(Lot(qty, effectiveUnitCost))
                        }
                    }

                    TransactionWay.DEPOSIT, TransactionWay.OTHER -> {
                        if (qty <= EPSILON) continue
                        // Deposits carry optional cost basis if quote/unitPriceUsd was supplied
                        val effectiveUnitCost = if (unitPriceUsd > BigDecimal.ZERO) unitPriceUsd else BigDecimal.ZERO
                        val lotCost = effectiveUnitCost.multiply(qty, MC)
                        totalBoughtQty = totalBoughtQty.add(qty, MC)
                        if (lotCost > BigDecimal.ZERO) {
                            assetNetInvested = assetNetInvested.add(lotCost, MC)
                        }
                        if (method == CostBasisMethod.WAC) {
                            wacQty = wacQty.add(qty, MC)
                            wacCostUsd = wacCostUsd.add(lotCost, MC)
                        } else {
                            lots.addLast(Lot(qty, effectiveUnitCost))
                        }
                    }

                    TransactionWay.AIRDROP, TransactionWay.STAKING, TransactionWay.MINING, TransactionWay.FORK -> {
                        if (qty <= EPSILON) continue
                        val fairValueUsd = if (txTotalUsd > BigDecimal.ZERO) txTotalUsd else BigDecimal.ZERO
                        incomeUsd = incomeUsd.add(fairValueUsd, MC)
                        totalBoughtQty = totalBoughtQty.add(qty, MC)
                        // Zero cost basis for acquisition so appreciation is clear (or FMV if provided)
                        val unitCost = if (fairValueUsd > BigDecimal.ZERO) fairValueUsd.divide(qty, MC) else BigDecimal.ZERO
                        if (method == CostBasisMethod.WAC) {
                            wacQty = wacQty.add(qty, MC)
                            wacCostUsd = wacCostUsd.add(fairValueUsd, MC)
                        } else {
                            lots.addLast(Lot(qty, unitCost))
                        }
                    }

                    TransactionWay.SELL -> {
                        if (qty <= EPSILON) continue
                        val netProceeds = txTotalUsd.subtract(feeUsd, MC)
                        totalSoldQty = totalSoldQty.add(qty, MC)
                        assetNetInvested = assetNetInvested.subtract(netProceeds, MC)

                        val costRemoved = removeQuantity(
                            method = method,
                            qtyToRemove = qty,
                            lots = lots,
                            wacQty = wacQty,
                            wacCostUsd = wacCostUsd,
                            onOversell = { assetOversellCount++ }
                        ) { newQty, newCost ->
                            wacQty = newQty
                            wacCostUsd = newCost
                        }
                        realizedUsd = realizedUsd.add(netProceeds.subtract(costRemoved, MC), MC)
                    }

                    TransactionWay.WITHDRAW -> {
                        val removeQty = qty.add(feeInBaseQty, MC)
                        if (removeQty <= EPSILON) continue
                        totalSoldQty = totalSoldQty.add(removeQty, MC)
                        val costRemoved = removeQuantity(
                            method = method,
                            qtyToRemove = removeQty,
                            lots = lots,
                            wacQty = wacQty,
                            wacCostUsd = wacCostUsd,
                            onOversell = { assetOversellCount++ }
                        ) { newQty, newCost ->
                            wacQty = newQty
                            wacCostUsd = newCost
                        }
                        // If user entered proceeds on withdraw, track difference; otherwise reduce basis neutrally
                        if (txTotalUsd > BigDecimal.ZERO) {
                            val netProceeds = if (feeInBaseQty > BigDecimal.ZERO) txTotalUsd else txTotalUsd.subtract(feeUsd, MC)
                            realizedUsd = realizedUsd.add(netProceeds.subtract(costRemoved, MC), MC)
                        }
                        assetNetInvested = assetNetInvested.subtract(costRemoved, MC)
                    }

                    TransactionWay.TRANSFER -> {
                        // Internal transfer: quantity stays constant except any network fee paid in the base asset
                        if (feeInBaseQty > EPSILON) {
                            removeQuantity(
                                method = method,
                                qtyToRemove = feeInBaseQty,
                                lots = lots,
                                wacQty = wacQty,
                                wacCostUsd = wacCostUsd,
                                onOversell = { assetOversellCount++ }
                            ) { newQty, newCost ->
                                wacQty = newQty
                                wacCostUsd = newCost
                            }
                        }
                    }

                    TransactionWay.DIVIDEND -> {
                        val divUsd = txTotalUsd.subtract(feeUsd, MC).coerceAtLeastZero()
                        incomeUsd = incomeUsd.add(divUsd, MC)
                    }
                }
            }

            val remainingQty = if (method == CostBasisMethod.WAC) {
                wacQty.coerceAtLeastZero()
            } else {
                lots.fold(BigDecimal.ZERO) { acc, l -> acc.add(l.quantity, MC) }.coerceAtLeastZero()
            }

            val remainingCostUsd = if (method == CostBasisMethod.WAC) {
                wacCostUsd.coerceAtLeastZero()
            } else {
                lots.fold(BigDecimal.ZERO) { acc, l -> acc.add(l.quantity.multiply(l.unitCostUsd, MC), MC) }.coerceAtLeastZero()
            }

            val cleanQty = if (remainingQty.abs() < DUST_EPSILON || remainingQty <= EPSILON) BigDecimal.ZERO else remainingQty
            val cleanCost = if (cleanQty.signum() == 0 || remainingCostUsd.abs() < DUST_EPSILON) BigDecimal.ZERO else remainingCostUsd
            val avgBuyPrice = if (cleanQty > EPSILON) cleanCost.divide(cleanQty, MC) else BigDecimal.ZERO
            // No live quote (unknown ticker, feed outage, manual asset without a price): value the position at the
            // last trade price instead of $0, so it still counts toward totals and does not show a -100% loss.
            val fallbackUnitUsd = if (lastTradeUnitUsd > BigDecimal.ZERO) lastTradeUnitUsd else avgBuyPrice
            val isPriceEstimated = livePriceUsd <= BigDecimal.ZERO && fallbackUnitUsd > BigDecimal.ZERO
            val currentPriceUsd = if (isPriceEstimated) fallbackUnitUsd else livePriceUsd
            val marketValueUsd = cleanQty.multiply(currentPriceUsd, MC)

            val netCostForBreakEven = cleanCost.subtract(realizedUsd, MC).subtract(incomeUsd, MC).coerceAtLeastZero()
            val breakEven = if (cleanQty > EPSILON) netCostForBreakEven.divide(cleanQty, MC) else BigDecimal.ZERO

            val unrealizedUsd = marketValueUsd.subtract(cleanCost, MC)
            val unrealizedPct = if (cleanCost > EPSILON) {
                unrealizedUsd.divide(cleanCost, MC).toDouble() * 100.0
            } else 0.0

            val change24hPct = if (isPriceEstimated || !asset.change24hPct.isFinite()) 0.0 else asset.change24hPct
            val factor24h = BigDecimal.ONE.add(BigDecimal.valueOf(change24hPct).divide(HUNDRED, MC), MC)
            val prevValue24h = if (factor24h > MIN_24H_FACTOR) {
                marketValueUsd.divide(factor24h, MC)
            } else {
                marketValueUsd
            }
            val change24hUsd = marketValueUsd.subtract(prevValue24h, MC)

            val summary = HoldingSummary(
                assetId = asset.id,
                symbol = asset.symbol,
                name = asset.name,
                type = asset.type,
                imageUrl = asset.imageUrl,
                accentColor = asset.accentColor,
                quantity = cleanQty,
                currentPriceUsd = currentPriceUsd,
                change24hPct = change24hPct,
                marketValueUsd = marketValueUsd,
                change24hUsd = change24hUsd,
                costBasisUsd = cleanCost,
                averageBuyPriceUsd = avgBuyPrice,
                breakEvenPriceUsd = breakEven,
                unrealizedPnlUsd = unrealizedUsd,
                unrealizedPnlPct = unrealizedPct,
                realizedPnlUsd = realizedUsd,
                totalIncomeUsd = incomeUsd,
                totalFeesUsd = assetFeesUsd,
                totalBoughtQty = totalBoughtQty,
                totalSoldQty = totalSoldQty,
                allocationPct = 0.0,
                sparkline7d = asset.sparkline7d,
                transactionCount = txs.size,
                primarySource = sourceCounts.maxByOrNull { it.value }?.key,
                isWatched = asset.isWatchlisted,
                isPriceEstimated = isPriceEstimated,
                oversellCount = assetOversellCount
            )

            totalFeesUsd = totalFeesUsd.add(assetFeesUsd, MC)
            totalRealizedUsd = totalRealizedUsd.add(realizedUsd, MC)
            totalIncomeUsd = totalIncomeUsd.add(incomeUsd, MC)
            totalNetInvestedUsd = totalNetInvestedUsd.add(assetNetInvested, MC)
            totalOversellCount += assetOversellCount

            if (cleanQty > EPSILON) {
                activeHoldings.add(summary)
                totalValueUsd = totalValueUsd.add(marketValueUsd, MC)
                totalCostBasisUsd = totalCostBasisUsd.add(cleanCost, MC)
                totalChange24hUsd = totalChange24hUsd.add(change24hUsd, MC)
                totalUnrealizedUsd = totalUnrealizedUsd.add(unrealizedUsd, MC)
            } else {
                closedHoldings.add(summary)
            }
        }

        val sortedActiveHoldings = activeHoldings.sortedByDescending { it.marketValueUsd }
        val allocations = NumberFormatter.allocatePercentagesHamilton(
            values = sortedActiveHoldings.map { it.marketValueUsd },
            decimals = 2
        )
        val holdingsWithAllocation = sortedActiveHoldings.mapIndexed { idx, h ->
            h.copy(allocationPct = allocations[idx])
        }

        val prevTotal24h = totalValueUsd.subtract(totalChange24hUsd, MC)
        val totalChange24hPct = if (prevTotal24h > MIN_24H_FACTOR) {
            totalChange24hUsd.divide(prevTotal24h, MC).multiply(HUNDRED, MC).toDouble()
        } else 0.0

        val unrealizedPct = if (totalCostBasisUsd > EPSILON) {
            totalUnrealizedUsd.divide(totalCostBasisUsd, MC).toDouble() * 100.0
        } else 0.0

        val totalPnlUsd = totalUnrealizedUsd.add(totalRealizedUsd, MC).add(totalIncomeUsd, MC)
        val denominator = if (totalCostBasisUsd > EPSILON) totalCostBasisUsd else totalNetInvestedUsd.abs()
        val totalPnlPct = if (denominator > EPSILON) {
            totalPnlUsd.divide(denominator, MC).toDouble() * 100.0
        } else 0.0

        return PortfolioSummary(
            totalValueUsd = totalValueUsd,
            totalCostBasisUsd = totalCostBasisUsd,
            netInvestedUsd = totalNetInvestedUsd.coerceAtLeastZero(),
            change24hUsd = totalChange24hUsd,
            change24hPct = totalChange24hPct,
            unrealizedPnlUsd = totalUnrealizedUsd,
            unrealizedPnlPct = unrealizedPct,
            realizedPnlUsd = totalRealizedUsd,
            totalIncomeUsd = totalIncomeUsd,
            totalPnlUsd = totalPnlUsd,
            totalPnlPct = totalPnlPct,
            totalFeesUsd = totalFeesUsd,
            holdings = holdingsWithAllocation,
            closedHoldings = closedHoldings.sortedByDescending { it.realizedPnlUsd.abs() },
            transactionCount = transactions.size,
            oversellCount = totalOversellCount
        )
    }

    fun computeAnalytics(
        summary: PortfolioSummary,
        transactions: List<TransactionEntity>,
        assetsById: Map<String, AssetEntity>,
        fxRatesFromUsd: Map<String, Double>
    ): AnalyticsSnapshot {
        val totalVal = summary.totalValueUsd.toDouble()
        val holdings = summary.holdings

        // 1. Allocation by Asset (top 7 + "Other")
        val topSlices = holdings.take(7).mapIndexed { idx, h ->
            AllocationSlice(
                id = h.assetId,
                label = h.symbol,
                sublabel = h.name,
                valueUsd = h.marketValueUsd.toDouble(),
                percentage = h.allocationPct,
                colorHex = if (h.accentColor != 0L) h.accentColor else PALETTE[idx % PALETTE.size]
            )
        }.toMutableList()
        if (holdings.size > 7) {
            val rest = holdings.drop(7)
            val restVal = rest.sumOf { it.marketValueUsd.toDouble() }
            val restPct = if (totalVal > 0) restVal / totalVal * 100.0 else 0.0
            topSlices.add(
                AllocationSlice(
                    id = "other",
                    label = "Other",
                    sublabel = "${rest.size} assets",
                    valueUsd = restVal,
                    percentage = restPct,
                    colorHex = 0xFF64748BL
                )
            )
        }

        // 2. Allocation by Asset Class
        val classColors = mapOf(
            AssetType.CRYPTO to 0xFF3B82F6L,
            AssetType.STOCK to 0xFF10B981L,
            AssetType.FUND to 0xFF8B5CF6L,
            AssetType.COMMODITY to 0xFFF59E0BL,
            AssetType.INDEX to 0xFF06B6D4L,
            AssetType.FOREX to 0xFFEC4899L,
            AssetType.FIAT to 0xFF64748BL
        )
        val byClass = holdings.groupBy { it.type }.map { (type, list) ->
            val v = list.sumOf { it.marketValueUsd.toDouble() }
            AllocationSlice(
                id = type.name,
                label = type.label,
                sublabel = "${list.size} ${if (list.size == 1) "asset" else "assets"}",
                valueUsd = v,
                percentage = if (totalVal > 0) v / totalVal * 100.0 else 0.0,
                colorHex = classColors[type] ?: 0xFF3B82F6L
            )
        }.sortedByDescending { it.valueUsd }

        // 3. Allocation by Exchange / Wallet Source
        val bySource = holdings.groupBy { it.primarySource ?: "Manual / Unassigned" }
            .entries
            .sortedByDescending { e -> e.value.sumOf { it.marketValueUsd.toDouble() } }
            .mapIndexed { idx, (source, list) ->
                val v = list.sumOf { it.marketValueUsd.toDouble() }
                AllocationSlice(
                    id = source,
                    label = source,
                    sublabel = "${list.size} ${if (list.size == 1) "asset" else "assets"}",
                    valueUsd = v,
                    percentage = if (totalVal > 0) v / totalVal * 100.0 else 0.0,
                    colorHex = PALETTE[idx % PALETTE.size]
                )
            }

        // 4. Fee breakdown by currency
        val assetsBySymbol = assetsById.values.groupBy { it.symbol.uppercase() }
        val feeMap = mutableMapOf<String, Pair<BigDecimal, BigDecimal>>()
        for (tx in transactions) {
            val feeAmt = NumberFormatter.safeBigDecimal(tx.feeAmount).abs()
            val asset = assetsById[tx.assetId]
            val feeUsd = if (asset != null) {
                resolveFeeUsd(tx, asset, assetsBySymbol, fxRatesFromUsd)
            } else {
                NumberFormatter.safeBigDecimal(tx.feeUsd).abs()
            }
            if (feeAmt <= EPSILON && feeUsd <= EPSILON) continue
            if (feeAmt <= EPSILON) {
                val prev = feeMap["USD"] ?: (BigDecimal.ZERO to BigDecimal.ZERO)
                feeMap["USD"] = prev.first.add(feeUsd, MC) to prev.second.add(feeUsd, MC)
            } else {
                val cur = (tx.feeCurrency ?: tx.quoteCurrency ?: "USD").uppercase()
                val prev = feeMap[cur] ?: (BigDecimal.ZERO to BigDecimal.ZERO)
                feeMap[cur] = prev.first.add(feeAmt, MC) to prev.second.add(feeUsd, MC)
            }
        }
        val feeBreakdown = feeMap.map { (cur, pair) ->
            FeeBreakdownItem(cur, pair.first, pair.second)
        }.sortedByDescending { it.valueUsd }

        // 5. Diversification score (0-100 using normalized Herfindahl-Hirschman Index)
        val hhi = holdings.sumOf {
            val w = it.allocationPct / 100.0
            w * w
        }
        val diversification = when {
            holdings.isEmpty() -> 0
            holdings.size == 1 -> 15
            else -> {
                val effectiveN = if (hhi > 0.0) 1.0 / hhi else 1.0
                ((effectiveN / 8.0).coerceAtMost(1.0) * 100.0).roundToInt().coerceIn(10, 100)
            }
        }

        val stableVal = holdings.filter {
            it.type == AssetType.FIAT || it.symbol.uppercase() in STABLECOIN_SYMBOLS
        }.sumOf { it.marketValueUsd.toDouble() }
        val cryptoVal = holdings.filter { it.type == AssetType.CRYPTO }.sumOf { it.marketValueUsd.toDouble() }
        val largest = holdings.maxByOrNull { it.allocationPct }

        return AnalyticsSnapshot(
            summary = summary,
            byAsset = topSlices,
            byAssetClass = byClass,
            bySource = bySource,
            topGainers24h = holdings.filter { it.change24hPct > 0 }.sortedByDescending { it.change24hPct }.take(5),
            topLosers24h = holdings.filter { it.change24hPct < 0 }.sortedBy { it.change24hPct }.take(5),
            topWinnersAllTime = holdings.filter { it.unrealizedPnlUsd > BigDecimal.ZERO }
                .sortedByDescending { it.unrealizedPnlUsd }.take(5),
            topLosersAllTime = holdings.filter { it.unrealizedPnlUsd < BigDecimal.ZERO }
                .sortedBy { it.unrealizedPnlUsd }.take(5),
            feeBreakdown = feeBreakdown,
            diversificationScore = diversification,
            stablecoinRatioPct = if (totalVal > 0) stableVal / totalVal * 100.0 else 0.0,
            cryptoRatioPct = if (totalVal > 0) cryptoVal / totalVal * 100.0 else 0.0,
            largestPositionLabel = largest?.symbol ?: "—",
            largestPositionPct = largest?.allocationPct ?: 0.0
        )
    }

    /**
     * Reconstructs a smooth portfolio equity curve for [range] combining:
     * 1. Cached live historical prices per holding ([assetPriceSeries]), or 7d sparklines
     * 2. Actual historical transaction holdings at each timestamp
     * 3. Stored local [snapshots] when available
     */
    fun buildPortfolioChart(
        summary: PortfolioSummary,
        transactions: List<TransactionEntity>,
        assetsById: Map<String, AssetEntity>,
        range: TimeRange,
        assetPriceSeries: Map<String, List<ChartPoint>> = emptyMap(),
        snapshots: List<PortfolioSnapshotEntity> = emptyList(),
        nowMillis: Long = System.currentTimeMillis()
    ): List<ChartPoint> {
        val currentTotal = summary.totalValueUsd.toDouble()
        if (summary.holdings.isEmpty() && transactions.isEmpty()) return emptyList()

        val sortedTxs = transactions.sortedBy { it.timestampMillis }
        val earliestTx = sortedTxs.firstOrNull()?.timestampMillis ?: (nowMillis - range.durationMillis)
        val startMillis = if (range == TimeRange.ALL) {
            minOf(earliestTx, nowMillis - 7L * 86_400_000L)
        } else {
            nowMillis - range.durationMillis
        }

        val numPoints = 48
        val step = ((nowMillis - startMillis).coerceAtLeast(60_000L)) / numPoints

        val points = ArrayList<ChartPoint>(numPoints + 1)
        val hasSparkline = summary.holdings.any { it.sparkline7d.size >= 4 }
        // Same fallback valuation as computeSummary for assets without a live quote
        val fallbackPrice = (summary.holdings + summary.closedHoldings)
            .associate { it.assetId to it.currentPriceUsd.toDouble() }
        val hasSeries = assetPriceSeries.values.any { it.size >= 2 }

        for (i in 0..numPoints) {
            val t = if (i == numPoints) nowMillis else startMillis + step * i
            val fraction = i.toDouble() / numPoints.toDouble()

            // For the final point, anchor strictly to live total value
            if (i == numPoints) {
                points.add(ChartPoint(nowMillis, currentTotal))
                continue
            }

            // Compute cumulative holdings quantity up to timestamp t
            val qtyAtT = mutableMapOf<String, Double>()
            if (sortedTxs.isNotEmpty() && (range == TimeRange.M1 || range == TimeRange.M3 || range == TimeRange.Y1 || range == TimeRange.ALL)) {
                for (tx in sortedTxs) {
                    if (tx.timestampMillis > t) break
                    val q = NumberFormatter.safeBigDecimal(tx.baseAmount).abs().toDouble()
                    val asset = assetsById[tx.assetId]
                    val feeInBase = if (asset != null && tx.feeCurrency.equals(asset.symbol, ignoreCase = true)) {
                        NumberFormatter.safeBigDecimal(tx.feeAmount).abs().toDouble()
                    } else {
                        0.0
                    }
                    val prev = qtyAtT[tx.assetId] ?: 0.0
                    qtyAtT[tx.assetId] = when (tx.way) {
                        TransactionWay.BUY -> prev + q
                        TransactionWay.WITHDRAW -> (prev - (q + feeInBase)).coerceAtLeast(0.0)
                        TransactionWay.TRANSFER -> (prev - feeInBase).coerceAtLeast(0.0)
                        else -> when {
                            tx.way.addsQuantity -> prev + q
                            tx.way.removesQuantity -> (prev - q).coerceAtLeast(0.0)
                            else -> prev
                        }
                    }
                }
            } else {
                // For short windows (1H/24H/1W), show live holdings' price trajectory smoothly
                for (h in summary.holdings) {
                    qtyAtT[h.assetId] = h.quantity.toDouble()
                }
            }

            var valueAtT = 0.0
            for ((assetId, q) in qtyAtT) {
                if (q <= 1e-12) continue
                val asset = assetsById[assetId] ?: continue
                val livePrice = asset.currentPriceUsd.takeIf { it.isFinite() && it > 0.0 } ?: fallbackPrice[assetId] ?: 0.0
                val series = assetPriceSeries[assetId]
                val priceAtT = when {
                    hasSeries && !series.isNullOrEmpty() -> interpolateSeries(series, t, livePrice)
                    hasSparkline && asset.sparkline7d.size >= 4 -> {
                        val sp = asset.sparkline7d
                        val spIdx = when (range) {
                            TimeRange.H1 -> {
                                val tailStart = (sp.size - 4).coerceAtLeast(0)
                                tailStart + fraction * (sp.size - 1 - tailStart)
                            }
                            TimeRange.D1 -> {
                                val tailStart = (sp.size * 6 / 7).coerceAtLeast(0)
                                tailStart + fraction * (sp.size - 1 - tailStart)
                            }
                            else -> fraction * (sp.size - 1)
                        }
                        val rawSp = interpolateIndex(sp, spIdx)
                        val lastSp = sp.lastOrNull()?.takeIf { it.isFinite() && it > 0.0 }
                        // Normalize sparkline to current live price
                        if (lastSp != null) rawSp * (livePrice / lastSp) else livePrice
                    }
                    else -> {
                        // Linear fallback anchored to 24h change or avg buy price
                        val safeChange24h = if (asset.change24hPct.isFinite()) asset.change24hPct else 0.0
                        val startPrice = when (range) {
                            TimeRange.H1 -> {
                                val factor = (1.0 + (safeChange24h / 100.0) / 12.0).coerceAtLeast(0.0001)
                                livePrice / factor
                            }
                            TimeRange.D1 -> {
                                val factor = (1.0 + safeChange24h / 100.0).coerceAtLeast(0.0001)
                                livePrice / factor
                            }
                            else -> {
                                val h = summary.holdings.firstOrNull { it.assetId == assetId }
                                val avg = h?.averageBuyPriceUsd?.toDouble() ?: 0.0
                                if (avg.isFinite() && avg > 0.0) avg else livePrice
                            }
                        }
                        startPrice + (livePrice - startPrice) * fraction
                    }
                }
                val safePriceAtT = if (priceAtT.isFinite()) priceAtT.coerceAtLeast(0.0) else livePrice
                valueAtT += q * safePriceAtT
            }

            // If a recorded local snapshot exists very close to t, blend it in
            val nearSnap = snapshots.minByOrNull { abs(it.bucketTimestampMillis - t) }
            if (nearSnap != null && abs(nearSnap.bucketTimestampMillis - t) <= step / 2 && nearSnap.totalValueUsd > 0.0) {
                valueAtT = nearSnap.totalValueUsd
            }

            points.add(ChartPoint(t, valueAtT.coerceAtLeast(0.0)))
        }

        return points
    }

    private fun interpolateSeries(series: List<ChartPoint>, targetTs: Long, fallback: Double): Double {
        if (series.isEmpty()) return fallback
        if (targetTs <= series.first().timestampMillis) return series.first().value
        if (targetTs >= series.last().timestampMillis) return series.last().value
        var lo = 0
        var hi = series.lastIndex
        while (lo <= hi) {
            val mid = (lo + hi) ushr 1
            val mt = series[mid].timestampMillis
            if (mt == targetTs) return series[mid].value
            if (mt < targetTs) lo = mid + 1 else hi = mid - 1
        }
        val p1 = series[(lo - 1).coerceAtLeast(0)]
        val p2 = series[lo.coerceAtMost(series.lastIndex)]
        val span = (p2.timestampMillis - p1.timestampMillis).coerceAtLeast(1L)
        val frac = (targetTs - p1.timestampMillis).toDouble() / span.toDouble()
        return p1.value + (p2.value - p1.value) * frac
    }

    private fun interpolateIndex(values: List<Double>, idx: Double): Double {
        if (values.isEmpty()) return 0.0
        val clamped = idx.coerceIn(0.0, (values.size - 1).toDouble())
        val lo = clamped.toInt()
        val hi = (lo + 1).coerceAtMost(values.lastIndex)
        val frac = clamped - lo
        return values[lo] + (values[hi] - values[lo]) * frac
    }

    private inline fun removeQuantity(
        method: CostBasisMethod,
        qtyToRemove: BigDecimal,
        lots: ArrayDeque<Lot>,
        wacQty: BigDecimal,
        wacCostUsd: BigDecimal,
        onOversell: () -> Unit = {},
        updateWac: (BigDecimal, BigDecimal) -> Unit
    ): BigDecimal {
        if (method == CostBasisMethod.WAC) {
            if (wacQty <= EPSILON) {
                if (qtyToRemove > DUST_EPSILON) onOversell()
                updateWac(BigDecimal.ZERO, BigDecimal.ZERO)
                return BigDecimal.ZERO
            }
            if (qtyToRemove.subtract(wacQty, MC) > DUST_EPSILON) {
                onOversell()
            }
            val removedQty = qtyToRemove.min(wacQty)
            val rawNextQty = wacQty.subtract(removedQty, MC)
            val isClosing = rawNextQty.abs() < DUST_EPSILON || rawNextQty <= EPSILON
            val nextQty = if (isClosing) BigDecimal.ZERO else rawNextQty.coerceAtLeastZero()
            val costRemoved = if (isClosing) {
                wacCostUsd
            } else {
                wacCostUsd.divide(wacQty, MC).multiply(removedQty, MC)
            }
            val rawNextCost = if (isClosing) BigDecimal.ZERO else wacCostUsd.subtract(costRemoved, MC)
            val nextCost = if (rawNextCost.abs() < DUST_EPSILON) BigDecimal.ZERO else rawNextCost.coerceAtLeastZero()
            updateWac(nextQty, nextCost)
            return costRemoved
        }

        var remaining = qtyToRemove
        var costRemoved = BigDecimal.ZERO
        while (remaining > DUST_EPSILON && lots.isNotEmpty()) {
            val lot = if (method == CostBasisMethod.FIFO) lots.first() else lots.last()
            val take = remaining.min(lot.quantity)
            costRemoved = costRemoved.add(take.multiply(lot.unitCostUsd, MC), MC)
            lot.quantity = lot.quantity.subtract(take, MC)
            remaining = remaining.subtract(take, MC)
            if (lot.quantity.abs() < DUST_EPSILON || lot.quantity <= EPSILON) {
                if (method == CostBasisMethod.FIFO) lots.removeFirst() else lots.removeLast()
            }
        }
        if (remaining > DUST_EPSILON) {
            onOversell()
        }
        return costRemoved
    }

    private fun resolveQuoteTotalUsd(
        tx: TransactionEntity,
        baseQty: BigDecimal,
        baseAsset: AssetEntity,
        assetsBySymbol: Map<String, List<AssetEntity>>,
        fxRatesFromUsd: Map<String, Double>
    ): BigDecimal {
        val quoteAmt = NumberFormatter.safeBigDecimal(tx.quoteAmount).abs()
        if (quoteAmt > BigDecimal.ZERO) {
            val quoteCur = (tx.quoteCurrency ?: "USD").uppercase()
            val quoteToUsd = currencyUnitPriceUsd(quoteCur, baseAsset, assetsBySymbol, fxRatesFromUsd)
            return quoteAmt.multiply(quoteToUsd, MC)
        }
        val explicitUnit = NumberFormatter.safeBigDecimal(tx.unitPriceUsd).abs()
        if (explicitUnit > BigDecimal.ZERO && baseQty > BigDecimal.ZERO) {
            return explicitUnit.multiply(baseQty, MC)
        }
        return BigDecimal.ZERO
    }

    private fun resolveFeeUsd(
        tx: TransactionEntity,
        baseAsset: AssetEntity,
        assetsBySymbol: Map<String, List<AssetEntity>>,
        fxRatesFromUsd: Map<String, Double>
    ): BigDecimal {
        val explicitFeeUsd = NumberFormatter.safeBigDecimal(tx.feeUsd).abs()
        if (explicitFeeUsd > BigDecimal.ZERO) return explicitFeeUsd
        val feeAmt = NumberFormatter.safeBigDecimal(tx.feeAmount).abs()
        if (feeAmt <= BigDecimal.ZERO) return BigDecimal.ZERO
        val feeCur = (tx.feeCurrency ?: tx.quoteCurrency ?: "USD").uppercase()
        val unitUsd = currencyUnitPriceUsd(feeCur, baseAsset, assetsBySymbol, fxRatesFromUsd)
        return feeAmt.multiply(unitUsd, MC)
    }

    private fun currencyUnitPriceUsd(
        code: String,
        baseAsset: AssetEntity,
        assetsBySymbol: Map<String, List<AssetEntity>>,
        fxRatesFromUsd: Map<String, Double>
    ): BigDecimal {
        val upper = code.uppercase()
        if (upper in setOf("USD", "USDT", "USDC", "DAI", "BUSD", "FDUSD", "TUSD", "USDE", "PYUSD", "USDS")) {
            return BigDecimal.ONE
        }
        if (upper == baseAsset.symbol.uppercase() && baseAsset.currentPriceUsd.isFinite() && baseAsset.currentPriceUsd > 0.0) {
            return BigDecimal.valueOf(baseAsset.currentPriceUsd)
        }
        val fxFromUsd = fxRatesFromUsd[upper]
        if (fxFromUsd != null && fxFromUsd.isFinite() && fxFromUsd > 0.0) {
            return BigDecimal.ONE.divide(BigDecimal.valueOf(fxFromUsd), MC)
        }
        val matchedAsset = assetsBySymbol[upper]?.firstOrNull { it.currentPriceUsd.isFinite() && it.currentPriceUsd > 0.0 }
        if (matchedAsset != null) {
            return BigDecimal.valueOf(matchedAsset.currentPriceUsd)
        }
        val fallbackFx = MarketDataHealth.defaultFxFallback(upper)
        return if (fallbackFx.isFinite() && fallbackFx > 0.0) {
            BigDecimal.ONE.divide(BigDecimal.valueOf(fallbackFx), 12, RoundingMode.HALF_UP)
        } else {
            BigDecimal.ONE
        }
    }

    private fun BigDecimal.coerceAtLeastZero(): BigDecimal =
        if (this.signum() < 0) BigDecimal.ZERO else this
}
