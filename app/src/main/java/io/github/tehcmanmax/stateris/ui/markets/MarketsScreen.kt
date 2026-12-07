package io.github.tehcmanmax.stateris.ui.markets

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarOutline
import androidx.compose.material.icons.automirrored.rounded.TrendingUp
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.tehcmanmax.stateris.data.local.AssetEntity
import io.github.tehcmanmax.stateris.data.preferences.UserPreferences
import io.github.tehcmanmax.stateris.data.repository.StaterisRepository
import io.github.tehcmanmax.stateris.domain.engine.NumberFormatter
import io.github.tehcmanmax.stateris.domain.model.AssetType
import io.github.tehcmanmax.stateris.domain.model.DisplayCurrency
import io.github.tehcmanmax.stateris.ui.components.AssetBadge
import io.github.tehcmanmax.stateris.ui.components.DeltaPill
import io.github.tehcmanmax.stateris.ui.components.EmptyStateCard
import io.github.tehcmanmax.stateris.ui.components.SparklineChart
import io.github.tehcmanmax.stateris.ui.components.StaterisCard
import io.github.tehcmanmax.stateris.ui.components.StaterisSearchBar
import io.github.tehcmanmax.stateris.ui.theme.StaterisThemeTokens
import io.github.tehcmanmax.stateris.ui.theme.tnum
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private enum class MarketTab(val label: String) {
    CRYPTO("Crypto"),
    WATCHLIST("Watchlist"),
    GAINERS("Gainers"),
    LOSERS("Losers"),
    TRADFI("Stocks & ETFs")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MarketsScreen(
    repo: StaterisRepository,
    onOpenAsset: (String) -> Unit,
    bottomPadding: PaddingValues = PaddingValues(0.dp)
) {
    val scope = rememberCoroutineScope()
    val ext = StaterisThemeTokens.ext
    val allAssets by repo.assets.collectAsStateWithLifecycle(initialValue = emptyList())
    val prefs by repo.prefs.preferences.collectAsStateWithLifecycle(initialValue = UserPreferences())
    val health by repo.marketHealth.collectAsStateWithLifecycle()
    val isRefreshing by repo.isRefreshingPrices.collectAsStateWithLifecycle()

    var selectedTab by remember { mutableStateOf(MarketTab.CRYPTO) }
    var searchQuery by remember { mutableStateOf("") }
    var remoteResults by remember { mutableStateOf<List<AssetEntity>?>(null) }
    var searchingRemote by remember { mutableStateOf(false) }

    val currency = prefs.displayCurrency
    val rate = health.rateFor(currency)

    LaunchedEffect(searchQuery) {
        val q = searchQuery.trim()
        if (q.length < 2) {
            remoteResults = null
            searchingRemote = false
            return@LaunchedEffect
        }
        delay(360)
        searchingRemote = true
        remoteResults = repo.searchAssets(q, includeRemote = true)
        searchingRemote = false
    }

    val displayed = remember(allAssets, selectedTab, searchQuery, remoteResults) {
        val q = searchQuery.trim().lowercase()
        if (q.isNotEmpty()) {
            val local = allAssets.filter {
                it.symbol.lowercase().contains(q) ||
                    it.name.lowercase().contains(q) ||
                    (it.contractAddress?.lowercase()?.contains(q) == true)
            }
            val merged = (local + remoteResults.orEmpty()).distinctBy { it.id }
            merged
        } else {
            when (selectedTab) {
                MarketTab.CRYPTO -> allAssets.filter { it.type == AssetType.CRYPTO }
                    .sortedWith(compareBy<AssetEntity> { it.marketCapRank ?: 999999 }.thenByDescending { it.marketCapUsd })
                MarketTab.WATCHLIST -> allAssets.filter { it.isWatchlisted }
                MarketTab.GAINERS -> allAssets.filter { it.type == AssetType.CRYPTO && it.change24hPct > 0.0 }
                    .sortedByDescending { it.change24hPct }.take(40)
                MarketTab.LOSERS -> allAssets.filter { it.type == AssetType.CRYPTO && it.change24hPct < 0.0 }
                    .sortedBy { it.change24hPct }.take(40)
                MarketTab.TRADFI -> allAssets.filter {
                    it.type in setOf(AssetType.STOCK, AssetType.FUND, AssetType.INDEX, AssetType.COMMODITY, AssetType.FOREX)
                }
            }
        }
    }

    PullToRefreshBox(
        isRefreshing = isRefreshing,
        onRefresh = { scope.launch { repo.refreshMarketCatalog(force = true) } },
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
                top = 10.dp,
                bottom = bottomPadding.calculateBottomPadding() + 92.dp
            ),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item(key = "header") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        Text("Markets", style = MaterialTheme.typography.headlineMedium)
                        Text(
                            text = "Unlimited watchlist · ${health.lastPriceSource}",
                            style = MaterialTheme.typography.labelSmall,
                            color = ext.textMuted
                        )
                    }
                    IconButton(onClick = { scope.launch { repo.refreshMarketCatalog(force = true) } }) {
                        Icon(Icons.Rounded.Refresh, contentDescription = "Refresh markets")
                    }
                }
            }

            item(key = "search") {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    StaterisSearchBar(
                        query = searchQuery,
                        onQueryChange = { searchQuery = it },
                        placeholder = "Search 15,000+ coins, stocks, ETFs, or 0x…"
                    )
                    if (searchingRemote) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            CircularProgressIndicator(modifier = Modifier.size(13.dp), strokeWidth = 2.dp)
                            Spacer(Modifier.width(6.dp))
                            Text(
                                "Querying CoinGecko, DefiLlama & Yahoo Finance…",
                                style = MaterialTheme.typography.labelSmall,
                                color = ext.textMuted
                            )
                        }
                    }
                }
            }

            if (searchQuery.isBlank()) {
                item(key = "tabs") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        MarketTab.entries.forEach { tab ->
                            FilterChip(
                                selected = selectedTab == tab,
                                onClick = { selectedTab = tab },
                                label = { Text(tab.label) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.2f),
                                    selectedLabelColor = MaterialTheme.colorScheme.primary
                                )
                            )
                        }
                    }
                }
            }

            if (displayed.isEmpty()) {
                item(key = "empty") {
                    EmptyStateCard(
                        icon = if (selectedTab == MarketTab.WATCHLIST) Icons.Rounded.StarOutline else Icons.AutoMirrored.Rounded.TrendingUp,
                        title = if (selectedTab == MarketTab.WATCHLIST) "Watchlist is empty" else "No matching assets",
                        description = if (selectedTab == MarketTab.WATCHLIST) {
                            "Tap the star icon on any cryptocurrency, stock, or ETF to pin it here — no cap on tracked items."
                        } else {
                            "Try another ticker, coin name, or paste an EVM 0x token contract address."
                        }
                    )
                }
            } else {
                items(displayed, key = { it.id }) { asset ->
                    MarketRowCard(
                        asset = asset,
                        currency = currency,
                        rate = rate,
                        onClick = { onOpenAsset(asset.id) },
                        onToggleWatch = { scope.launch { repo.toggleWatchlist(asset.id) } }
                    )
                }
            }
        }
    }
}

