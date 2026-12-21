package io.github.tehcmanmax.stateris.ui.asset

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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoMode
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import io.github.tehcmanmax.stateris.data.local.AssetEntity
import io.github.tehcmanmax.stateris.data.local.PriceAlertEntity
import io.github.tehcmanmax.stateris.data.local.TransactionEntity
import io.github.tehcmanmax.stateris.data.preferences.UserPreferences
import io.github.tehcmanmax.stateris.data.repository.StaterisRepository
import io.github.tehcmanmax.stateris.domain.engine.NumberFormatter
import io.github.tehcmanmax.stateris.domain.engine.PortfolioCalculator
import io.github.tehcmanmax.stateris.domain.model.AlertCondition
import io.github.tehcmanmax.stateris.domain.model.ChartPoint
import io.github.tehcmanmax.stateris.domain.model.HoldingSummary
import io.github.tehcmanmax.stateris.domain.model.MarketDataHealth
import io.github.tehcmanmax.stateris.domain.model.TimeRange
import io.github.tehcmanmax.stateris.domain.model.TransactionWay
import io.github.tehcmanmax.stateris.ui.components.AssetBadge
import io.github.tehcmanmax.stateris.ui.components.ChangePill
import io.github.tehcmanmax.stateris.ui.components.InteractiveLineChart
import io.github.tehcmanmax.stateris.ui.components.MetricTile
import io.github.tehcmanmax.stateris.ui.components.SectionHeader
import io.github.tehcmanmax.stateris.ui.components.StaterisCard
import io.github.tehcmanmax.stateris.ui.components.TagPill
import io.github.tehcmanmax.stateris.ui.theme.StaterisThemeTokens
import io.github.tehcmanmax.stateris.ui.theme.tnum
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import io.github.tehcmanmax.stateris.ui.components.StaterisSwitch
import io.github.tehcmanmax.stateris.ui.components.staterisChipBorder
import io.github.tehcmanmax.stateris.ui.components.staterisChipColors
import io.github.tehcmanmax.stateris.ui.components.SegmentedSelector

data class AssetDetailUiState(
    val asset: AssetEntity? = null,
    val holding: HoldingSummary? = null,
    val transactions: List<TransactionEntity> = emptyList(),
    val alerts: List<PriceAlertEntity> = emptyList(),
    val chartPoints: List<ChartPoint> = emptyList(),
    val selectedRange: TimeRange = TimeRange.W1,
    val isLoadingChart: Boolean = false,
    val prefs: UserPreferences = UserPreferences(),
    val health: MarketDataHealth = MarketDataHealth()
)

