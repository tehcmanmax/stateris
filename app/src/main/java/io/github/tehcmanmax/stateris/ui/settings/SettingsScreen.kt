package io.github.tehcmanmax.stateris.ui.settings

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.tehcmanmax.stateris.BuildConfig
import io.github.tehcmanmax.stateris.data.preferences.UserPreferences
import io.github.tehcmanmax.stateris.data.repository.StaterisRepository
import io.github.tehcmanmax.stateris.domain.engine.NumberFormatter
import io.github.tehcmanmax.stateris.domain.model.AppThemeMode
import io.github.tehcmanmax.stateris.domain.model.CostBasisMethod
import io.github.tehcmanmax.stateris.domain.model.DisplayCurrency
import io.github.tehcmanmax.stateris.domain.model.SyncInterval
import io.github.tehcmanmax.stateris.ui.components.SectionHeader
import io.github.tehcmanmax.stateris.ui.components.StaterisCard
import io.github.tehcmanmax.stateris.ui.components.StaterisLogo
import io.github.tehcmanmax.stateris.ui.theme.StaterisThemeTokens
import io.github.tehcmanmax.stateris.worker.WalletAndAlertSyncWorker
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    repo: StaterisRepository,
    onOpenCsv: () -> Unit,
    bottomPadding: PaddingValues = PaddingValues(0.dp)
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val ext = StaterisThemeTokens.ext
    val prefs by repo.prefs.preferences.collectAsStateWithLifecycle(initialValue = UserPreferences())
    val health by repo.marketHealth.collectAsStateWithLifecycle()

    var showCurrencySheet by remember { mutableStateOf(false) }
    var showCostBasisSheet by remember { mutableStateOf(false) }
    var showThemeSheet by remember { mutableStateOf(false) }
    var showSyncSheet by remember { mutableStateOf(false) }
    var showApiKeysDialog by remember { mutableStateOf(false) }
    var showDustDialog by remember { mutableStateOf(false) }
    var showWipeConfirm by remember { mutableStateOf(false) }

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
            Text("Settings", style = MaterialTheme.typography.headlineMedium)
        }

        // Data & CSV Import/Export
        item(key = "csv_card") {
            StaterisCard(onClick = onOpenCsv) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.FileUpload, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text("CSV Import / Export & Backup", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "Delta-compatible CSV, Holdings snapshot & full JSON backup",
                            style = MaterialTheme.typography.bodySmall,
                            color = ext.textMuted
                        )
                    }
                    Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = ext.textMuted)
                }
            }
        }

        // Portfolio & Accounting
        item(key = "accounting") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SectionHeader("Portfolio & Accounting")
                StaterisCard(contentPadding = PaddingValues(vertical = 4.dp)) {
                    SettingsRow(
                        title = "Display Currency",
                        subtitle = "${prefs.displayCurrency.code} (${prefs.displayCurrency.displayName}) · FX: ${health.lastFxSource}",
                        onClick = { showCurrencySheet = true }
                    )
                    HorizontalDivider(color = ext.cardBorder.copy(alpha = 0.5f))
                    SettingsRow(
                        title = "Cost-Basis Method",
                        subtitle = prefs.costBasisMethod.title,
                        onClick = { showCostBasisSheet = true }
                    )
                    HorizontalDivider(color = ext.cardBorder.copy(alpha = 0.5f))
                    SettingsToggleRow(
                        title = "Show Closed / Zero Positions",
                        subtitle = "Include fully sold assets in the Holdings list",
                        checked = prefs.showZeroBalances,
                        onCheckedChange = { scope.launch { repo.prefs.setShowZeroBalances(it) } }
                    )
                }
            }
        }

        // Appearance
        item(key = "appearance") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SectionHeader("Appearance")
                StaterisCard(contentPadding = PaddingValues(vertical = 4.dp)) {
                    SettingsRow(
                        title = "Theme",
                        subtitle = prefs.themeMode.label,
                        onClick = { showThemeSheet = true }
                    )
                    HorizontalDivider(color = ext.cardBorder.copy(alpha = 0.5f))
                    SettingsToggleRow(
                        title = "OLED Pure Black",
                        subtitle = "True #000000 background in Dark mode",
                        checked = prefs.oledPureBlack,
                        onCheckedChange = { scope.launch { repo.prefs.setOledPureBlack(it) } }
                    )
                }
            }
        }

        // Privacy & Security
        item(key = "security") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SectionHeader("Privacy & Security")
                StaterisCard(contentPadding = PaddingValues(vertical = 4.dp)) {
                    SettingsToggleRow(
                        title = "Discreet Mode",
                        subtitle = "Mask all monetary balances and quantities with •••••",
                        checked = prefs.discreetMode,
                        onCheckedChange = { scope.launch { repo.prefs.setDiscreetMode(it) } }
                    )
                    HorizontalDivider(color = ext.cardBorder.copy(alpha = 0.5f))
                    SettingsToggleRow(
                        title = "Block Screenshots & Recents Preview",
                        subtitle = "Applies Android FLAG_SECURE across the app",
                        checked = prefs.screenshotProtection,
                        onCheckedChange = { scope.launch { repo.prefs.setScreenshotProtection(it) } }
                    )
                    HorizontalDivider(color = ext.cardBorder.copy(alpha = 0.5f))
                    SettingsToggleRow(
                        title = "Biometric / Device Lock",
                        subtitle = "Require fingerprint, face, or PIN on app launch",
                        checked = prefs.biometricLockEnabled,
                        onCheckedChange = { scope.launch { repo.prefs.setBiometricLock(it) } }
                    )
                }
            }
        }

        // Background Wallet Sync & Spam Protection
        item(key = "sync") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SectionHeader("Wallet Auto-Sync & Filters")
                StaterisCard(contentPadding = PaddingValues(vertical = 4.dp)) {
                    SettingsRow(
                        title = "Background Sync Interval",
                        subtitle = prefs.syncInterval.label,
                        onClick = { showSyncSheet = true }
                    )
                    HorizontalDivider(color = ext.cardBorder.copy(alpha = 0.5f))
                    SettingsToggleRow(
                        title = "Sync on Wi-Fi Only",
                        subtitle = "Save mobile data during background checks",
                        checked = prefs.syncWifiOnly,
                        onCheckedChange = { v ->
                            scope.launch {
                                repo.prefs.setSyncWifiOnly(v)
                                WalletAndAlertSyncWorker.schedule(context, prefs.syncInterval, v)
                            }
                        }
                    )
                    HorizontalDivider(color = ext.cardBorder.copy(alpha = 0.5f))
                    SettingsToggleRow(
                        title = "Hide Scam / Phishing Tokens",
                        subtitle = "Filters airdrop spam tokens with URLs or claim bait",
                        checked = prefs.hideSpamTokens,
                        onCheckedChange = { scope.launch { repo.prefs.setHideSpamTokens(it) } }
                    )
                    HorizontalDivider(color = ext.cardBorder.copy(alpha = 0.5f))
                    SettingsRow(
                        title = "Dust Token Filter",
                        subtitle = if (prefs.dustFilterUsd > 0) "Ignore auto-synced tokens under $${"%.2f".format(java.util.Locale.US, prefs.dustFilterUsd)}" else "Disabled (import all)",
                        onClick = { showDustDialog = true }
                    )
                }
            }
        }

        // Free-Quota Providers & Optional Power-User API Keys
        item(key = "providers") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SectionHeader(
                    "Free-Quota Data Sources",
                    "Client-distributed public APIs + GitHub Pages CDN fallback"
                )
                StaterisCard(contentPadding = PaddingValues(vertical = 4.dp)) {
                    Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("Active price feed: ${health.lastPriceSource}", style = MaterialTheme.typography.titleSmall)
                        Text(
                            "Last refreshed: ${NumberFormatter.formatRelativeTime(health.lastPriceRefreshMillis)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = ext.textMuted
                        )
                        Text(
                            "Zero-cost architecture: Binance Data (6,000 weight/min per device), DefiLlama, CoinGecko, CoinPaprika, Yahoo Finance, Frankfurter ECB, Mempool.space, Blockscout v2, Routescan, PublicNode RPCs, Solana RPC, and GitHub Pages Fastly CDN.",
                            style = MaterialTheme.typography.labelSmall,
                            color = ext.textMuted
                        )
                    }
                    HorizontalDivider(color = ext.cardBorder.copy(alpha = 0.5f))
                    val configuredCount = listOf(
                        prefs.coinGeckoApiKey, prefs.etherscanApiKey,
                        prefs.customSolanaRpcUrl, prefs.customProxyBaseUrl
                    ).count { it.isNotBlank() }
                    SettingsRow(
                        title = "Optional API Keys & Custom Proxy",
                        subtitle = if (configuredCount == 0) "None needed (all features work keyless)" else "$configuredCount custom endpoint(s) configured",
                        onClick = { showApiKeysDialog = true }
                    )
                }
            }
        }

        // Data management
        item(key = "data") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SectionHeader("Data Management")
                StaterisCard(contentPadding = PaddingValues(vertical = 4.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                scope.launch {
                                    repo.loadDemoPortfolio()
                                    repo.refreshMarketCatalog(force = true)
                                }
                            }
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = MaterialTheme.colorScheme.secondary, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text("Load Demo Portfolio", style = MaterialTheme.typography.bodyLarge)
                            Text("Adds sample crypto & ETF trades for testing", style = MaterialTheme.typography.bodySmall, color = ext.textMuted)
                        }
                    }
                    HorizontalDivider(color = ext.cardBorder.copy(alpha = 0.5f))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showWipeConfirm = true }
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Rounded.DeleteForever, contentDescription = null, tint = ext.loss, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text("Clear All Local Data", style = MaterialTheme.typography.bodyLarge, color = ext.loss)
                            Text("Deletes all portfolios, transactions, wallets & alerts", style = MaterialTheme.typography.bodySmall, color = ext.textMuted)
                        }
                    }
                }
            }
        }

        // About & Obtainium
        item(key = "about") {
            StaterisCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    StaterisLogo(size = 38.dp)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text("Stateris v${BuildConfig.VERSION_NAME}", style = MaterialTheme.typography.titleMedium)
                        Text("GPL-3.0 Open Source · Android", style = MaterialTheme.typography.bodySmall, color = ext.textMuted)
                    }
                }
                Spacer(Modifier.height(10.dp))
                Text(
                    "100% local-first financial data. No accounts, no paywalls, no asset limits, no telemetry.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    TextButton(onClick = {
                        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(BuildConfig.GITHUB_REPO_URL))) }
                    }) {
                        Text("GitHub Repo")
                        Spacer(Modifier.width(4.dp))
                        Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(14.dp))
                    }
                    TextButton(onClick = {
                        val obtainiumUrl = "obtainium://add/${BuildConfig.GITHUB_REPO_URL}"
                        val webFallback = "https://apps.obtainium.imranr.dev/redirect?r=obtainium://add/https%3A%2F%2Fgithub.com%2Ftehcmanmax%2Fstateris"
                        runCatching {
                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(obtainiumUrl)))
                        }.onFailure {
                            runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(webFallback))) }
                        }
                    }) {
                        Text("Open in Obtainium")
                        Spacer(Modifier.width(4.dp))
                        Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(14.dp))
                    }
                }
            }
        }
    }

    if (showCurrencySheet) {
        OptionSheet("Display Currency", onDismiss = { showCurrencySheet = false }) {
            DisplayCurrency.entries.forEach { c ->
                SheetChoice(
                    label = "${c.code} · ${c.displayName} (${c.symbol.trim()})",
                    selected = prefs.displayCurrency == c
                ) {
                    scope.launch { repo.prefs.setDisplayCurrency(c) }
                    showCurrencySheet = false
                }
            }
        }
    }

    if (showCostBasisSheet) {
        OptionSheet("Cost-Basis Method", onDismiss = { showCostBasisSheet = false }) {
            CostBasisMethod.entries.forEach { m ->
                SheetChoice(
                    label = m.title,
                    sublabel = m.description,
                    selected = prefs.costBasisMethod == m
                ) {
                    scope.launch { repo.prefs.setCostBasisMethod(m) }
                    showCostBasisSheet = false
                }
            }
        }
    }

    if (showThemeSheet) {
        OptionSheet("Theme", onDismiss = { showThemeSheet = false }) {
            AppThemeMode.entries.forEach { m ->
                SheetChoice(label = m.label, selected = prefs.themeMode == m) {
                    scope.launch { repo.prefs.setThemeMode(m) }
                    showThemeSheet = false
                }
            }
        }
    }

    if (showSyncSheet) {
        OptionSheet("Background Sync Interval", onDismiss = { showSyncSheet = false }) {
            SyncInterval.entries.forEach { s ->
                SheetChoice(label = s.label, selected = prefs.syncInterval == s) {
                    scope.launch {
                        repo.prefs.setSyncInterval(s)
                        WalletAndAlertSyncWorker.schedule(context, s, prefs.syncWifiOnly)
                    }
                    showSyncSheet = false
                }
            }
        }
    }

    if (showDustDialog) {
        var dust by remember { mutableStateOf(prefs.dustFilterUsd.toString()) }
        AlertDialog(
            onDismissRequest = { showDustDialog = false },
            title = { Text("Dust Token Threshold (USD)") },
            text = {
                OutlinedTextField(
                    value = dust,
                    onValueChange = { dust = it },
                    label = { Text("Minimum token value (0 = off)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true
                )
            },
            confirmButton = {
                Button(onClick = {
                    dust.replace(",", ".").toDoubleOrNull()?.let { v ->
                        scope.launch { repo.prefs.setDustFilterUsd(v) }
                    }
                    showDustDialog = false
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { showDustDialog = false }) { Text("Cancel") } }
        )
    }

    if (showApiKeysDialog) {
        var cgKey by remember { mutableStateOf(prefs.coinGeckoApiKey) }
        var ethKey by remember { mutableStateOf(prefs.etherscanApiKey) }
        var solRpc by remember { mutableStateOf(prefs.customSolanaRpcUrl) }
        var proxy by remember { mutableStateOf(prefs.customProxyBaseUrl) }
        AlertDialog(
            onDismissRequest = { showApiKeysDialog = false },
            title = { Text("Optional API Keys & Proxy") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "Everything works free & keyless out of the box. Supply your own free-tier keys only for extra historical depth or higher quotas.",
                        style = MaterialTheme.typography.bodySmall,
                        color = ext.textMuted
                    )
                    OutlinedTextField(value = cgKey, onValueChange = { cgKey = it }, label = { Text("CoinGecko Demo API Key") }, singleLine = true)
                    OutlinedTextField(value = ethKey, onValueChange = { ethKey = it }, label = { Text("Etherscan V2 Key (all EVM history)") }, singleLine = true)
                    OutlinedTextField(value = solRpc, onValueChange = { solRpc = it }, label = { Text("Custom Solana RPC URL") }, singleLine = true)
                    OutlinedTextField(value = proxy, onValueChange = { proxy = it }, label = { Text("Cloudflare Worker Proxy URL") }, placeholder = { Text("https://…workers.dev") }, singleLine = true)
                }
            },
            confirmButton = {
                Button(onClick = {
                    scope.launch {
                        repo.prefs.setCoinGeckoApiKey(cgKey)
                        repo.prefs.setEtherscanApiKey(ethKey)
                        repo.prefs.setCustomSolanaRpcUrl(solRpc)
                        repo.prefs.setCustomProxyBaseUrl(proxy)
                    }
                    showApiKeysDialog = false
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { showApiKeysDialog = false }) { Text("Cancel") } }
        )
    }

    if (showWipeConfirm) {
        AlertDialog(
            onDismissRequest = { showWipeConfirm = false },
            title = { Text("Clear all local data?") },
            text = { Text("This permanently deletes all portfolios, transactions, tracked wallets, and price alerts from this device. Export a CSV or JSON backup first if you want to keep a copy.") },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = ext.loss),
                    onClick = {
                        scope.launch {
                            repo.clearAllUserData()
                            showWipeConfirm = false
                        }
                    }
                ) { Text("Delete Everything") }
            },
            dismissButton = { TextButton(onClick = { showWipeConfirm = false }) { Text("Cancel") } }
        )
    }
}

@Composable
private fun SettingsRow(title: String, subtitle: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = StaterisThemeTokens.ext.textMuted)
        }
        Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = StaterisThemeTokens.ext.textMuted)
    }
}

@Composable
private fun SettingsToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = 16.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = StaterisThemeTokens.ext.textMuted)
        }
        Spacer(Modifier.width(12.dp))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun OptionSheet(
    title: String,
    onDismiss: () -> Unit,
    content: @Composable () -> Unit
) {
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = MaterialTheme.colorScheme.surface) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp)
        ) {
            Text(title, style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.height(10.dp))
            content()
        }
    }
}

@Composable
private fun SheetChoice(
    label: String,
    sublabel: String? = null,
    selected: Boolean,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
            )
            if (sublabel != null) {
                Text(sublabel, style = MaterialTheme.typography.bodySmall, color = StaterisThemeTokens.ext.textMuted)
            }
        }
        if (selected) {
            Icon(Icons.Rounded.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
        }
    }
}
