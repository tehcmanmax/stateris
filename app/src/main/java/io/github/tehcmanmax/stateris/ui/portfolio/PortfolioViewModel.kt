package io.github.tehcmanmax.stateris.ui.portfolio

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.tehcmanmax.stateris.data.local.AssetEntity
import io.github.tehcmanmax.stateris.data.local.PortfolioEntity
import io.github.tehcmanmax.stateris.data.local.TransactionEntity
import io.github.tehcmanmax.stateris.data.preferences.UserPreferences
import io.github.tehcmanmax.stateris.data.repository.StaterisRepository
import io.github.tehcmanmax.stateris.domain.engine.PortfolioCalculator
import io.github.tehcmanmax.stateris.domain.model.AssetType
import io.github.tehcmanmax.stateris.domain.model.ChartPoint
import io.github.tehcmanmax.stateris.domain.model.HoldingSort
import io.github.tehcmanmax.stateris.domain.model.HoldingSummary
import io.github.tehcmanmax.stateris.domain.model.MarketDataHealth
import io.github.tehcmanmax.stateris.domain.model.PortfolioSummary
import io.github.tehcmanmax.stateris.domain.model.TimeRange
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class PortfolioUiState(
    val portfolios: List<PortfolioEntity> = emptyList(),
    val selectedPortfolioId: Long = 0L,
    val selectedPortfolioName: String = "All Portfolios",
    val summary: PortfolioSummary = PortfolioSummary(),
    val displayedHoldings: List<HoldingSummary> = emptyList(),
    val chartPoints: List<ChartPoint> = emptyList(),
    val selectedRange: TimeRange = TimeRange.W1,
    val selectedTypeFilter: AssetType? = null,
    val selectedSort: HoldingSort = HoldingSort.VALUE_DESC,
    val searchQuery: String = "",
    val availableTypes: List<AssetType> = emptyList(),
    val prefs: UserPreferences = UserPreferences(),
    val health: MarketDataHealth = MarketDataHealth(),
    val isRefreshing: Boolean = false,
    val walletCount: Int = 0,
    val isLoaded: Boolean = false,
    val refreshError: String? = null
)

@OptIn(ExperimentalCoroutinesApi::class)
class PortfolioViewModel(private val repo: StaterisRepository) : ViewModel() {

    private val selectedRange = MutableStateFlow(TimeRange.W1)
    private val selectedType = MutableStateFlow<AssetType?>(null)
    private val selectedSort = MutableStateFlow(HoldingSort.VALUE_DESC)
    private val searchQuery = MutableStateFlow("")
    private val assetSeries = MutableStateFlow<Map<String, List<ChartPoint>>>(emptyMap())
    private val refreshError = MutableStateFlow<String?>(null)

    private val filterFlow = combine(selectedRange, selectedType, selectedSort, searchQuery) { r, t, s, q ->
        FilterParams(r, t, s, q)
    }

    private val snapshotsFlow = combine(repo.prefs.preferences, selectedRange) { p, r ->
        p.selectedPortfolioId to (System.currentTimeMillis() - r.durationMillis)
    }.flatMapLatest { (pid, since) ->
        repo.observeSnapshots(pid, since)
    }

    private val baseDataFlow = combine(
        repo.portfolios,
        repo.assets,
        repo.transactions,
        repo.wallets,
        repo.prefs.preferences
    ) { portfolios, assets, txs, wallets, prefs ->
        BaseData(portfolios, assets, txs, wallets.size, prefs)
    }