class AssetDetailViewModel(
    private val assetId: String,
    private val repo: StaterisRepository
) : ViewModel() {

    private val rangeFlow = MutableStateFlow(TimeRange.W1)
    private val chartFlow = MutableStateFlow<List<ChartPoint>>(emptyList())
    private val loadingChart = MutableStateFlow(false)

    val uiState: StateFlow<AssetDetailUiState> = combine(
        combine(repo.observeAsset(assetId), repo.observeTransactionsByAsset(assetId), repo.observeAlertsByAsset(assetId)) { a, t, al ->
            Triple(a, t, al)
        },
        combine(repo.prefs.preferences, repo.marketHealth, rangeFlow) { p, h, r -> Triple(p, h, r) },
        combine(chartFlow, loadingChart) { c, l -> c to l },
        repo.assets
    ) { (asset, txs, alerts), (prefs, health, range), (chart, loading), allAssets ->
        val filteredTxs = if (prefs.selectedPortfolioId == 0L) txs else txs.filter { it.portfolioId == prefs.selectedPortfolioId }
        val summary = if (asset != null && filteredTxs.isNotEmpty()) {
            PortfolioCalculator.computeSummary(
                filteredTxs,
                allAssets.associateBy { it.id },
                prefs.costBasisMethod,
                health.fxRatesFromUsd
            )
        } else null
        val holding = summary?.holdings?.firstOrNull { it.assetId == assetId }
            ?: summary?.closedHoldings?.firstOrNull { it.assetId == assetId }
        AssetDetailUiState(
            asset = asset,
            holding = holding,
            transactions = filteredTxs,
            alerts = alerts,
            chartPoints = chart,
            selectedRange = range,
            isLoadingChart = loading,
            prefs = prefs,
            health = health
        )
    }.flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), AssetDetailUiState())

    fun selectRange(range: TimeRange) {
        rangeFlow.value = range
        loadChart(range)
    }

    fun loadChart(range: TimeRange = rangeFlow.value, force: Boolean = false) {
        viewModelScope.launch {
            val asset = uiState.value.asset ?: return@launch
            loadingChart.value = true
            try {
                val pts = repo.getAssetPriceHistory(asset, range, force)
                if (rangeFlow.value == range) chartFlow.value = pts
            } finally {
                loadingChart.value = false
            }
        }
    }

    fun toggleWatchlist() {
        viewModelScope.launch { repo.toggleWatchlist(assetId) }
    }

    fun addAlert(condition: AlertCondition, target: Double, repeating: Boolean) {
        viewModelScope.launch { repo.addPriceAlert(assetId, condition, target, repeating) }
    }

    fun toggleAlert(alert: PriceAlertEntity) {
        viewModelScope.launch { repo.toggleAlert(alert) }
    }

    fun deleteAlert(id: Long) {
        viewModelScope.launch { repo.deleteAlert(id) }
    }

    fun deleteTransaction(id: Long) {
        viewModelScope.launch { repo.deleteTransaction(id) }
    }

    fun restoreTransaction(tx: TransactionEntity) {
        viewModelScope.launch { repo.saveTransaction(tx.copy(id = 0L), isEdit = false) }
    }

    fun updateCustomPrice(newPriceUsd: Double) {
        viewModelScope.launch { repo.updateCustomAssetPrice(assetId, newPriceUsd) }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AssetDetailScreen(
    viewModel: AssetDetailViewModel,
    onBack: () -> Unit,
    onAddTransactionForAsset: (String, TransactionWay) -> Unit,
    onEditTransaction: (Long) -> Unit
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val ext = StaterisThemeTokens.ext
    val asset = state.asset
    val currency = state.prefs.displayCurrency
    val rate = state.health.rateFor(currency)
    val discreet = state.prefs.discreetMode

    var scrubbed by remember(state.selectedRange) { mutableStateOf<ChartPoint?>(null) }
    var showAlertDialog by remember { mutableStateOf(false) }
    var showPriceDialog by remember { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    LaunchedEffect(asset?.id) {
        if (asset != null) viewModel.loadChart()
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                },
                title = {
                    if (asset != null) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            AssetBadge(asset.symbol, asset.imageUrl, asset.accentColor, size = 30.dp)
                            Spacer(Modifier.width(10.dp))
                            Column {
                                Text(asset.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(asset.symbol, style = MaterialTheme.typography.labelSmall, color = ext.textMuted)
                                    asset.marketCapRank?.let { r ->
                                        Text(" · #$r", style = MaterialTheme.typography.labelSmall, color = ext.textMuted)
                                    }
                                    Text(" · ${asset.type.shortLabel}", style = MaterialTheme.typography.labelSmall, color = ext.textMuted)
                                }
                            }
                        }
                    }
                },
                actions = {
                    if (asset != null) {
                        if (asset.isCustom) {
                            IconButton(onClick = { showPriceDialog = true }) {
                                Icon(Icons.Rounded.Edit, contentDescription = "Update manual price")
                            }
                        }
                        IconButton(onClick = { showAlertDialog = true }) {
                            Icon(Icons.Rounded.NotificationsActive, contentDescription = "Price alert")
                        }
                        IconButton(onClick = { viewModel.toggleWatchlist() }) {
                            Icon(
                                imageVector = if (asset.isWatchlisted) Icons.Rounded.Star else Icons.Rounded.StarOutline,
                                contentDescription = "Toggle watchlist",
                                tint = if (asset.isWatchlisted) ext.warning else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            )
        }
    ) { innerPadding ->
        if (asset == null) {
            Box(Modifier.fillMaxSize().padding(innerPadding), contentAlignment = Alignment.Center) {
                Text("Loading asset…", color = ext.textMuted)
            }
            return@Scaffold
        }

        val pts = state.chartPoints
        val estimatedPrice = state.holding?.takeIf { it.isPriceEstimated }?.currentPriceUsd?.toDouble()
        val spotPrice = asset.currentPriceUsd.takeIf { it > 0.0 } ?: estimatedPrice ?: asset.currentPriceUsd
        val shownPrice = scrubbed?.value ?: spotPrice
        val firstPrice = pts.firstOrNull()?.value ?: spotPrice
        val periodPct = if (scrubbed != null && firstPrice > 0.0) {
            ((scrubbed!!.value - firstPrice) / firstPrice) * 100.0
        } else if (state.selectedRange == TimeRange.D1 || pts.size < 2 || firstPrice <= 0.0) {
            asset.change24hPct
        } else {
            ((pts.last().value - firstPrice) / firstPrice) * 100.0
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(innerPadding),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Price & Chart
            item(key = "price_chart") {
                StaterisCard(cornerRadius = 8.dp) {
                    Text(
                        text = when {
                            scrubbed != null -> NumberFormatter.formatChartTimestamp(scrubbed!!.timestampMillis, state.selectedRange.durationMillis)
                            asset.currentPriceUsd <= 0.0 && estimatedPrice != null -> "Last trade price · no live quote"
                            else -> "Spot Price"
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = ext.textMuted
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = NumberFormatter.formatPrice(shownPrice, currency, rate),
                        style = MaterialTheme.typography.displaySmall.tnum()
                    )
                    Spacer(Modifier.height(6.dp))
                    val direction = if (periodPct >= 0.0) "Up" else "Down"
                    val periodChangeDesc = "$direction %.2f percent past ${state.selectedRange.label}".format(
                        java.util.Locale.US,
                        kotlin.math.abs(periodPct)
                    )
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ChangePill(
                            percent = periodPct,
                            modifier = Modifier.semantics(mergeDescendants = true) {
                                contentDescription = periodChangeDesc
                            }
                        )
                        Text(
                            text = if (scrubbed != null) "vs start of ${state.selectedRange.label}" else "past ${state.selectedRange.label}",
                            style = MaterialTheme.typography.labelSmall,
                            color = ext.textMuted
                        )
                    }
                    Spacer(Modifier.height(14.dp))
                    InteractiveLineChart(
                        points = pts,
                        height = 190.dp,
                        lineColor = if (periodPct >= 0.0) ext.gain else ext.loss,
                        onPointSelected = { scrubbed = it }
                    )
                    Spacer(Modifier.height(10.dp))
                    SegmentedSelector(
                        options = TimeRange.entries,
                        selected = state.selectedRange,
                        label = { it.label },
                        onSelect = { viewModel.selectRange(it) },
                        compact = true
                    )
                }
            }

            // Quick Buy / Sell / Transfer buttons
            item(key = "actions") {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(
                        onClick = { onAddTransactionForAsset(asset.id, TransactionWay.BUY) },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Buy")
                    }
                    OutlinedButton(
                        onClick = { onAddTransactionForAsset(asset.id, TransactionWay.SELL) },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text("Sell")
                    }
                    OutlinedButton(
                        onClick = { onAddTransactionForAsset(asset.id, TransactionWay.TRANSFER) },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text("Transfer")
                    }
                }
            }

            // Holding position breakdown
            state.holding?.let { h ->
                item(key = "holding_metrics") {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        SectionHeader(title = "Your Position", subtitle = "${state.prefs.costBasisMethod.title}")
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            MetricTile(
                                label = "Holdings Value",
                                value = NumberFormatter.formatMoney(h.marketValueUsd, currency, rate, discreet),
                                sublabel = NumberFormatter.formatQuantity(h.quantity, h.symbol, discreet),
                                modifier = Modifier
                                    .weight(1f)
                                    .then(
                                        if (discreet) {
                                            Modifier.semantics(mergeDescendants = true) {
                                                contentDescription = "Balance hidden, discreet mode active"
                                            }
                                        } else Modifier
                                    )
                            )
                            val pnlDir = if (h.unrealizedPnlUsd.signum() >= 0) "Up" else "Down"
                            val pnlDesc = if (discreet) {
                                "Unrealized profit and loss hidden, discreet mode active"
                            } else {
                                val absPnl = NumberFormatter.formatMoney(h.unrealizedPnlUsd.abs(), currency, rate, discreet = false)
                                "Unrealized profit and loss $pnlDir $absPnl, %.2f percent".format(
                                    java.util.Locale.US,
                                    kotlin.math.abs(h.unrealizedPnlPct)
                                )
                            }
                            MetricTile(
                                label = "Unrealized P/L",
                                value = NumberFormatter.formatMoney(h.unrealizedPnlUsd, currency, rate, discreet, showPlus = true),
                                sublabel = if (discreet) "•••" else NumberFormatter.formatPercent(h.unrealizedPnlPct),
                                valueColor = if (h.unrealizedPnlUsd.signum() >= 0) ext.gain else ext.loss,
                                modifier = Modifier
                                    .weight(1f)
                                    .semantics(mergeDescendants = true) {
                                        contentDescription = pnlDesc
                                    }
                            )
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            MetricTile(
                                label = "Avg Buy Price",
                                value = if (h.averageBuyPriceUsd.signum() > 0) NumberFormatter.formatPrice(h.averageBuyPriceUsd.toDouble(), currency, rate) else "—",
                                sublabel = "Break-even: ${if (h.breakEvenPriceUsd.signum() > 0) NumberFormatter.formatPrice(h.breakEvenPriceUsd.toDouble(), currency, rate) else "—"}",
                                modifier = Modifier.weight(1f)
                            )
                            MetricTile(
                                label = "Realized + Yield",
                                value = NumberFormatter.formatMoney(h.realizedPnlUsd + h.totalIncomeUsd, currency, rate, discreet, showPlus = true),
                                sublabel = "Fees: ${NumberFormatter.formatMoney(h.totalFeesUsd, currency, rate, discreet)}",
                                valueColor = if ((h.realizedPnlUsd + h.totalIncomeUsd).signum() >= 0) ext.gain else ext.loss,
                                modifier = Modifier
                                    .weight(1f)
                                    .then(
                                        if (discreet) {
                                            Modifier.semantics(mergeDescendants = true) {
                                                contentDescription = "Realized profit and yield hidden, discreet mode active"
                                            }
                                        } else Modifier
                                    )
                            )
                        }
                    }
                }
            }

            // Market Statistics
            item(key = "market_stats") {
                StaterisCard {
                    Text("Market Stats", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(10.dp))
                    StatRow("Market Cap", if (asset.marketCapUsd > 0) NumberFormatter.formatMoney(asset.marketCapUsd, currency, rate, compact = true) else "—")
                    StatRow("24h Volume", if (asset.volume24hUsd > 0) NumberFormatter.formatMoney(asset.volume24hUsd, currency, rate, compact = true) else "—")
                    StatRow("24h High / Low", if (asset.high24hUsd > 0 && asset.low24hUsd > 0) "${NumberFormatter.formatPrice(asset.high24hUsd, currency, rate)} / ${NumberFormatter.formatPrice(asset.low24hUsd, currency, rate)}" else "—")
                    StatRow("Circulating Supply", if (asset.circulatingSupply > 0) "${NumberFormatter.formatCompactNumber(asset.circulatingSupply)} ${asset.symbol}" else "—")
                    asset.contractAddress?.let { contract ->
                        StatRow("Contract (${asset.blockchain?.badge ?: "Token"})", "${contract.take(8)}…${contract.takeLast(6)}", isLast = true)
                    }
                }
            }

            // Price Alerts for this asset
            if (state.alerts.isNotEmpty()) {
                item(key = "alerts_header") {
                    SectionHeader(
                        title = "Price Alerts (${state.alerts.size})",
                        trailing = {
                            TextButton(onClick = { showAlertDialog = true }) { Text("+ New") }
                        }
                    )
                }
                items(state.alerts, key = { "alert:${it.id}" }) { alert ->
                    StaterisCard(cornerRadius = 8.dp, contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp)) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(alert.condition.label, style = MaterialTheme.typography.titleSmall)
                                val targetStr = if (alert.condition in setOf(AlertCondition.ABOVE, AlertCondition.BELOW)) {
                                    NumberFormatter.formatPrice(alert.targetValue, currency, rate)
                                } else "${alert.targetValue}%"
                                Text(
                                    text = "Target: $targetStr" + if (alert.repeating) " · Repeating" else " · One-time",
                                    style = MaterialTheme.typography.bodySmall.tnum(),
                                    color = ext.textMuted
                                )
                            }
                            StaterisSwitch(checked = alert.enabled, onCheckedChange = { viewModel.toggleAlert(alert) })
                            IconButton(onClick = { viewModel.deleteAlert(alert.id) }) {
                                Icon(Icons.Rounded.Delete, contentDescription = "Delete alert", tint = ext.textMuted, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }

            // Transactions Ledger for this asset
            item(key = "tx_header") {
                SectionHeader(
                    title = "Transactions (${state.transactions.size})",
                    subtitle = if (state.transactions.isEmpty()) "No recorded transactions yet" else "Tap any entry to edit"
                )
            }
            items(state.transactions, key = { "tx:${it.id}" }) { tx ->
                TransactionRowItem(
                    tx = tx,
                    symbol = asset.symbol,
                    discreet = discreet,
                    onClick = { onEditTransaction(tx.id) },
                    onDelete = {
                        viewModel.deleteTransaction(tx.id)
                        scope.launch {
                            snackbarHostState.currentSnackbarData?.dismiss()
                            val result = snackbarHostState.showSnackbar(
                                message = "Transaction deleted",
                                actionLabel = "Undo",
                                duration = SnackbarDuration.Short
                            )
                            if (result == SnackbarResult.ActionPerformed) {
                                viewModel.restoreTransaction(tx)
                            }
                        }
                    }
                )
            }
            item { Spacer(Modifier.height(24.dp)) }
        }
    }

    // Add Price Alert Dialog
    if (showAlertDialog && asset != null) {
        var condition by remember { mutableStateOf(AlertCondition.ABOVE) }
        var targetInput by remember { mutableStateOf(if (asset.currentPriceUsd > 0) "%.2f".format(java.util.Locale.US, asset.currentPriceUsd * 1.1) else "") }
        var repeating by remember { mutableStateOf(false) }

        AlertDialog(
            onDismissRequest = { showAlertDialog = false },
            title = { Text("New ${asset.symbol} Alert") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(AlertCondition.ABOVE to "Above", AlertCondition.BELOW to "Below").forEach { (c, lbl) ->
                            FilterChip(
                                selected = condition == c,
                                onClick = { condition = c },
                                label = { Text(lbl) },
                                modifier = Modifier.weight(1f),
                                colors = staterisChipColors(),
                                border = staterisChipBorder(condition == c)
                            )
                        }
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(AlertCondition.CHANGE_24H_UP to "+% 24h", AlertCondition.CHANGE_24H_DOWN to "-% 24h").forEach { (c, lbl) ->
                            FilterChip(
                                selected = condition == c,
                                onClick = {
                                    condition = c
                                    targetInput = "10"
                                },
                                label = { Text(lbl) },
                                modifier = Modifier.weight(1f),
                                colors = staterisChipColors(),
                                border = staterisChipBorder(condition == c)
                            )
                        }
                    }
                    OutlinedTextField(
                        value = targetInput,
                        onValueChange = { targetInput = it },
                        label = {
                            Text(if (condition in setOf(AlertCondition.ABOVE, AlertCondition.BELOW)) "Target price (USD)" else "24h move (%)")
                        },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Repeat alert (4h cooldown)", style = MaterialTheme.typography.bodyMedium)
                        StaterisSwitch(checked = repeating, onCheckedChange = { repeating = it })
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val v = targetInput.trim().replace(",", ".").toDoubleOrNull()?.takeIf { it.isFinite() && it > 0.0 }
                        if (v != null) {
                            viewModel.addAlert(condition, v, repeating)
                            showAlertDialog = false
                        }
                    }
                ) { Text("Save Alert") }
            },
            dismissButton = {
                TextButton(onClick = { showAlertDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showPriceDialog && asset != null) {
        var priceText by remember { mutableStateOf(asset.currentPriceUsd.toString()) }
        AlertDialog(
            onDismissRequest = { showPriceDialog = false },
            title = { Text("Update ${asset.symbol} Price (USD)") },
            text = {
                OutlinedTextField(
                    value = priceText,
                    onValueChange = { priceText = it },
                    label = { Text("Manual price in USD") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true
                )
            },
            confirmButton = {
                Button(onClick = {
                    priceText.trim().replace(",", ".").toDoubleOrNull()?.takeIf { it.isFinite() && it >= 0.0 }?.let { viewModel.updateCustomPrice(it) }
                    showPriceDialog = false
                }) { Text("Update") }
            },
            dismissButton = {
                TextButton(onClick = { showPriceDialog = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun StatRow(label: String, value: String, isLast: Boolean = false) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 7.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = StaterisThemeTokens.ext.textMuted)
        Text(value, style = MaterialTheme.typography.bodyMedium.tnum(), fontWeight = FontWeight.Medium)
    }
    if (!isLast) HorizontalDivider(color = StaterisThemeTokens.ext.cardBorder.copy(alpha = 0.6f))
}

@Composable
fun TransactionRowItem(
    tx: TransactionEntity,
    symbol: String,
    discreet: Boolean,
    onClick: () -> Unit,
    onDelete: () -> Unit
) {
    val ext = StaterisThemeTokens.ext
    val wayColor = when {
        tx.way == TransactionWay.TRANSFER -> MaterialTheme.colorScheme.secondary
        tx.way.isIncome -> StaterisThemeTokens.ext.income
        tx.way.addsQuantity -> ext.gain
        tx.way.removesQuantity -> ext.loss
        else -> MaterialTheme.colorScheme.primary
    }
    val prefix = when {
        tx.way.addsQuantity -> "+"
        tx.way.removesQuantity -> "-"
        else -> ""
    }
    StaterisCard(
        cornerRadius = 8.dp,
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 11.dp),
        onClick = onClick
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    TagPill(text = tx.way.label.uppercase(), color = wayColor)
                    if (tx.isAutoDetected) {
                        Icon(
                            imageVector = Icons.Rounded.AutoMode,
                            contentDescription = "Auto-detected from wallet",
                            tint = ext.cyan,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                    if (tx.isPending) {
                        TagPill(text = "PENDING", color = ext.warning)
                    }
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    text = NumberFormatter.formatDateTime(tx.timestampMillis),
                    style = MaterialTheme.typography.bodySmall,
                    color = ext.textMuted
                )
                val meta = listOfNotNull(
                    tx.exchange?.takeIf { it.isNotBlank() },
                    tx.broker?.takeIf { it.isNotBlank() },
                    tx.notes?.takeIf { it.isNotBlank() }
                ).joinToString(" · ")
                if (meta.isNotEmpty()) {
                    Text(
                        text = meta,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = if (discreet) "•••" else "$prefix${NumberFormatter.formatQuantity(NumberFormatter.safeBigDecimal(tx.baseAmount), symbol)}",
                    style = MaterialTheme.typography.titleSmall.tnum(),
                    fontWeight = FontWeight.Bold,
                    color = wayColor,
                    modifier = if (discreet) {
                        Modifier.semantics { contentDescription = "Amount hidden, discreet mode active" }
                    } else Modifier
                )
                if (!tx.quoteAmount.isNullOrBlank()) {
                    Text(
                        text = if (discreet) "•••" else "${tx.quoteAmount} ${tx.quoteCurrency ?: "USD"}",
                        style = MaterialTheme.typography.labelSmall.tnum(),
                        color = ext.textMuted,
                        modifier = if (discreet) {
                            Modifier.semantics { contentDescription = "Value hidden, discreet mode active" }
                        } else Modifier
                    )
                }
            }
            IconButton(onClick = onDelete, modifier = Modifier.size(32.dp)) {
                Icon(Icons.Rounded.Delete, contentDescription = "Delete", tint = ext.textMuted.copy(alpha = 0.7f), modifier = Modifier.size(16.dp))
            }
        }
    }
}