@Composable
private fun MarketRowCard(
    asset: AssetEntity,
    currency: DisplayCurrency,
    rate: Double,
    onClick: () -> Unit,
    onToggleWatch: () -> Unit
) {
    val ext = StaterisThemeTokens.ext
    StaterisCard(
        cornerRadius = 16.dp,
        contentPadding = PaddingValues(start = 12.dp, end = 6.dp, top = 11.dp, bottom = 11.dp),
        onClick = onClick
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AssetBadge(asset.symbol, asset.imageUrl, asset.accentColor, size = 38.dp)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1.1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    asset.marketCapRank?.let { r ->
                        Text(
                            text = "#$r ",
                            style = MaterialTheme.typography.labelSmall.tnum(),
                            color = ext.textMuted
                        )
                    }
                    Text(
                        text = asset.symbol,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                }
                Text(
                    text = asset.name,
                    style = MaterialTheme.typography.bodySmall,
                    color = ext.textMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (asset.marketCapUsd > 0.0) {
                    Text(
                        text = "MCap ${NumberFormatter.formatMoney(asset.marketCapUsd, currency, rate, compact = true)}",
                        style = MaterialTheme.typography.labelSmall.tnum(),
                        color = ext.textMuted
                    )
                } else {
                    Text(
                        text = asset.type.shortLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = ext.textMuted
                    )
                }
            }

            SparklineChart(
                values = asset.sparkline7d,
                isPositive = asset.change24hPct >= 0.0,
                modifier = Modifier.width(54.dp).height(26.dp).padding(horizontal = 4.dp)
            )

            Spacer(Modifier.width(6.dp))
            Column(horizontalAlignment = Alignment.End, modifier = Modifier.weight(0.85f)) {
                Text(
                    text = if (asset.currentPriceUsd > 0) NumberFormatter.formatPrice(asset.currentPriceUsd, currency, rate) else "—",
                    style = MaterialTheme.typography.titleSmall.tnum(),
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1
                )
                Spacer(Modifier.height(3.dp))
                DeltaPill(percent = asset.change24hPct, compact = true)
            }

            IconButton(onClick = onToggleWatch, modifier = Modifier.size(34.dp)) {
                Icon(
                    imageVector = if (asset.isWatchlisted) Icons.Rounded.Star else Icons.Rounded.StarOutline,
                    contentDescription = "Watchlist",
                    tint = if (asset.isWatchlisted) ext.warning else ext.textMuted.copy(alpha = 0.6f),
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}
