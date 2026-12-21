package io.github.tehcmanmax.stateris.ui.analytics

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.PieChart
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.tehcmanmax.stateris.data.preferences.UserPreferences
import io.github.tehcmanmax.stateris.data.repository.StaterisRepository
import io.github.tehcmanmax.stateris.domain.engine.NumberFormatter
import io.github.tehcmanmax.stateris.domain.engine.PortfolioCalculator
import io.github.tehcmanmax.stateris.domain.model.AlertCondition
import io.github.tehcmanmax.stateris.domain.model.AllocationSlice
import io.github.tehcmanmax.stateris.domain.model.AnalyticsSnapshot
import io.github.tehcmanmax.stateris.ui.components.AssetBadge
import io.github.tehcmanmax.stateris.ui.components.ChangePill
import io.github.tehcmanmax.stateris.ui.components.DonutAllocationChart
import io.github.tehcmanmax.stateris.ui.components.EmptyStateCard
import io.github.tehcmanmax.stateris.ui.components.MetricTile
import io.github.tehcmanmax.stateris.ui.components.SectionHeader
import io.github.tehcmanmax.stateris.ui.components.StaterisCard
import io.github.tehcmanmax.stateris.ui.components.TagPill
import io.github.tehcmanmax.stateris.ui.theme.StaterisThemeTokens
import io.github.tehcmanmax.stateris.ui.theme.tnum
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import io.github.tehcmanmax.stateris.ui.components.StaterisSwitch
import io.github.tehcmanmax.stateris.ui.components.staterisChipBorder
import io.github.tehcmanmax.stateris.ui.components.staterisChipColors

private enum class BreakdownMode(val label: String) {
    ASSET("By Asset"),
    CLASS("Asset Class"),
    SOURCE("Exchange / Wallet")
}

