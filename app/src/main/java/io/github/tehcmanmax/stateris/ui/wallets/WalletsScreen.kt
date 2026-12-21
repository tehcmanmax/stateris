package io.github.tehcmanmax.stateris.ui.wallets

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.tehcmanmax.stateris.data.local.TrackedWalletEntity
import io.github.tehcmanmax.stateris.data.preferences.UserPreferences
import io.github.tehcmanmax.stateris.data.repository.StaterisRepository
import io.github.tehcmanmax.stateris.domain.engine.AddressValidator
import io.github.tehcmanmax.stateris.domain.engine.NumberFormatter
import io.github.tehcmanmax.stateris.domain.model.Blockchain
import io.github.tehcmanmax.stateris.ui.asset.TransactionRowItem
import io.github.tehcmanmax.stateris.ui.components.ChainPill
import io.github.tehcmanmax.stateris.ui.components.EmptyStateCard
import io.github.tehcmanmax.stateris.ui.components.StaterisCard
import io.github.tehcmanmax.stateris.ui.components.TagPill
import io.github.tehcmanmax.stateris.ui.theme.StaterisThemeTokens
import io.github.tehcmanmax.stateris.ui.theme.tnum
import io.github.tehcmanmax.stateris.worker.NotificationHelper
import kotlinx.coroutines.launch
import io.github.tehcmanmax.stateris.ui.components.StaterisSwitch
import io.github.tehcmanmax.stateris.ui.components.staterisChipBorder
import io.github.tehcmanmax.stateris.ui.components.staterisChipColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WalletsScreen(
    repo: StaterisRepository,
    onEditTransaction: (Long) -> Unit,
    bottomPadding: PaddingValues = PaddingValues(0.dp)
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    val ext = StaterisThemeTokens.ext

    val wallets by repo.wallets.collectAsStateWithLifecycle(initialValue = emptyList())
    val portfolios by repo.portfolios.collectAsStateWithLifecycle(initialValue = emptyList())
    val assets by repo.assets.collectAsStateWithLifecycle(initialValue = emptyList())
    val prefs by repo.prefs.preferences.collectAsStateWithLifecycle(initialValue = UserPreferences())
    val health by repo.marketHealth.collectAsStateWithLifecycle()
    val syncingIds by repo.syncingWalletIds.collectAsStateWithLifecycle()

    var showAddSheet by remember { mutableStateOf(false) }
    var inspectWallet by remember { mutableStateOf<TrackedWalletEntity?>(null) }
    var deleteTarget by remember { mutableStateOf<TrackedWalletEntity?>(null) }
    var bannerMessage by remember { mutableStateOf<String?>(null) }
    val snackbarHostState = remember { SnackbarHostState() }

    val currency = prefs.displayCurrency
    val rate = health.rateFor(currency)
    val discreet = prefs.discreetMode
    val totalOnChainUsd = wallets.sumOf { it.lastEstimatedValueUsd }
    val assetsById = remember(assets) { assets.associateBy { it.id } }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = {
            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier.padding(bottom = bottomPadding.calculateBottomPadding())
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .background(MaterialTheme.colorScheme.background)
                .statusBarsPadding(),
        contentPadding = PaddingValues(
            start = 16.dp,
            end = 16.dp,
            top = 10.dp,
            bottom = bottomPadding.calculateBottomPadding() + 92.dp
        ),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item(key = "header") {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text("Wallets", style = MaterialTheme.typography.headlineMedium)
                    Text(
                        text = "Auto-detects inflows across ${Blockchain.entries.size} chains · Free & keyless",
                        style = MaterialTheme.typography.labelSmall,
                        color = ext.textMuted
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (wallets.isNotEmpty()) {
                        IconButton(
                            enabled = syncingIds.isEmpty(),
                            onClick = {
                                scope.launch {
                                    val (results, inflows) = repo.syncAllWallets(autoOnly = false)
                                    inflows.forEachIndexed { i, ev -> NotificationHelper.notifyInflow(context, ev, i, discreet = prefs.discreetMode || prefs.biometricLockEnabled) }
                                    val totalIn = results.sumOf { it.newInflows }
                                    val totalOut = results.sumOf { it.newOutflows }
                                    val errors = results.count { it.error != null }
                                    bannerMessage = when {
                                        errors > 0 -> "Synced ${results.size - errors}/${results.size} wallets · +$totalIn in, $totalOut out ($errors errors)"
                                        totalIn > 0 || totalOut > 0 -> "Synced ${results.size} wallet(s): +$totalIn inflows, $totalOut outflows added!"
                                        else -> "All ${results.size} wallet(s) are up to date."
                                    }
                                }
                            }
                        ) {
                            if (syncingIds.isNotEmpty()) {
                                CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                            } else {
                                Icon(Icons.Rounded.Sync, contentDescription = "Sync all wallets")
                            }
                        }
                    }
                    Button(
                        onClick = { showAddSheet = true },
                        shape = RoundedCornerShape(8.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Track")
                    }
                }
            }
        }

        // Security trust banner
        item(key = "trust_banner") {
            StaterisCard(
                cornerRadius = 8.dp,
                containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                borderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.35f),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Shield, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text("Watch-only", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
                        Text(
                            "Paste only public addresses. Stateris never asks for seed phrases or private keys and blocks accidental key pastes. Background sync: ${prefs.syncInterval.label}.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        bannerMessage?.let { msg ->
            item(key = "banner") {
                StaterisCard(
                    cornerRadius = 8.dp,
                    containerColor = ext.gainBg,
                    borderColor = ext.gain.copy(alpha = 0.4f),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                    onClick = { bannerMessage = null }
                ) {
                    Text(msg, style = MaterialTheme.typography.bodySmall, color = ext.gain, fontWeight = FontWeight.Medium)
                }
            }
        }

        if (wallets.isNotEmpty()) {
            item(key = "summary") {
                StaterisCard(cornerRadius = 8.dp) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column {
                            Text("Tracked On-Chain Value", style = MaterialTheme.typography.labelMedium, color = ext.textMuted)
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = NumberFormatter.formatMoney(totalOnChainUsd, currency, rate, discreet),
                                style = MaterialTheme.typography.headlineMedium.tnum()
                            )
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            TagPill("${wallets.size} active")
                            Spacer(Modifier.height(4.dp))
                            Text(
                                "${wallets.sumOf { it.detectedTxCount }} synced txs",
                                style = MaterialTheme.typography.labelSmall,
                                color = ext.textMuted
                            )
                        }
                    }
                }
            }

            items(wallets, key = { it.id }) { wallet ->
                val isSyncing = wallet.id in syncingIds
                val portfolioName = portfolios.firstOrNull { it.id == wallet.portfolioId }?.name ?: "Portfolio"
                WalletCard(
                    wallet = wallet,
                    portfolioName = portfolioName,
                    isSyncing = isSyncing,
                    valueText = NumberFormatter.formatMoney(wallet.lastEstimatedValueUsd, currency, rate, discreet),
                    discreet = discreet,
                    onSync = {
                        scope.launch {
                            val (res, inflows) = repo.syncWallet(wallet.id)
                            inflows.forEachIndexed { i, ev -> NotificationHelper.notifyInflow(context, ev, i, discreet = prefs.discreetMode || prefs.biometricLockEnabled) }
                            bannerMessage = if (res.error != null) {
                                "${wallet.label}: ${res.error}"
                            } else {
                                "${wallet.label} (${res.providerUsed}): +${res.newInflows} inflows, ${res.newOutflows} outflows"
                            }
                        }
                    },
                    onInspect = { inspectWallet = wallet },
                    onCopyAddress = {
                        clipboard.setText(AnnotatedString(wallet.address))
                        bannerMessage = "Copied ${AddressValidator.shortenAddress(wallet.address)}"
                    },
                    onOpenExplorer = {
                        val url = wallet.blockchain.explorerAddressUrl + wallet.address
                        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
                    },
                    onDelete = { deleteTarget = wallet }
                )
            }
        } else {
            item(key = "empty") {
                EmptyStateCard(
                    icon = Icons.Rounded.AccountBalanceWallet,
                    title = "No tracked wallets yet",
                    description = "Add any Bitcoin, Ethereum, Solana, Base, Arbitrum, Optimism, Polygon, BNB Chain, Avalanche, zkSync, Litecoin, TRON, XRP, or Dogecoin address. Incoming deposits are automatically detected and added to your portfolio."
                ) {
                    Button(onClick = { showAddSheet = true }, shape = RoundedCornerShape(8.dp)) {
                        Icon(Icons.Rounded.Add, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("Add Watch-Only Wallet")
                    }
                }
            }
        }
    }
    }

    // Add Wallet Bottom Sheet
    if (showAddSheet) {
        var address by remember { mutableStateOf("") }
        var label by remember { mutableStateOf("") }
        var selectedChain by remember { mutableStateOf(Blockchain.ETHEREUM) }
        var selectedPortfolioId by remember {
            mutableLongStateOf(
                portfolios.firstOrNull { it.id == prefs.selectedPortfolioId }?.id
                    ?: portfolios.firstOrNull()?.id ?: 0L
            )
        }
        var autoSync by remember { mutableStateOf(true) }
        var notifyInflow by remember { mutableStateOf(true) }
        var validationError by remember { mutableStateOf<String?>(null) }

        fun onAddressChanged(raw: String) {
            address = raw
            validationError = null
            if (AddressValidator.looksLikeSeedPhraseOrPrivateKey(raw)) {
                validationError = "Blocked: Looks like a seed phrase or private key! Paste ONLY a public address."
                return
            }
            val detected = AddressValidator.detectChains(raw)
            if (detected.isNotEmpty() && selectedChain !in detected) {
                selectedChain = detected.first()
            }
        }

        ModalBottomSheet(
            onDismissRequest = { showAddSheet = false },
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("Track Watch-Only Wallet", style = MaterialTheme.typography.titleLarge)
                Text(
                    "Incoming inflows and tokens will sync directly into your portfolio using free public RPCs & explorers.",
                    style = MaterialTheme.typography.bodySmall,
                    color = ext.textMuted
                )

                OutlinedTextField(
                    value = address,
                    onValueChange = ::onAddressChanged,
                    label = { Text("Public wallet address") },
                    placeholder = { Text("0x…, bc1…, So1…, T…, r…") },
                    trailingIcon = {
                        IconButton(onClick = {
                            clipboard.getText()?.text?.let { onAddressChanged(it.trim()) }
                        }) {
                            Icon(Icons.Rounded.ContentPaste, contentDescription = "Paste")
                        }
                    },
                    isError = validationError != null,
                    supportingText = validationError?.let { { Text(it, color = ext.loss) } },
                    singleLine = true,
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = label,
                    onValueChange = { label = it },
                    label = { Text("Wallet label") },
                    placeholder = { Text("e.g. Ledger Cold Vault, Phantom Main") },
                    singleLine = true,
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Blockchain", style = MaterialTheme.typography.labelMedium, color = ext.textMuted)
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Blockchain.entries.forEach { chain ->
                            val accent = Color(chain.accentHex)
                            FilterChip(
                                selected = selectedChain == chain,
                                onClick = {
                                    selectedChain = chain
                                    validationError = null
                                },
                                label = { Text(chain.displayName) },
                                colors = staterisChipColors(accent),
                                border = staterisChipBorder(selectedChain == chain, accent)
                            )
                        }
                    }
                    Text(
                        text = "Sync engine: ${selectedChain.syncCapability}",
                        style = MaterialTheme.typography.labelSmall,
                        color = ext.cyan
                    )
                }

                if (portfolios.size > 1) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Target Portfolio", style = MaterialTheme.typography.labelMedium, color = ext.textMuted)
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            portfolios.forEach { p ->
                                FilterChip(
                                    selected = selectedPortfolioId == p.id,
                                    onClick = { selectedPortfolioId = p.id },
                                    label = { Text(p.name) },
                                    colors = staterisChipColors(),
                                    border = staterisChipBorder(selectedPortfolioId == p.id)
                                )
                            }
                        }
                    }
                }

                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Auto-sync in background", style = MaterialTheme.typography.bodyMedium)
                    StaterisSwitch(checked = autoSync, onCheckedChange = { autoSync = it })
                }
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Notify on incoming crypto inflows", style = MaterialTheme.typography.bodyMedium)
                    StaterisSwitch(checked = notifyInflow, onCheckedChange = { notifyInflow = it })
                }

                Button(
                    onClick = {
                        val check = AddressValidator.validate(address, selectedChain)
                        if (!check.isValid) {
                            validationError = check.message ?: "Invalid address"
                            return@Button
                        }
                        scope.launch {
                            try {
                                val pid = if (selectedPortfolioId > 0L) selectedPortfolioId else repo.getDefaultPortfolioId()
                                val id = repo.addWallet(
                                    portfolioId = pid,
                                    label = label.ifBlank { "${selectedChain.displayName} ${AddressValidator.shortenAddress(check.normalizedAddress, 4, 4)}" },
                                    blockchain = selectedChain,
                                    address = check.normalizedAddress,
                                    autoSync = autoSync,
                                    notifyOnInflow = notifyInflow
                                )
                                showAddSheet = false
                                val (res, _) = repo.syncWallet(id)
                                bannerMessage = if (res.error != null) {
                                    "Wallet added — initial sync note: ${res.error}"
                                } else {
                                    "Wallet synced via ${res.providerUsed}: +${res.newInflows} inflows, ${res.newOutflows} outflows imported."
                                }
                            } catch (e: Throwable) {
                                validationError = if (e.message?.contains("UNIQUE", true) == true) {
                                    "This address is already tracked on ${selectedChain.displayName}."
                                } else {
                                    e.message ?: "Could not add wallet"
                                }
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth().height(50.dp),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text("Add & Sync Wallet Now")
                }
            }
        }
    }

    // Wallet Transactions Inspector Sheet
    inspectWallet?.let { w ->
        val walletTxs by repo.observeTransactionsByWallet(w.id).collectAsStateWithLifecycle(initialValue = emptyList())
        val sheetSnackbarHostState = remember { SnackbarHostState() }
        ModalBottomSheet(
            onDismissRequest = { inspectWallet = null },
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(480.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 16.dp)
                ) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                        Column(Modifier.weight(1f)) {
                            Text(w.label, style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(w.address, style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace), color = ext.textMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        ChainPill(w.blockchain)
                    }
                    Spacer(Modifier.height(10.dp))
                    Text(
                        "Detected Transactions (${walletTxs.size})",
                        style = MaterialTheme.typography.titleSmall,
                        color = ext.textMuted
                    )
                    Spacer(Modifier.height(8.dp))
                    if (walletTxs.isEmpty()) {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text("No transactions recorded for this wallet yet.", color = ext.textMuted)
                        }
                    } else {
                        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(walletTxs, key = { it.id }) { tx ->
                                val sym = assetsById[tx.assetId]?.symbol ?: tx.assetId.uppercase()
                                TransactionRowItem(
                                    tx = tx,
                                    symbol = sym,
                                    discreet = discreet,
                                    onClick = {
                                        inspectWallet = null
                                        onEditTransaction(tx.id)
                                    },
                                    onDelete = {
                                        scope.launch {
                                            repo.deleteTransaction(tx.id)
                                            sheetSnackbarHostState.currentSnackbarData?.dismiss()
                                            val result = sheetSnackbarHostState.showSnackbar(
                                                message = "Transaction deleted",
                                                actionLabel = "Undo",
                                                duration = SnackbarDuration.Short
                                            )
                                            if (result == SnackbarResult.ActionPerformed) {
                                                repo.saveTransaction(tx.copy(id = 0L), isEdit = false)
                                            }
                                        }
                                    }
                                )
                            }
                        }
                    }
                }
                SnackbarHost(
                    hostState = sheetSnackbarHostState,
                    modifier = Modifier.align(Alignment.BottomCenter)
                )
            }
        }
    }

    // Delete Wallet Confirmation Dialog
    deleteTarget?.let { target ->
        var removeAutoTxs by remember { mutableStateOf(false) }
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            title = { Text("Remove ${target.label}?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Stops tracking ${AddressValidator.shortenAddress(target.address)} on ${target.blockchain.displayName}.")
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = removeAutoTxs, onCheckedChange = { removeAutoTxs = it })
                        Text("Also delete ${target.detectedTxCount} auto-synced transactions", style = MaterialTheme.typography.bodySmall)
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    scope.launch {
                        repo.deleteWallet(target.id, removeAutoTxs)
                        deleteTarget = null
                    }
                }) { Text("Remove") }
            },
            dismissButton = {
                TextButton(onClick = { deleteTarget = null }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun WalletCard(
    wallet: TrackedWalletEntity,
    portfolioName: String,
    isSyncing: Boolean,
    valueText: String,
    discreet: Boolean,
    onSync: () -> Unit,
    onInspect: () -> Unit,
    onCopyAddress: () -> Unit,
    onOpenExplorer: () -> Unit,
    onDelete: () -> Unit
) {
    val ext = StaterisThemeTokens.ext
    val nativeQty = NumberFormatter.formatQuantity(
        NumberFormatter.safeBigDecimal(wallet.lastNativeBalance),
        wallet.blockchain.nativeSymbol,
        discreet
    )
    StaterisCard(cornerRadius = 8.dp, onClick = onInspect) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(Color(wallet.blockchain.accentHex).copy(alpha = 0.18f)),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    wallet.blockchain.badge.take(4),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = Color(wallet.blockchain.accentHex)
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(wallet.label, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = AddressValidator.shortenAddress(wallet.address, 7, 5),
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                        color = ext.textMuted
                    )
                    Text("· $portfolioName", style = MaterialTheme.typography.labelSmall, color = ext.textMuted, maxLines = 1)
                }
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(valueText, style = MaterialTheme.typography.titleMedium.tnum(), fontWeight = FontWeight.Bold)
                Text(nativeQty, style = MaterialTheme.typography.labelSmall.tnum(), color = ext.textMuted)
            }
        }

        Spacer(Modifier.height(10.dp))
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.weight(1f)) {
                ChainPill(wallet.blockchain)
                val statusColor = if (wallet.lastError != null) ext.loss else ext.textMuted
                Text(
                    text = if (wallet.lastSyncedMillis > 0L) {
                        "${wallet.lastSyncStatus} · ${NumberFormatter.formatRelativeTime(wallet.lastSyncedMillis)}"
                    } else wallet.lastSyncStatus,
                    style = MaterialTheme.typography.labelSmall,
                    color = statusColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        wallet.lastError?.let { err ->
            Spacer(Modifier.height(6.dp))
            Text(err, style = MaterialTheme.typography.labelSmall, color = ext.loss, maxLines = 2)
        }

        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedButton(
                onClick = onSync,
                enabled = !isSyncing,
                shape = RoundedCornerShape(8.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                modifier = Modifier.height(34.dp)
            ) {
                if (isSyncing) {
                    CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                } else {
                    Icon(Icons.Rounded.Sync, contentDescription = null, modifier = Modifier.size(14.dp))
                }
                Spacer(Modifier.width(5.dp))
                Text(if (isSyncing) "Syncing…" else "Sync Now", style = MaterialTheme.typography.labelMedium)
            }
            Text(
                text = "${wallet.detectedTxCount} txs",
                style = MaterialTheme.typography.labelSmall,
                color = ext.textMuted,
                modifier = Modifier.padding(horizontal = 4.dp)
            )
            Spacer(Modifier.weight(1f))
            IconButton(onClick = onCopyAddress, modifier = Modifier.size(32.dp)) {
                Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy address", tint = ext.textMuted, modifier = Modifier.size(16.dp))
            }
            IconButton(onClick = onOpenExplorer, modifier = Modifier.size(32.dp)) {
                Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = "Open in explorer", tint = ext.textMuted, modifier = Modifier.size(16.dp))
            }
            IconButton(onClick = onDelete, modifier = Modifier.size(32.dp)) {
                Icon(Icons.Rounded.Delete, contentDescription = "Delete wallet", tint = ext.textMuted, modifier = Modifier.size(16.dp))
            }
        }
    }
}
