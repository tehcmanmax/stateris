package io.github.tehcmanmax.stateris.ui.transaction

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.tehcmanmax.stateris.data.local.AssetEntity
import io.github.tehcmanmax.stateris.data.local.TransactionEntity
import io.github.tehcmanmax.stateris.data.repository.StaterisRepository
import io.github.tehcmanmax.stateris.domain.engine.NumberFormatter
import io.github.tehcmanmax.stateris.domain.model.AssetType
import io.github.tehcmanmax.stateris.domain.model.Blockchain
import io.github.tehcmanmax.stateris.domain.model.DisplayCurrency
import io.github.tehcmanmax.stateris.domain.model.TransactionWay
import io.github.tehcmanmax.stateris.ui.components.AssetBadge
import io.github.tehcmanmax.stateris.ui.components.StaterisCard
import io.github.tehcmanmax.stateris.ui.components.StaterisSearchBar
import io.github.tehcmanmax.stateris.ui.components.TagPill
import io.github.tehcmanmax.stateris.ui.theme.StaterisThemeTokens
import io.github.tehcmanmax.stateris.ui.theme.tnum
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import io.github.tehcmanmax.stateris.ui.components.StaterisSwitch
import io.github.tehcmanmax.stateris.ui.components.staterisChipBorder
import io.github.tehcmanmax.stateris.ui.components.staterisChipColors

