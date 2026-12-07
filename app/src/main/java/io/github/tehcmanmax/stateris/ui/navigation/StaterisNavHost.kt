package io.github.tehcmanmax.stateris.ui.navigation

import android.net.Uri
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CandlestickChart
import androidx.compose.material.icons.rounded.PieChart
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.automirrored.rounded.ShowChart
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import io.github.tehcmanmax.stateris.data.repository.StaterisRepository
import io.github.tehcmanmax.stateris.domain.model.TransactionWay
import io.github.tehcmanmax.stateris.ui.analytics.AnalyticsScreen
import io.github.tehcmanmax.stateris.ui.asset.AssetDetailScreen
import io.github.tehcmanmax.stateris.ui.asset.AssetDetailViewModel
import io.github.tehcmanmax.stateris.ui.csv.CsvImportExportScreen
import io.github.tehcmanmax.stateris.ui.markets.MarketsScreen
import io.github.tehcmanmax.stateris.ui.portfolio.PortfolioScreen
import io.github.tehcmanmax.stateris.ui.portfolio.PortfolioViewModel
import io.github.tehcmanmax.stateris.ui.settings.SettingsScreen
import io.github.tehcmanmax.stateris.ui.theme.StaterisThemeTokens
import io.github.tehcmanmax.stateris.ui.transaction.AddTransactionScreen
import io.github.tehcmanmax.stateris.ui.wallets.WalletsScreen
import androidx.compose.material3.HorizontalDivider
import androidx.compose.foundation.layout.Column

private enum class TopTab(val route: String, val label: String, val icon: ImageVector) {
    PORTFOLIO("portfolio", "Portfolio", Icons.AutoMirrored.Rounded.ShowChart),
    MARKETS("markets", "Markets", Icons.Rounded.CandlestickChart),
    WALLETS("wallets", "Wallets", Icons.Rounded.AccountBalanceWallet),
    ANALYTICS("analytics", "Analytics", Icons.Rounded.PieChart),
    SETTINGS("settings", "Settings", Icons.Rounded.Settings)
}

@Composable
fun StaterisNavHost(repo: StaterisRepository) {
    val navController = rememberNavController()
    val backStack by navController.currentBackStackEntryAsState()
    val currentRoute = backStack?.destination?.route
    val showBottomBar = TopTab.entries.any { it.route == currentRoute }
    val showFab = currentRoute == TopTab.PORTFOLIO.route || currentRoute == TopTab.MARKETS.route

    val portfolioFactory = remember(repo) {
        object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T = PortfolioViewModel(repo) as T
        }
    }

    fun navigateToTab(route: String) {
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }

    fun openAsset(assetId: String) {
        navController.navigate("asset/${Uri.encode(assetId)}")
    }

    fun openAddTx(assetId: String? = null, way: TransactionWay = TransactionWay.BUY, editId: Long = -1L) {
        val enc = Uri.encode(assetId.orEmpty())
        navController.navigate("add_tx?assetId=$enc&way=${way.name}&editId=$editId")
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        floatingActionButton = {
            if (showFab) {
                FloatingActionButton(
                    onClick = { openAddTx() },
                    shape = RoundedCornerShape(8.dp),
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    elevation = FloatingActionButtonDefaults.elevation(defaultElevation = 1.dp)
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = "Add transaction", modifier = Modifier.size(22.dp))
                }
            }
        },
        bottomBar = {
            if (showBottomBar) {
                Column {
                HorizontalDivider(color = StaterisThemeTokens.ext.cardBorder)
                NavigationBar(
                    containerColor = MaterialTheme.colorScheme.surface,
                    tonalElevation = 0.dp
                ) {
                    TopTab.entries.forEach { tab ->
                        val selected = currentRoute == tab.route
                        NavigationBarItem(
                            selected = selected,
                            onClick = { navigateToTab(tab.route) },
                            icon = { Icon(tab.icon, contentDescription = tab.label, modifier = Modifier.size(22.dp)) },
                            label = { Text(tab.label, style = MaterialTheme.typography.labelSmall, maxLines = 1) },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = StaterisThemeTokens.ext.onSelected,
                                selectedTextColor = MaterialTheme.colorScheme.onSurface,
                                unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                indicatorColor = StaterisThemeTokens.ext.selectedBg
                            )
                        )
                    }
                }
                }
            }
        }
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = TopTab.PORTFOLIO.route
        ) {
            composable(TopTab.PORTFOLIO.route) {
                val vm: PortfolioViewModel = viewModel(factory = portfolioFactory)
                PortfolioScreen(
                    viewModel = vm,
                    onOpenAsset = ::openAsset,
                    onAddTransaction = { openAddTx() },
                    onOpenWallets = { navigateToTab(TopTab.WALLETS.route) },
                    onOpenCsv = { navController.navigate("csv") },
                    bottomPadding = innerPadding
                )
            }
            composable(TopTab.MARKETS.route) {
                MarketsScreen(
                    repo = repo,
                    onOpenAsset = ::openAsset,
                    bottomPadding = innerPadding
                )
            }
            composable(TopTab.WALLETS.route) {
                WalletsScreen(
                    repo = repo,
                    onEditTransaction = { txId -> openAddTx(editId = txId) },
                    bottomPadding = innerPadding
                )
            }
            composable(TopTab.ANALYTICS.route) {
                AnalyticsScreen(
                    repo = repo,
                    onOpenAsset = ::openAsset,
                    bottomPadding = innerPadding
                )
            }
            composable(TopTab.SETTINGS.route) {
                SettingsScreen(
                    repo = repo,
                    onOpenCsv = { navController.navigate("csv") },
                    bottomPadding = innerPadding
                )
            }
            composable(
                route = "asset/{assetId}",
                arguments = listOf(navArgument("assetId") { type = NavType.StringType })
            ) { entry ->
                val rawId = Uri.decode(entry.arguments?.getString("assetId").orEmpty())
                val factory = remember(rawId, repo) {
                    object : ViewModelProvider.Factory {
                        @Suppress("UNCHECKED_CAST")
                        override fun <T : ViewModel> create(modelClass: Class<T>): T =
                            AssetDetailViewModel(rawId, repo) as T
                    }
                }
                val vm: AssetDetailViewModel = viewModel(key = "asset:$rawId", factory = factory)
                AssetDetailScreen(
                    viewModel = vm,
                    onBack = { navController.popBackStack() },
                    onAddTransactionForAsset = { id, way -> openAddTx(assetId = id, way = way) },
                    onEditTransaction = { txId -> openAddTx(editId = txId) }
                )
            }
            composable(
                route = "add_tx?assetId={assetId}&way={way}&editId={editId}",
                arguments = listOf(
                    navArgument("assetId") { type = NavType.StringType; defaultValue = "" },
                    navArgument("way") { type = NavType.StringType; defaultValue = TransactionWay.BUY.name },
                    navArgument("editId") { type = NavType.LongType; defaultValue = -1L }
                )
            ) { entry ->
                val aid = Uri.decode(entry.arguments?.getString("assetId").orEmpty()).takeIf { it.isNotBlank() }
                val w = TransactionWay.parse(entry.arguments?.getString("way"))
                val eid = entry.arguments?.getLong("editId")?.takeIf { it > 0L }
                AddTransactionScreen(
                    repo = repo,
                    initialAssetId = aid,
                    initialWay = w,
                    editTransactionId = eid,
                    onDone = { navController.popBackStack() }
                )
            }
            composable("csv") {
                CsvImportExportScreen(
                    repo = repo,
                    onBack = { navController.popBackStack() }
                )
            }
        }
    }
}