    val uiState: StateFlow<PortfolioUiState> = combine(
        baseDataFlow,
        filterFlow,
        repo.marketHealth,
        combine(repo.isRefreshingPrices, refreshError) { r, err -> r to err },
        combine(snapshotsFlow, assetSeries) { sn, ser -> sn to ser }
    ) { base, filter, health, (refreshing, err), (snaps, series) ->
        val pid = base.prefs.selectedPortfolioId
        val selectedPortfolio = base.portfolios.firstOrNull { it.id == pid }
        val activePid = selectedPortfolio?.id ?: 0L
        val filteredTxs = if (activePid == 0L) base.txs else base.txs.filter { it.portfolioId == activePid }
        val assetsById = base.assets.associateBy { it.id }

        val summary = PortfolioCalculator.computeSummary(
            transactions = filteredTxs,
            assetsById = assetsById,
            method = base.prefs.costBasisMethod,
            fxRatesFromUsd = health.fxRatesFromUsd
        )

        val baseList = if (base.prefs.showZeroBalances) {
            summary.holdings + summary.closedHoldings
        } else {
            summary.holdings
        }

        val availableTypes = baseList.map { it.type }.distinct().sortedBy { it.ordinal }
        val q = filter.query.trim().lowercase()
        val matching = baseList.filter { h ->
            (filter.type == null || h.type == filter.type) &&
                (q.isEmpty() || h.symbol.lowercase().contains(q) || h.name.lowercase().contains(q))
        }
        val sorted = when (filter.sort) {
            HoldingSort.VALUE_DESC -> matching.sortedByDescending { it.marketValueUsd }
            HoldingSort.VALUE_ASC -> matching.sortedBy { it.marketValueUsd }
            HoldingSort.CHANGE_24H_DESC -> matching.sortedByDescending { it.change24hPct }
            HoldingSort.CHANGE_24H_ASC -> matching.sortedBy { it.change24hPct }
            HoldingSort.PROFIT_DESC -> matching.sortedByDescending { it.unrealizedPnlUsd }
            HoldingSort.PROFIT_PCT_DESC -> matching.sortedByDescending { it.unrealizedPnlPct }
            HoldingSort.NAME_ASC -> matching.sortedBy { it.symbol }
        }

        val chart = PortfolioCalculator.buildPortfolioChart(
            summary = summary,
            transactions = filteredTxs,
            assetsById = assetsById,
            range = filter.range,
            assetPriceSeries = series,
            snapshots = snaps
        )

        PortfolioUiState(
            portfolios = base.portfolios,
            selectedPortfolioId = activePid,
            selectedPortfolioName = selectedPortfolio?.name ?: "All Portfolios",
            summary = summary,
            displayedHoldings = sorted,
            chartPoints = chart,
            selectedRange = filter.range,
            selectedTypeFilter = filter.type,
            selectedSort = filter.sort,
            searchQuery = filter.query,
            availableTypes = availableTypes,
            prefs = base.prefs,
            health = health,
            isRefreshing = refreshing,
            walletCount = base.walletCount,
            isLoaded = true,
            refreshError = err
        )
    }.flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), PortfolioUiState())

    fun selectRange(range: TimeRange) {
        selectedRange.value = range
        preloadTopHoldingHistory(range)
    }

    fun selectTypeFilter(type: AssetType?) {
        selectedType.value = if (selectedType.value == type) null else type
    }

    fun selectSort(sort: HoldingSort) {
        selectedSort.value = sort
    }

    fun setSearchQuery(q: String) {
        searchQuery.value = q
    }

    fun selectPortfolio(id: Long) {
        viewModelScope.launch { repo.prefs.setSelectedPortfolio(id) }
    }

    fun createPortfolio(name: String, colorHex: Long) {
        if (name.isBlank()) return
        viewModelScope.launch {
            val id = repo.createPortfolio(name, colorHex)
            repo.prefs.setSelectedPortfolio(id)
        }
    }

    fun toggleDiscreetMode() {
        viewModelScope.launch { repo.prefs.toggleDiscreetMode() }
    }

    fun refresh() {
        viewModelScope.launch {
            refreshError.value = null
            try {
                repo.refreshMarketCatalog(force = true)
                preloadTopHoldingHistory(selectedRange.value)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                refreshError.value = e.message?.take(140)?.takeIf { it.isNotBlank() }
                    ?: "Couldn't refresh market prices"
            }
        }
    }

    fun dismissRefreshError() {
        refreshError.value = null
    }

    fun loadDemoPortfolio() {
        viewModelScope.launch {
            repo.loadDemoPortfolio()
            repo.refreshMarketCatalog(force = true)
            preloadTopHoldingHistory(selectedRange.value)
        }
    }

    private fun preloadTopHoldingHistory(range: TimeRange) {
        viewModelScope.launch {
            val holdings = uiState.value.summary.holdings.take(6)
            if (holdings.isEmpty()) return@launch
            val map = mutableMapOf<String, List<ChartPoint>>()
            for (h in holdings) {
                val all = repo.searchAssets(h.symbol, includeRemote = false)
                val entity = all.firstOrNull { it.id == h.assetId } ?: continue
                val pts = runCatching { repo.getAssetPriceHistory(entity, range) }.getOrDefault(emptyList())
                if (pts.size >= 2) map[h.assetId] = pts
            }
            if (map.isNotEmpty() && selectedRange.value == range) {
                assetSeries.value = map
            }
        }
    }

    private data class FilterParams(
        val range: TimeRange,
        val type: AssetType?,
        val sort: HoldingSort,
        val query: String
    )

    private data class BaseData(
        val portfolios: List<PortfolioEntity>,
        val assets: List<AssetEntity>,
        val txs: List<TransactionEntity>,
        val walletCount: Int,
        val prefs: UserPreferences
    )
}