private val FIAT_QUOTE_CURRENCIES = setOf(
    "USD", "EUR", "GBP", "CHF", "CAD", "AUD", "JPY", "CNY", "INR", "BRL", "KRW"
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddTransactionScreen(
    repo: StaterisRepository,
    initialAssetId: String? = null,
    initialWay: TransactionWay = TransactionWay.BUY,
    editTransactionId: Long? = null,
    onDone: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val ext = StaterisThemeTokens.ext
    val portfolios by repo.portfolios.collectAsStateWithLifecycle(initialValue = emptyList())
    val allAssets by repo.assets.collectAsStateWithLifecycle(initialValue = emptyList())
    val prefs by repo.prefs.preferences.collectAsStateWithLifecycle(
        initialValue = io.github.tehcmanmax.stateris.data.preferences.UserPreferences()
    )

    var loadedExisting by remember { mutableStateOf<TransactionEntity?>(null) }
    var initializedFromExisting by rememberSaveable { mutableStateOf(false) }
    var selectedPortfolioId by rememberSaveable { mutableLongStateOf(0L) }
    var selectedAsset by remember { mutableStateOf<AssetEntity?>(null) }
    var selectedAssetId by rememberSaveable { mutableStateOf<String?>(null) }
    var way by rememberSaveable { mutableStateOf(initialWay) }
    var baseAmount by rememberSaveable { mutableStateOf("") }
    var unitPrice by rememberSaveable { mutableStateOf("") }
    var quoteTotal by rememberSaveable { mutableStateOf("") }
    var quoteCurrency by rememberSaveable { mutableStateOf("USD") }
    var feeAmount by rememberSaveable { mutableStateOf("") }
    var feeCurrency by rememberSaveable { mutableStateOf("USD") }
    var exchangeOrBroker by rememberSaveable { mutableStateOf("") }
    var sentFrom by rememberSaveable { mutableStateOf("MY_WALLET") }
    var sentTo by rememberSaveable { mutableStateOf("MY_WALLET") }
    var notes by rememberSaveable { mutableStateOf("") }
    var syncHolding by rememberSaveable { mutableStateOf(false) }
    var timestampMillis by rememberSaveable { mutableLongStateOf(System.currentTimeMillis()) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    var showAssetPicker by remember { mutableStateOf(false) }
    var showDatePicker by remember { mutableStateOf(false) }
    var showCustomAssetDialog by remember { mutableStateOf(false) }

    LaunchedEffect(portfolios, prefs.selectedPortfolioId, editTransactionId) {
        if (selectedPortfolioId == 0L && portfolios.isNotEmpty()) {
            selectedPortfolioId = portfolios.firstOrNull { it.id == prefs.selectedPortfolioId }?.id
                ?: portfolios.first().id
        }
    }

    LaunchedEffect(editTransactionId, initialAssetId, allAssets) {
        if (editTransactionId != null && editTransactionId > 0L && loadedExisting == null) {
            val tx = repo.getTransactionById(editTransactionId)
            if (tx != null) {
                loadedExisting = tx
                if (!initializedFromExisting) {
                    initializedFromExisting = true
                    selectedPortfolioId = tx.portfolioId
                    selectedAssetId = tx.assetId
                    selectedAsset = allAssets.firstOrNull { it.id == tx.assetId }
                    way = tx.way
                    baseAmount = tx.baseAmount
                    quoteTotal = tx.quoteAmount.orEmpty()
                    quoteCurrency = tx.quoteCurrency ?: "USD"
                    feeAmount = tx.feeAmount.orEmpty()
                    feeCurrency = tx.feeCurrency ?: quoteCurrency
                    exchangeOrBroker = tx.exchange ?: tx.broker.orEmpty()
                    sentFrom = tx.sentFrom ?: "MY_WALLET"
                    sentTo = tx.sentTo ?: "MY_WALLET"
                    notes = tx.notes.orEmpty()
                    syncHolding = tx.syncHolding
                    timestampMillis = tx.timestampMillis
                    val q = NumberFormatter.safeBigDecimal(tx.baseAmount)
                    val t = NumberFormatter.safeBigDecimal(tx.quoteAmount)
                    if (q > BigDecimal.ZERO && t > BigDecimal.ZERO) {
                        unitPrice = t.divide(q, 8, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString()
                    }
                } else if (selectedAsset == null && allAssets.isNotEmpty()) {
                    val targetId = selectedAssetId ?: tx.assetId
                    selectedAsset = allAssets.firstOrNull { it.id == targetId }
                }
            }
        } else if (loadedExisting != null && selectedAsset == null && allAssets.isNotEmpty()) {
            val targetId = selectedAssetId ?: loadedExisting!!.assetId
            selectedAsset = allAssets.firstOrNull { it.id == targetId }
        } else if (editTransactionId == null && selectedAsset == null && allAssets.isNotEmpty()) {
            val asset = (selectedAssetId ?: initialAssetId)?.let { id -> allAssets.firstOrNull { it.id == id } }
                ?: allAssets.firstOrNull { it.id == "bitcoin" }
                ?: allAssets.first()
            selectedAsset = asset
            selectedAssetId = asset.id
            if (unitPrice.isEmpty() && asset.currentPriceUsd > 0.0) {
                unitPrice = BigDecimal.valueOf(asset.currentPriceUsd).setScale(6, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString()
            }
        }
    }

    fun recalcTotal(qtyStr: String, priceStr: String, currencyCode: String = quoteCurrency) {
        val q = qtyStr.replace(",", ".").toBigDecimalOrNull()
        val p = priceStr.replace(",", ".").toBigDecimalOrNull()
        if (q != null && p != null) {
            val scale = if (currencyCode.uppercase() in FIAT_QUOTE_CURRENCIES) 2 else 8
            quoteTotal = q.multiply(p).setScale(scale, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString()
        }
    }

    fun recalcPrice(qtyStr: String, totalStr: String) {
        val q = qtyStr.replace(",", ".").toBigDecimalOrNull()
        val t = totalStr.replace(",", ".").toBigDecimalOrNull()
        if (q != null && q > BigDecimal.ZERO && t != null) {
            unitPrice = t.divide(q, 8, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString()
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
                navigationIcon = {
                    IconButton(onClick = onDone) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                },
                title = { Text(if (loadedExisting != null) "Edit Transaction" else "Add Transaction") },
                actions = {
                    if (loadedExisting != null) {
                        IconButton(onClick = {
                            scope.launch {
                                repo.deleteTransaction(loadedExisting!!.id)
                                onDone()
                            }
                        }) {
                            Icon(Icons.Rounded.Delete, contentDescription = "Delete", tint = ext.loss)
                        }
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Transaction type chips
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                TransactionWay.entries.forEach { w ->
                    val sel = way == w
                    val accent = when {
                        w == TransactionWay.BUY || w == TransactionWay.DEPOSIT -> ext.gain
                        w == TransactionWay.SELL || w == TransactionWay.WITHDRAW -> ext.loss
                        w == TransactionWay.TRANSFER -> MaterialTheme.colorScheme.secondary
                        else -> ext.income
                    }
                    FilterChip(
                        selected = sel,
                        onClick = {
                            way = w
                            if (w == TransactionWay.TRANSFER || w == TransactionWay.WITHDRAW) {
                                feeCurrency = selectedAsset?.symbol ?: "USD"
                            }
                        },
                        label = { Text(w.label) },
                        colors = staterisChipColors(accent),
                        border = staterisChipBorder(sel, accent)
                    )
                }
            }

            // Asset selector card
            StaterisCard(onClick = { showAssetPicker = true }) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val a = selectedAsset
                    if (a != null) {
                        AssetBadge(a.symbol, a.imageUrl, a.accentColor, size = 40.dp)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text("${a.name} (${a.symbol})", style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                text = "${a.type.label} · Live: ${NumberFormatter.formatPrice(a.currentPriceUsd, DisplayCurrency.USD, 1.0)}",
                                style = MaterialTheme.typography.bodySmall.tnum(),
                                color = ext.textMuted
                            )
                        }
                    } else {
                        Text("Select an asset…", modifier = Modifier.weight(1f))
                    }
                    Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = null, tint = ext.textMuted)
                }
            }

            // Portfolio picker chips (if multiple portfolios exist)
            if (portfolios.size > 1) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Portfolio", style = MaterialTheme.typography.labelMedium, color = ext.textMuted)
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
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

            // Quantity
            OutlinedTextField(
                value = baseAmount,
                onValueChange = { v ->
                    baseAmount = v
                    errorMsg = null
                    recalcTotal(v, unitPrice)
                },
                label = { Text(if (way == TransactionWay.DIVIDEND) "Shares / Units held" else "Quantity (${selectedAsset?.symbol ?: ""})") },
                placeholder = { Text("0.00") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(8.dp)
            )

            // Price & Total (for trades, income, or optional deposit cost basis)
            if (way != TransactionWay.TRANSFER) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (way != TransactionWay.DIVIDEND) {
                        OutlinedTextField(
                            value = unitPrice,
                            onValueChange = { v ->
                                unitPrice = v
                                recalcTotal(baseAmount, v)
                            },
                            label = { Text("Price / unit") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(8.dp)
                        )
                    }
                    OutlinedTextField(
                        value = quoteTotal,
                        onValueChange = { v ->
                            quoteTotal = v
                            if (way != TransactionWay.DIVIDEND) recalcPrice(baseAmount, v)
                        },
                        label = {
                            Text(
                                when (way) {
                                    TransactionWay.BUY -> "Total spent"
                                    TransactionWay.SELL -> "Total received"
                                    TransactionWay.DIVIDEND -> "Dividend received"
                                    else -> "Value (optional)"
                                }
                            )
                        },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(8.dp)
                    )
                }

                // Quote currency selector pills
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Quote:", style = MaterialTheme.typography.labelSmall, color = ext.textMuted)
                    listOf("USD", "EUR", "GBP", "CHF", "USDT", "USDC", "BTC", "ETH").forEach { code ->
                        FilterChip(
                            selected = quoteCurrency == code,
                            onClick = {
                                quoteCurrency = code
                                recalcTotal(baseAmount, unitPrice, code)
                            },
                            label = { Text(code, style = MaterialTheme.typography.labelSmall) },
                            colors = staterisChipColors(),
                            border = staterisChipBorder(quoteCurrency == code)
                        )
                    }
                }
            }

            // Transfer / Deposit / Withdraw counterparties
            if (way in setOf(TransactionWay.TRANSFER, TransactionWay.DEPOSIT, TransactionWay.WITHDRAW)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = sentFrom,
                        onValueChange = { sentFrom = it },
                        label = { Text("Sent from") },
                        placeholder = { Text("Kraken / OTHER_WALLET") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(8.dp)
                    )
                    OutlinedTextField(
                        value = sentTo,
                        onValueChange = { sentTo = it },
                        label = { Text("Sent to") },
                        placeholder = { Text("Ledger / MY_WALLET") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(8.dp)
                    )
                }
            }

            // Fee row
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = feeAmount,
                    onValueChange = { feeAmount = it },
                    label = { Text("Fee (optional)") },
                    placeholder = { Text("0.00") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.weight(1.3f),
                    shape = RoundedCornerShape(8.dp)
                )
                OutlinedTextField(
                    value = feeCurrency,
                    onValueChange = { feeCurrency = it.uppercase() },
                    label = { Text("Fee currency") },
                    singleLine = true,
                    modifier = Modifier.weight(0.7f),
                    shape = RoundedCornerShape(8.dp)
                )
            }

            // Exchange / Broker & Date
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = exchangeOrBroker,
                    onValueChange = { exchangeOrBroker = it },
                    label = { Text(if (selectedAsset?.type == AssetType.CRYPTO) "Exchange / Wallet" else "Broker") },
                    placeholder = { Text(if (selectedAsset?.type == AssetType.CRYPTO) "Kraken, Ledger…" else "IBKR, Robinhood…") },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(8.dp)
                )
                OutlinedButton(
                    onClick = { showDatePicker = true },
                    modifier = Modifier.height(56.dp).padding(top = 4.dp),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Icon(Icons.Rounded.CalendarMonth, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(NumberFormatter.formatDate(timestampMillis), maxLines = 1)
                }
            }

            // Also move the paid/received currency
            if (loadedExisting == null && way in setOf(TransactionWay.BUY, TransactionWay.SELL, TransactionWay.DIVIDEND)) {
                StaterisCard(cornerRadius = 8.dp, contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp)) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                text = if (way == TransactionWay.BUY) "Deduct from $quoteCurrency holding" else "Add to $quoteCurrency holding",
                                style = MaterialTheme.typography.titleSmall
                            )
                            Text(
                                text = "Subtracts what you paid from that holding (or adds what you received).",
                                style = MaterialTheme.typography.labelSmall,
                                color = ext.textMuted
                            )
                        }
                        StaterisSwitch(checked = syncHolding, onCheckedChange = { syncHolding = it })
                    }
                }
            }

            // Notes
            OutlinedTextField(
                value = notes,
                onValueChange = { notes = it },
                label = { Text("Notes (optional)") },
                placeholder = { Text("DCA batch, thesis, tx memo…") },
                minLines = 2,
                maxLines = 4,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(8.dp)
            )

            errorMsg?.let { msg ->
                Text(msg, color = ext.loss, style = MaterialTheme.typography.bodySmall)
            }

            var isSaving by remember { mutableStateOf(false) }

            Button(
                enabled = !isSaving,
                onClick = {
                    if (isSaving) return@Button
                    val asset = selectedAsset
                    val qtyDec = baseAmount.trim().replace(",", ".").toBigDecimalOrNull()
                    if (asset == null) {
                        errorMsg = "Please choose an asset."
                        return@Button
                    }
                    if (qtyDec == null || qtyDec <= BigDecimal.ZERO) {
                        errorMsg = "Enter a valid quantity greater than 0."
                        return@Button
                    }
                    val totalClean = quoteTotal.trim().replace(",", ".").toBigDecimalOrNull()
                        ?.takeIf { it > BigDecimal.ZERO }?.stripTrailingZeros()?.toPlainString()
                    val unitClean = unitPrice.trim().replace(",", ".").toBigDecimalOrNull()
                        ?.takeIf { it > BigDecimal.ZERO }?.stripTrailingZeros()?.toPlainString()
                    val feeClean = feeAmount.trim().replace(",", ".").toBigDecimalOrNull()
                        ?.takeIf { it > BigDecimal.ZERO }?.stripTrailingZeros()?.toPlainString()
                    val isTrad = asset.type in setOf(AssetType.STOCK, AssetType.FUND, AssetType.COMMODITY, AssetType.INDEX)

                    isSaving = true
                    errorMsg = null
                    scope.launch {
                        try {
                            val pid = if (selectedPortfolioId > 0L) selectedPortfolioId else repo.getDefaultPortfolioId()
                            repo.ensureAssetExists(asset)
                            val entity = (loadedExisting ?: TransactionEntity(
                                portfolioId = pid,
                                assetId = asset.id,
                                way = way,
                                baseAmount = qtyDec.stripTrailingZeros().toPlainString()
                            )).copy(
                                portfolioId = pid,
                                assetId = asset.id,
                                way = way,
                                baseAmount = qtyDec.stripTrailingZeros().toPlainString(),
                                quoteAmount = totalClean,
                                quoteCurrency = if (totalClean != null) quoteCurrency else null,
                                unitPriceUsd = if (quoteCurrency == "USD") unitClean else null,
                                feeAmount = feeClean,
                                feeCurrency = if (feeClean != null) feeCurrency.ifBlank { quoteCurrency } else null,
                                exchange = if (!isTrad) exchangeOrBroker.trim().ifEmpty { null } else null,
                                broker = if (isTrad) exchangeOrBroker.trim().ifEmpty { null } else null,
                                sentFrom = if (way in setOf(TransactionWay.TRANSFER, TransactionWay.DEPOSIT, TransactionWay.WITHDRAW)) sentFrom.trim().ifEmpty { null } else loadedExisting?.sentFrom,
                                sentTo = if (way in setOf(TransactionWay.TRANSFER, TransactionWay.DEPOSIT, TransactionWay.WITHDRAW)) sentTo.trim().ifEmpty { null } else loadedExisting?.sentTo,
                                notes = notes.trim().ifEmpty { null },
                                syncHolding = syncHolding,
                                timestampMillis = timestampMillis
                            )
                            repo.saveTransaction(entity, isEdit = loadedExisting != null)
                            onDone()
                        } catch (e: Exception) {
                            errorMsg = e.message ?: "Failed to save transaction."
                            isSaving = false
                        }
                    }
                },
                modifier = Modifier.fillMaxWidth().height(52.dp),
                shape = RoundedCornerShape(8.dp)
            ) {
                Icon(Icons.Rounded.Check, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text(if (loadedExisting != null) "Update Transaction" else "Save Transaction")
            }

            Spacer(Modifier.height(24.dp))
        }
    }

    // Live Asset Picker Bottom Sheet (supports local + CoinGecko + Yahoo + 0x contract search + custom!)
    if (showAssetPicker) {
        var search by remember { mutableStateOf("") }
        var results by remember { mutableStateOf(allAssets.take(60)) }
        var isSearching by remember { mutableStateOf(false) }

        LaunchedEffect(search) {
            if (search.isBlank()) {
                results = allAssets.take(60)
                return@LaunchedEffect
            }
            results = repo.searchAssets(search, includeRemote = false)
            if (search.trim().length >= 2) {
                delay(320)
                isSearching = true
                results = repo.searchAssets(search, includeRemote = true)
                isSearching = false
            }
        }

        ModalBottomSheet(
            onDismissRequest = { showAssetPicker = false },
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(520.dp)
                    .padding(horizontal = 16.dp)
            ) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Choose Asset", style = MaterialTheme.typography.titleLarge)
                    TextButton(onClick = {
                        showAssetPicker = false
                        showCustomAssetDialog = true
                    }) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Custom Asset")
                    }
                }
                Spacer(Modifier.height(8.dp))
                StaterisSearchBar(
                    query = search,
                    onQueryChange = { search = it },
                    placeholder = "Search crypto, stocks, ETFs, or 0x contract…"
                )
                if (isSearching) {
                    Row(Modifier.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(8.dp))
                        Text("Searching global markets…", style = MaterialTheme.typography.labelSmall, color = ext.textMuted)
                    }
                }
                Spacer(Modifier.height(8.dp))
                LazyColumn(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    items(results, key = { it.id }) { item ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .clickable {
                                    selectedAsset = item
                                    selectedAssetId = item.id
                                    if (item.currentPriceUsd > 0.0) {
                                        unitPrice = BigDecimal.valueOf(item.currentPriceUsd)
                                            .setScale(6, RoundingMode.HALF_UP)
                                            .stripTrailingZeros().toPlainString()
                                        recalcTotal(baseAmount, unitPrice)
                                    }
                                    showAssetPicker = false
                                }
                                .padding(horizontal = 8.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            AssetBadge(item.symbol, item.imageUrl, item.accentColor, size = 36.dp)
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(item.symbol, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                    TagPill(item.type.shortLabel, color = ext.textMuted)
                                }
                                Text(item.name, style = MaterialTheme.typography.bodySmall, color = ext.textMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            if (item.currentPriceUsd > 0.0) {
                                Text(
                                    NumberFormatter.formatPrice(item.currentPriceUsd, DisplayCurrency.USD, 1.0),
                                    style = MaterialTheme.typography.labelMedium.tnum()
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showDatePicker) {
        val zone = ZoneId.systemDefault()
        val currentLocal = Instant.ofEpochMilli(timestampMillis).atZone(zone)
        val initialUtcMidnight = currentLocal.toLocalDate().atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        val pickerState = rememberDatePickerState(initialSelectedDateMillis = initialUtcMidnight)
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    pickerState.selectedDateMillis?.let { selectedUtcMillis ->
                        val pickedDate = Instant.ofEpochMilli(selectedUtcMillis).atZone(ZoneOffset.UTC).toLocalDate()
                        timestampMillis = pickedDate.atTime(currentLocal.toLocalTime()).atZone(zone).toInstant().toEpochMilli()
                    }
                    showDatePicker = false
                }) { Text("OK") }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) { Text("Cancel") }
            }
        ) {
            DatePicker(state = pickerState)
        }
    }

    if (showCustomAssetDialog) {
        var sym by remember { mutableStateOf("") }
        var nm by remember { mutableStateOf("") }
        var pr by remember { mutableStateOf("") }
        var contract by remember { mutableStateOf("") }
        var chain by remember { mutableStateOf(Blockchain.ETHEREUM) }
        var type by remember { mutableStateOf(AssetType.CRYPTO) }

        AlertDialog(
            onDismissRequest = { showCustomAssetDialog = false },
            title = { Text("Create Custom Asset") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "For unlisted tokens or private investments. Paste a contract address to get a price from DefiLlama.",
                        style = MaterialTheme.typography.bodySmall,
                        color = ext.textMuted
                    )
                    OutlinedTextField(value = sym, onValueChange = { sym = it.uppercase() }, label = { Text("Ticker symbol") }, singleLine = true)
                    OutlinedTextField(value = nm, onValueChange = { nm = it }, label = { Text("Full name") }, singleLine = true)
                    OutlinedTextField(
                        value = pr,
                        onValueChange = { pr = it },
                        label = { Text("Initial price (USD)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true
                    )
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(AssetType.CRYPTO, AssetType.STOCK, AssetType.FUND, AssetType.COMMODITY, AssetType.FIAT).forEach { t ->
                            FilterChip(selected = type == t, onClick = { type = t }, label = { Text(t.shortLabel) }, colors = staterisChipColors(), border = staterisChipBorder(type == t))
                        }
                    }
                    if (type == AssetType.CRYPTO) {
                        OutlinedTextField(
                            value = contract,
                            onValueChange = { contract = it },
                            label = { Text("Contract address (optional)") },
                            placeholder = { Text("0x… or Solana mint") },
                            singleLine = true
                        )
                        if (contract.isNotBlank()) {
                            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                listOf(Blockchain.ETHEREUM, Blockchain.BASE, Blockchain.ARBITRUM, Blockchain.OPTIMISM, Blockchain.POLYGON, Blockchain.BSC, Blockchain.SOLANA).forEach { c ->
                                    FilterChip(selected = chain == c, onClick = { chain = c }, label = { Text(c.badge) }, colors = staterisChipColors(), border = staterisChipBorder(chain == c))
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = sym.isNotBlank(),
                    onClick = {
                        scope.launch {
                            val created = repo.createCustomAsset(
                                symbol = sym,
                                name = nm.ifBlank { sym },
                                type = type,
                                priceUsd = pr.trim().replace(",", ".").toDoubleOrNull()?.takeIf { it.isFinite() && it >= 0.0 } ?: 0.0,
                                contractAddress = contract.takeIf { it.isNotBlank() },
                                blockchain = if (contract.isNotBlank()) chain else null
                            )
                            selectedAsset = created
                            selectedAssetId = created.id
                            if (created.currentPriceUsd > 0) unitPrice = created.currentPriceUsd.toString()
                            showCustomAssetDialog = false
                        }
                    }
                ) { Text("Create") }
            },
            dismissButton = {
                TextButton(onClick = { showCustomAssetDialog = false }) { Text("Cancel") }
            }
        )
    }
}