@Composable
fun AnalyticsScreen(
    repo: StaterisRepository,
    onOpenAsset: (String) -> Unit,
    bottomPadding: PaddingValues = PaddingValues(0.dp)
) {
    val scope = rememberCoroutineScope()
    val ext = StaterisThemeTokens.ext
    val assets by repo.assets.collectAsStateWithLifecycle(initialValue = emptyList())
    val txs by repo.transactions.collectAsStateWithLifecycle(initialValue = emptyList())
    val alerts by repo.alerts.collectAsStateWithLifecycle(initialValue = emptyList())
    val prefs by repo.prefs.preferences.collectAsStateWithLifecycle(initialValue = UserPreferences())
    val health by repo.marketHealth.collectAsStateWithLifecycle()

    var mode by remember { mutableStateOf(BreakdownMode.ASSET) }
    var selectedSlice by remember(mode) { mutableStateOf<AllocationSlice?>(null) }

    val currency = prefs.displayCurrency
    val rate = health.rateFor(currency)
    val discreet = prefs.discreetMode

    val assetsById = remember(assets) { assets.associateBy { it.id } }
    val filteredTxs = remember(txs, prefs.selectedPortfolioId) {
        if (prefs.selectedPortfolioId == 0L) txs else txs.filter { it.portfolioId == prefs.selectedPortfolioId }
    }
    val analytics by produceState(
        initialValue = AnalyticsSnapshot(),
        filteredTxs,
        assetsById,
        prefs.costBasisMethod,
        health.fxRatesFromUsd
    ) {
        value = withContext(Dispatchers.Default) {
            val summary = PortfolioCalculator.computeSummary(
                filteredTxs,
                assetsById,
                prefs.costBasisMethod,
                health.fxRatesFromUsd
            )
            PortfolioCalculator.computeAnalytics(summary, filteredTxs, assetsById, health.fxRatesFromUsd)
        }
    }

    val slices = when (mode) {
        BreakdownMode.ASSET -> analytics.byAsset
        BreakdownMode.CLASS -> analytics.byAssetClass
        BreakdownMode.SOURCE -> analytics.bySource
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding(),
        contentPadding = PaddingValues(
            start = 16.dp,
            end = 16.dp,
            top = 10.dp,
            bottom = bottomPadding.calculateBottomPadding() + 92.dp
        ),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item(key = "header") {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Analytics", style = MaterialTheme.typography.headlineMedium)
                TagPill(prefs.costBasisMethod.name)
            }
        }

        if (analytics.summary.holdings.isEmpty()) {
            item(key = "empty") {
                EmptyStateCard(
                    icon = Icons.Rounded.PieChart,
                    title = "Add holdings to unlock analytics",
                    description = "Allocation donut charts, realized vs unrealized P/L, diversification score, stablecoin ratio, and total fee audits appear automatically once you record transactions or sync a wallet."
                )
            }
        } else {
            // Allocation Donut Card
            item(key = "donut") {
                StaterisCard(cornerRadius = 8.dp) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        BreakdownMode.entries.forEach { m ->
                            FilterChip(
                                selected = mode == m,
                                onClick = { mode = m },
                                label = { Text(m.label, style = MaterialTheme.typography.labelSmall) },
                                colors = staterisChipColors(),
                                border = staterisChipBorder(mode == m)
                            )
                        }
                    }
                    Spacer(Modifier.height(14.dp))
                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                        DonutAllocationChart(
                            slices = slices,
                            selectedId = selectedSlice?.id,
                            onSelect = { selectedSlice = it },
                            modifier = Modifier.size(204.dp),
                            strokeWidth = 28.dp
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(
                                    text = selectedSlice?.label ?: "Net Worth",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = ext.textMuted,
                                    maxLines = 1
                                )
                                Text(
                                    text = NumberFormatter.formatMoney(
                                        selectedSlice?.valueUsd ?: analytics.summary.totalValueUsd.toDouble(),
                                        currency, rate, discreet, compact = true
                                    ),
                                    style = MaterialTheme.typography.titleLarge.tnum(),
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = selectedSlice?.let { "%.1f%%".format(java.util.Locale.US, it.percentage) }
                                        ?: "${analytics.summary.holdings.size} assets",
                                    style = MaterialTheme.typography.labelSmall.tnum(),
                                    color = selectedSlice?.let { Color(it.colorHex) } ?: ext.textMuted
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(14.dp))
                    slices.forEachIndexed { idx, s ->
                        val highlighted = selectedSlice?.id == s.id
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (highlighted) Color(s.colorHex).copy(alpha = 0.12f) else Color.Transparent)
                                .clickable { selectedSlice = if (highlighted) null else s }
                                .padding(horizontal = 8.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(Modifier.size(10.dp).clip(CircleShape).background(Color(s.colorHex)))
                            Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1f)) {
                                Text(s.label, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(s.sublabel, style = MaterialTheme.typography.labelSmall, color = ext.textMuted, maxLines = 1)
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    NumberFormatter.formatMoney(s.valueUsd, currency, rate, discreet),
                                    style = MaterialTheme.typography.labelLarge.tnum()
                                )
                                Text(
                                    "%.1f%%".format(java.util.Locale.US, s.percentage),
                                    style = MaterialTheme.typography.labelSmall.tnum(),
                                    color = ext.textMuted
                                )
                            }
                        }
                        if (idx < slices.lastIndex) HorizontalDivider(color = ext.cardBorder.copy(alpha = 0.45f))
                    }
                }
            }

            // P/L & Health Grid
            item(key = "pnl_grid") {
                val s = analytics.summary
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    SectionHeader("Profit & Loss Breakdown", "Computed using ${prefs.costBasisMethod.title}")
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        MetricTile(
                            label = "Unrealized P/L",
                            value = NumberFormatter.formatMoney(s.unrealizedPnlUsd, currency, rate, discreet, showPlus = true),
                            sublabel = if (discreet) "•••" else NumberFormatter.formatPercent(s.unrealizedPnlPct),
                            valueColor = if (s.unrealizedPnlUsd.signum() >= 0) ext.gain else ext.loss,
                            modifier = Modifier.weight(1f)
                        )
                        MetricTile(
                            label = "Realized P/L",
                            value = NumberFormatter.formatMoney(s.realizedPnlUsd, currency, rate, discreet, showPlus = true),
                            sublabel = "From closed sells",
                            valueColor = if (s.realizedPnlUsd.signum() >= 0) ext.gain else ext.loss,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        MetricTile(
                            label = "Yield & Dividends",
                            value = NumberFormatter.formatMoney(s.totalIncomeUsd, currency, rate, discreet, showPlus = true),
                            sublabel = "Staking, airdrops, divs",
                            valueColor = if (s.totalIncomeUsd.signum() > 0) Color(0xFF8B5CF6) else MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f)
                        )
                        MetricTile(
                            label = "Total Fees Paid",
                            value = NumberFormatter.formatMoney(s.totalFeesUsd, currency, rate, discreet),
                            sublabel = "${s.transactionCount} transactions",
                            valueColor = if (s.totalFeesUsd.signum() > 0) ext.warning else MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            // Risk & Diversification Goodies
            item(key = "health_insights") {
                StaterisCard {
                    Text("Portfolio Goodies", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(12.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Diversification Score", style = MaterialTheme.typography.bodyMedium, color = ext.textMuted)
                        Text(
                            "${analytics.diversificationScore} / 100",
                            style = MaterialTheme.typography.titleSmall.tnum(),
                            color = when {
                                analytics.diversificationScore >= 65 -> ext.gain
                                analytics.diversificationScore >= 35 -> ext.warning
                                else -> ext.loss
                            },
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    LinearProgressIndicator(
                        progress = { analytics.diversificationScore / 100f },
                        modifier = Modifier.fillMaxWidth().height(7.dp).clip(RoundedCornerShape(4.dp)),
                        color = when {
                            analytics.diversificationScore >= 65 -> ext.gain
                            analytics.diversificationScore >= 35 -> ext.warning
                            else -> ext.loss
                        },
                        trackColor = MaterialTheme.colorScheme.surfaceVariant
                    )
                    Spacer(Modifier.height(12.dp))
                    InsightRow("Crypto Exposure", "%.1f%%".format(java.util.Locale.US, analytics.cryptoRatioPct))
                    InsightRow("Stablecoins & Cash", "%.1f%%".format(java.util.Locale.US, analytics.stablecoinRatioPct))
                    InsightRow(
                        "Largest Position",
                        "${analytics.largestPositionLabel} (%.1f%%)".format(java.util.Locale.US, analytics.largestPositionPct),
                        isLast = true
                    )
                }
            }

            // Top Winners All-Time
            if (analytics.topWinnersAllTime.isNotEmpty()) {
                item(key = "winners_hdr") { SectionHeader("Top Performers (Unrealized)") }
                items(analytics.topWinnersAllTime, key = { "win:${it.assetId}" }) { h ->
                    StaterisCard(cornerRadius = 8.dp, contentPadding = PaddingValues(12.dp), onClick = { onOpenAsset(h.assetId) }) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            AssetBadge(h.symbol, h.imageUrl, h.accentColor, size = 34.dp)
                            Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1f)) {
                                Text(h.symbol, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                Text(h.name, style = MaterialTheme.typography.labelSmall, color = ext.textMuted, maxLines = 1)
                            }
                            ChangePill(
                                percent = h.unrealizedPnlPct,
                                amountText = NumberFormatter.formatMoney(h.unrealizedPnlUsd, currency, rate, discreet, showPlus = true, compact = true),
                                compact = true
                            )
                        }
                    }
                }
            }

            // Top 24h Losers / Drawdowns
            if (analytics.topLosersAllTime.isNotEmpty()) {
                item(key = "losers_hdr") { SectionHeader("Underperformers (Unrealized)") }
                items(analytics.topLosersAllTime, key = { "lose:${it.assetId}" }) { h ->
                    StaterisCard(cornerRadius = 8.dp, contentPadding = PaddingValues(12.dp), onClick = { onOpenAsset(h.assetId) }) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            AssetBadge(h.symbol, h.imageUrl, h.accentColor, size = 34.dp)
                            Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1f)) {
                                Text(h.symbol, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                Text(h.name, style = MaterialTheme.typography.labelSmall, color = ext.textMuted, maxLines = 1)
                            }
                            ChangePill(
                                percent = h.unrealizedPnlPct,
                                amountText = NumberFormatter.formatMoney(h.unrealizedPnlUsd, currency, rate, discreet, showPlus = true, compact = true),
                                compact = true
                            )
                        }
                    }
                }
            }

            // Fee Breakdown
            if (analytics.feeBreakdown.isNotEmpty()) {
                item(key = "fees") {
                    StaterisCard {
                        Text("Fees Paid by Currency", style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.height(8.dp))
                        analytics.feeBreakdown.forEachIndexed { idx, f ->
                            InsightRow(
                                label = NumberFormatter.formatQuantity(f.amount, f.currency, discreet),
                                value = NumberFormatter.formatMoney(f.valueUsd, currency, rate, discreet),
                                isLast = idx == analytics.feeBreakdown.lastIndex
                            )
                        }
                    }
                }
            }
        }

        // Active Price Alerts Manager
        if (alerts.isNotEmpty()) {
            item(key = "alerts_hdr") { SectionHeader("Price Alerts (${alerts.size})", "Checked locally in background") }
            items(alerts, key = { "al:${it.id}" }) { al ->
                val asset = assetsById[al.assetId]
                StaterisCard(cornerRadius = 8.dp, contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp), onClick = { onOpenAsset(al.assetId) }) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("${asset?.symbol ?: al.assetId} · ${al.condition.label}", style = MaterialTheme.typography.titleSmall)
                            val targetStr = if (al.condition in setOf(AlertCondition.ABOVE, AlertCondition.BELOW)) {
                                NumberFormatter.formatPrice(al.targetValue, currency, rate)
                            } else "${al.targetValue}%"
                            Text("Target: $targetStr", style = MaterialTheme.typography.labelSmall.tnum(), color = ext.textMuted)
                        }
                        StaterisSwitch(checked = al.enabled, onCheckedChange = { scope.launch { repo.toggleAlert(al) } })
                        IconButton(onClick = { scope.launch { repo.deleteAlert(al.id) } }) {
                            Icon(Icons.Rounded.Delete, contentDescription = "Delete", tint = ext.textMuted, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun InsightRow(label: String, value: String, isLast: Boolean = false) {
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = StaterisThemeTokens.ext.textMuted)
        Text(value, style = MaterialTheme.typography.bodyMedium.tnum(), fontWeight = FontWeight.SemiBold)
    }
    if (!isLast) HorizontalDivider(color = StaterisThemeTokens.ext.cardBorder.copy(alpha = 0.5f))
}
