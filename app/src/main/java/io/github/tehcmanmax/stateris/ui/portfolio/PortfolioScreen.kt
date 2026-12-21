package io.github.tehcmanmax.stateris.ui.portfolio

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.tehcmanmax.stateris.domain.engine.NumberFormatter
import io.github.tehcmanmax.stateris.domain.model.ChartPoint
import io.github.tehcmanmax.stateris.domain.model.DisplayCurrency
import io.github.tehcmanmax.stateris.domain.model.HoldingSort
import io.github.tehcmanmax.stateris.domain.model.HoldingSummary
import io.github.tehcmanmax.stateris.domain.model.TimeRange
import io.github.tehcmanmax.stateris.ui.components.AssetBadge
import io.github.tehcmanmax.stateris.ui.components.ChangePill
import io.github.tehcmanmax.stateris.ui.components.InteractiveLineChart
import io.github.tehcmanmax.stateris.ui.components.MetricTile
import io.github.tehcmanmax.stateris.ui.components.SparklineChart
import io.github.tehcmanmax.stateris.ui.components.StaterisCard
import io.github.tehcmanmax.stateris.ui.components.StaterisLogo
import io.github.tehcmanmax.stateris.ui.components.StaterisSearchBar
import io.github.tehcmanmax.stateris.ui.components.TagPill
import io.github.tehcmanmax.stateris.ui.theme.StaterisThemeTokens
import io.github.tehcmanmax.stateris.ui.theme.tnum
import io.github.tehcmanmax.stateris.ui.components.staterisChipBorder
import io.github.tehcmanmax.stateris.ui.components.staterisChipColors
import io.github.tehcmanmax.stateris.ui.components.SegmentedSelector

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PortfolioScreen(
    viewModel: PortfolioViewModel,
    onOpenAsset: (String) -> Unit,
    onAddTransaction: () -> Unit,
    onOpenWallets: () -> Unit,
    onOpenCsv: () -> Unit,
    bottomPadding: PaddingValues = PaddingValues(0.dp)
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val ext = StaterisThemeTokens.ext
    val currency = state.prefs.displayCurrency
    val rate = state.health.rateFor(currency)
    val discreet = state.prefs.discreetMode

    var scrubbedPoint by remember(state.selectedRange) { mutableStateOf<ChartPoint?>(null) }
    var showPortfolioSheet by remember { mutableStateOf(false) }
    var showSortSheet by remember { mutableStateOf(false) }
    var showCreatePortfolioDialog by remember { mutableStateOf(false) }

    PullToRefreshBox(
        isRefreshing = state.isRefreshing,
        onRefresh = { viewModel.refresh() },
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = 8.dp,
                bottom = bottomPadding.calculateBottomPadding() + 92.dp
            ),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Top bar with Stateris brand mark, portfolio selector, discreet toggle & refresh
            item(key = "topbar") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { showPortfolioSheet = true }
                            .padding(vertical = 6.dp, horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        StaterisLogo(size = 28.dp)
                        Spacer(Modifier.width(10.dp))
                        Column {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = state.selectedPortfolioName,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onBackground,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Icon(
                                    imageVector = Icons.Rounded.KeyboardArrowDown,
                                    contentDescription = "Switch portfolio",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            val sourceHint = if (state.health.lastPriceRefreshMillis > 0L) {
                                "${state.health.lastPriceSource} · ${NumberFormatter.formatRelativeTime(state.health.lastPriceRefreshMillis)}"
                            } else {
                                "Prices not loaded yet"
                            }
                            Text(
                                text = sourceHint,
                                style = MaterialTheme.typography.labelSmall,
                                color = ext.textMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = { viewModel.toggleDiscreetMode() }) {
                            Icon(
                                imageVector = if (discreet) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                contentDescription = if (discreet) "Show balances" else "Hide balances",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(onClick = { viewModel.refresh() }) {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = "Refresh prices",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            state.refreshError?.let { errorMessage ->
                item(key = "refresh_error") {
                    StaterisCard(
                        cornerRadius = 8.dp,
                        containerColor = ext.lossBg,
                        borderColor = ext.loss.copy(alpha = 0.35f),
                        contentPadding = PaddingValues(start = 14.dp, top = 8.dp, bottom = 8.dp, end = 6.dp),
                        onClick = { viewModel.dismissRefreshError() }
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = errorMessage,
                                style = MaterialTheme.typography.bodySmall,
                                color = ext.loss,
                                fontWeight = FontWeight.Medium,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(
                                onClick = { viewModel.dismissRefreshError() },
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Dismiss refresh error",
                                    tint = ext.loss,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                }
            }

            // Empty / First-launch Welcome Experience
            if (state.isLoaded && state.summary.transactionCount == 0) {
                item(key = "welcome") {
                    WelcomeHeroCard(
                        onAddTransaction = onAddTransaction,
                        onOpenWallets = onOpenWallets,
                        onOpenCsv = onOpenCsv,
                        onLoadDemo = { viewModel.loadDemoPortfolio() }
                    )
                }
            } else {
                // Hero Balance & Interactive Chart Card
                item(key = "hero_chart") {
                    HeroBalanceCard(
                        state = state,
                        currency = currency,
                        rate = rate,
                        discreet = discreet,
                        scrubbed = scrubbedPoint,
                        onScrub = { scrubbedPoint = it },
                        onSelectRange = { viewModel.selectRange(it) }
                    )
                }

                // Quick KPI strip: All-Time P/L, Realized + Income, Cost Basis
                item(key = "kpi_strip") {
                    val s = state.summary
                    val allTimeColor = if (s.totalPnlUsd.signum() >= 0) ext.gain else ext.loss
                    val realizedTotal = s.realizedPnlUsd + s.totalIncomeUsd
                    val realizedColor = if (realizedTotal.signum() >= 0) ext.gain else ext.loss
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        MetricTile(
                            label = "All-Time P/L",
                            value = NumberFormatter.formatMoney(s.totalPnlUsd, currency, rate, discreet, showPlus = true, compact = true),
                            sublabel = if (discreet) "•••" else NumberFormatter.formatPercent(s.totalPnlPct),
                            valueColor = allTimeColor,
                            modifier = Modifier
                                .weight(1f)
                                .then(
                                    if (discreet) {
                                        Modifier.semantics(mergeDescendants = true) {
                                            contentDescription = "All-time profit and loss hidden, discreet mode active"
                                        }
                                    } else Modifier
                                )
                        )
                        MetricTile(
                            label = "Cost Basis",
                            value = NumberFormatter.formatMoney(s.totalCostBasisUsd, currency, rate, discreet, compact = true),
                            sublabel = state.prefs.costBasisMethod.name,
                            modifier = Modifier
                                .weight(1f)
                                .then(
                                    if (discreet) {
                                        Modifier.semantics(mergeDescendants = true) {
                                            contentDescription = "Cost basis hidden, discreet mode active"
                                        }
                                    } else Modifier
                                )
                        )
                        MetricTile(
                            label = "Realized",
                            value = NumberFormatter.formatMoney(realizedTotal, currency, rate, discreet, showPlus = true, compact = true),
                            sublabel = "${s.holdings.size} assets",
                            valueColor = if (realizedTotal.signum() == 0) MaterialTheme.colorScheme.onSurface else realizedColor,
                            modifier = Modifier
                                .weight(1f)
                                .then(
                                    if (discreet) {
                                        Modifier.semantics(mergeDescendants = true) {
                                            contentDescription = "Realized profit and loss hidden, discreet mode active"
                                        }
                                    } else Modifier
                                )
                        )
                    }
                }

                // Compact Quick Actions Row
                item(key = "quick_actions") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        QuickPillAction(
                            icon = Icons.Rounded.Add,
                            label = "Add Tx",
                            onClick = onAddTransaction,
                            modifier = Modifier.weight(1f)
                        )
                        QuickPillAction(
                            icon = Icons.Rounded.AccountBalanceWallet,
                            label = if (state.walletCount > 0) "Wallets (${state.walletCount})" else "Track Wallet",
                            onClick = onOpenWallets,
                            modifier = Modifier.weight(1f)
                        )
                        QuickPillAction(
                            icon = Icons.Rounded.FileUpload,
                            label = "CSV",
                            onClick = onOpenCsv,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                // Holdings Header + Sort + Filter Chips
                item(key = "holdings_header") {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = "Holdings",
                                    style = MaterialTheme.typography.titleLarge,
                                    color = MaterialTheme.colorScheme.onBackground
                                )
                                Spacer(Modifier.width(8.dp))
                                TagPill(text = "${state.displayedHoldings.size}")
                            }
                            TextButton(
                                onClick = { showSortSheet = true },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                            ) {
                                Icon(Icons.AutoMirrored.Rounded.Sort, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(state.selectedSort.label, style = MaterialTheme.typography.labelMedium)
                            }
                        }

                        if (state.availableTypes.size > 1) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                FilterChip(
                                    selected = state.selectedTypeFilter == null,
                                    onClick = { viewModel.selectTypeFilter(null) },
                                    label = { Text("All") },
                                    colors = staterisChipColors(),
                                    border = staterisChipBorder(state.selectedTypeFilter == null)
                                )
                                state.availableTypes.forEach { t ->
                                    FilterChip(
                                        selected = state.selectedTypeFilter == t,
                                        onClick = { viewModel.selectTypeFilter(t) },
                                        label = { Text(t.shortLabel) },
                                        colors = staterisChipColors(),
                                        border = staterisChipBorder(state.selectedTypeFilter == t)
                                    )
                                }
                            }
                        }

                        AnimatedVisibility(visible = state.summary.holdings.size >= 8 || state.searchQuery.isNotEmpty()) {
                            StaterisSearchBar(
                                query = state.searchQuery,
                                onQueryChange = { viewModel.setSearchQuery(it) },
                                placeholder = "Filter holdings by ticker or name…"
                            )
                        }
                    }
                }

                // Holdings rows
                items(
                    items = state.displayedHoldings,
                    key = { it.assetId }
                ) { holding ->
                    HoldingRowCard(
                        holding = holding,
                        currency = currency,
                        rate = rate,
                        discreet = discreet,
                        onClick = { onOpenAsset(holding.assetId) }
                    )
                }
            }
        }
    }

    // Portfolio Switcher Bottom Sheet
    if (showPortfolioSheet) {
        ModalBottomSheet(
            onDismissRequest = { showPortfolioSheet = false },
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text("Portfolios", style = MaterialTheme.typography.titleLarge)
                Spacer(Modifier.height(6.dp))
                PortfolioSheetOption(
                    name = "All Portfolios",
                    dotColor = MaterialTheme.colorScheme.secondary,
                    selected = state.selectedPortfolioId == 0L,
                    subtitle = "Combined net worth"
                ) {
                    viewModel.selectPortfolio(0L)
                    showPortfolioSheet = false
                }
                HorizontalDivider(color = ext.cardBorder)
                state.portfolios.forEach { p ->
                    PortfolioSheetOption(
                        name = p.name,
                        dotColor = Color(p.colorHex),
                        selected = state.selectedPortfolioId == p.id,
                        subtitle = if (p.isDefault) "Default portfolio" else "Custom portfolio"
                    ) {
                        viewModel.selectPortfolio(p.id)
                        showPortfolioSheet = false
                    }
                }
                Spacer(Modifier.height(8.dp))
                OutlinedButton(
                    onClick = {
                        showPortfolioSheet = false
                        showCreatePortfolioDialog = true
                    },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Create New Portfolio")
                }
            }
        }
    }

    // Sort Bottom Sheet
    if (showSortSheet) {
        ModalBottomSheet(
            onDismissRequest = { showSortSheet = false },
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp)
            ) {
                Text("Sort Holdings", style = MaterialTheme.typography.titleLarge)
                Spacer(Modifier.height(10.dp))
                HoldingSort.entries.forEach { option ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .clickable {
                                viewModel.selectSort(option)
                                showSortSheet = false
                            }
                            .padding(horizontal = 12.dp, vertical = 13.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = option.label,
                            style = MaterialTheme.typography.bodyLarge,
                            color = if (state.selectedSort == option) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                        )
                        if (state.selectedSort == option) {
                            Icon(Icons.Rounded.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
            }
        }
    }

    // Create Portfolio Dialog
    if (showCreatePortfolioDialog) {
        var name by remember { mutableStateOf("") }
        var color by remember { mutableLongStateOf(0xFF3B82F6L) }
        val swatches = listOf(0xFF3B82F6L, 0xFF22D3EEL, 0xFF10B981L, 0xFF8B5CF6L, 0xFFF59E0BL, 0xFFF43F5EL)
        AlertDialog(
            onDismissRequest = { showCreatePortfolioDialog = false },
            title = { Text("New Portfolio") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text("Portfolio name") },
                        placeholder = { Text("e.g. Cold Storage, DeFi, ETFs") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        swatches.forEach { hex ->
                            Box(
                                modifier = Modifier
                                    .size(30.dp)
                                    .clip(CircleShape)
                                    .background(Color(hex))
                                    .clickable { color = hex },
                                contentAlignment = Alignment.Center
                            ) {
                                if (color == hex) {
                                    Icon(Icons.Rounded.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.createPortfolio(name, color)
                        showCreatePortfolioDialog = false
                    },
                    enabled = name.isNotBlank()
                ) { Text("Create") }
            },
            dismissButton = {
                TextButton(onClick = { showCreatePortfolioDialog = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun HeroBalanceCard(
    state: PortfolioUiState,
    currency: DisplayCurrency,
    rate: Double,
    discreet: Boolean,
    scrubbed: ChartPoint?,
    onScrub: (ChartPoint?) -> Unit,
    onSelectRange: (TimeRange) -> Unit
) {
    val ext = StaterisThemeTokens.ext
    val pts = state.chartPoints
    val firstVal = pts.firstOrNull()?.value ?: state.summary.totalValueUsd.toDouble()
    val shownVal = scrubbed?.value ?: state.summary.totalValueUsd.toDouble()

    val (deltaUsd, deltaPct, periodLabel) = if (scrubbed != null) {
        val d = scrubbed.value - firstVal
        val p = if (firstVal > 0.0001) (d / firstVal) * 100.0 else 0.0
        Triple(d, p, NumberFormatter.formatChartTimestamp(scrubbed.timestampMillis, state.selectedRange.durationMillis))
    } else if (state.selectedRange == TimeRange.D1) {
        Triple(state.summary.change24hUsd.toDouble(), state.summary.change24hPct, "24h")
    } else if (pts.size >= 2 && firstVal > 0.0001) {
        val d = pts.last().value - firstVal
        Triple(d, (d / firstVal) * 100.0, state.selectedRange.label)
    } else {
        Triple(state.summary.change24hUsd.toDouble(), state.summary.change24hPct, state.selectedRange.label)
    }

    val isUp = deltaUsd >= 0.0

    StaterisCard(
        cornerRadius = 8.dp,
        contentPadding = PaddingValues(top = 20.dp, bottom = 14.dp, start = 18.dp, end = 18.dp)
    ) {
        Text(
            text = if (scrubbed != null) periodLabel else "Total Balance (${currency.code})",
            style = MaterialTheme.typography.labelMedium,
            color = ext.textMuted
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = NumberFormatter.formatMoney(shownVal, currency, rate, discreet),
            style = MaterialTheme.typography.displaySmall.tnum(),
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = if (discreet) {
                Modifier.semantics { contentDescription = "Balance hidden, discreet mode active" }
            } else Modifier
        )
        Spacer(Modifier.height(8.dp))
        val direction = if (deltaPct >= 0.0) "Up" else "Down"
        val pctDesc = "%.2f percent".format(java.util.Locale.US, kotlin.math.abs(deltaPct))
        val changeContentDesc = if (discreet) {
            "$direction $pctDesc, amount hidden, discreet mode active"
        } else {
            val absAmtText = NumberFormatter.formatMoney(kotlin.math.abs(deltaUsd), currency, rate, discreet = false)
            "$direction $absAmtText, $pctDesc"
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            ChangePill(
                percent = deltaPct,
                amountText = NumberFormatter.formatMoney(deltaUsd, currency, rate, discreet, showPlus = true),
                modifier = Modifier.semantics(mergeDescendants = true) {
                    contentDescription = changeContentDesc
                }
            )
            if (scrubbed == null) {
                Text(
                    text = "past $periodLabel",
                    style = MaterialTheme.typography.labelSmall,
                    color = ext.textMuted
                )
            }
        }
        Spacer(Modifier.height(14.dp))
        InteractiveLineChart(
            points = pts,
            height = 176.dp,
            lineColor = if (isUp) ext.gain else ext.loss,
            onPointSelected = onScrub
        )
        Spacer(Modifier.height(10.dp))
        SegmentedSelector(
            options = TimeRange.entries,
            selected = state.selectedRange,
            label = { it.label },
            onSelect = onSelectRange,
            compact = true
        )
    }
}

@Composable
private fun HoldingRowCard(
    holding: HoldingSummary,
    currency: DisplayCurrency,
    rate: Double,
    discreet: Boolean,
    onClick: () -> Unit
) {
    val ext = StaterisThemeTokens.ext
    val is24hPos = holding.change24hPct >= 0.0
    val isPnlPos = holding.unrealizedPnlUsd.signum() >= 0

    StaterisCard(
        cornerRadius = 8.dp,
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 13.dp),
        onClick = onClick
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AssetBadge(
                symbol = holding.symbol,
                imageUrl = holding.imageUrl,
                accentColorHex = holding.accentColor,
                size = 42.dp
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1.15f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = holding.symbol,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "%.1f%%".format(java.util.Locale.US, holding.allocationPct),
                        style = MaterialTheme.typography.labelSmall.tnum(),
                        color = ext.textMuted
                    )
                }
                Text(
                    text = NumberFormatter.formatQuantity(holding.quantity, holding.symbol, discreet),
                    style = MaterialTheme.typography.bodySmall.tnum(),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = if (holding.isPriceEstimated) {
                        "${NumberFormatter.formatPrice(holding.currentPriceUsd.toDouble(), currency, rate)} · last trade"
                    } else {
                        "${NumberFormatter.formatPrice(holding.currentPriceUsd.toDouble(), currency, rate)} · ${NumberFormatter.formatPercent(holding.change24hPct)}"
                    },
                    style = MaterialTheme.typography.labelSmall.tnum(),
                    color = if (holding.isPriceEstimated) ext.textMuted else if (is24hPos) ext.gain else ext.loss,
                    maxLines = 1
                )
            }

            SparklineChart(
                values = holding.sparkline7d,
                isPositive = is24hPos,
                modifier = Modifier
                    .width(58.dp)
                    .height(28.dp)
                    .padding(horizontal = 4.dp)
            )

            Spacer(Modifier.width(6.dp))
            Column(
                modifier = Modifier.weight(0.95f),
                horizontalAlignment = Alignment.End
            ) {
                Text(
                    text = NumberFormatter.formatMoney(holding.marketValueUsd, currency, rate, discreet),
                    style = MaterialTheme.typography.titleMedium.tnum(),
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = if (discreet) {
                        Modifier.semantics {
                            contentDescription = "${holding.symbol} balance hidden, discreet mode active"
                        }
                    } else Modifier
                )
                Spacer(Modifier.height(2.dp))
                val pnlText = NumberFormatter.formatMoney(holding.unrealizedPnlUsd, currency, rate, discreet, showPlus = true, compact = true)
                val pnlContentDesc = if (discreet) {
                    "${holding.symbol} profit and loss hidden, discreet mode active"
                } else {
                    val dir = if (isPnlPos) "Up" else "Down"
                    "$dir %.2f percent".format(java.util.Locale.US, kotlin.math.abs(holding.unrealizedPnlPct))
                }
                Text(
                    text = if (discreet) "•••" else "$pnlText (${NumberFormatter.formatPercent(holding.unrealizedPnlPct)})",
                    style = MaterialTheme.typography.labelSmall.tnum(),
                    color = if (holding.costBasisUsd.signum() == 0) ext.textMuted else if (isPnlPos) ext.gain else ext.loss,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.semantics { contentDescription = pnlContentDesc }
                )
            }
        }
    }
}

@Composable
private fun QuickPillAction(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    StaterisCard(
        modifier = modifier,
        cornerRadius = 8.dp,
        containerColor = MaterialTheme.colorScheme.surfaceVariant,
        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
        onClick = onClick
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(5.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun WelcomeHeroCard(
    onAddTransaction: () -> Unit,
    onOpenWallets: () -> Unit,
    onOpenCsv: () -> Unit,
    onLoadDemo: () -> Unit
) {
    val ext = StaterisThemeTokens.ext
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        StaterisCard {
            Text("No transactions yet", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(4.dp))
            Text(
                "Add a transaction, import a CSV file, or add a wallet address to pick up incoming coins automatically.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(14.dp))
            Button(
                onClick = onAddTransaction,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(8.dp)
            ) {
                Text("Add transaction")
            }
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = onOpenCsv,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text("Import CSV", maxLines = 1)
                }
                OutlinedButton(
                    onClick = onOpenWallets,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text("Add wallet", maxLines = 1)
                }
            }
        }

        TextButton(onClick = onLoadDemo, modifier = Modifier.fillMaxWidth()) {
            Text("Load sample data to try it out", color = ext.textMuted)
        }
    }
}

@Composable
private fun PortfolioSheetOption(
    name: String,
    dotColor: Color,
    selected: Boolean,
    subtitle: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(if (selected) StaterisThemeTokens.ext.selectedBg else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(modifier = Modifier.size(12.dp).clip(CircleShape).background(dotColor))
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(name, style = MaterialTheme.typography.titleMedium)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = StaterisThemeTokens.ext.textMuted)
        }
        if (selected) {
            Icon(Icons.Rounded.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
        }
    }
}
