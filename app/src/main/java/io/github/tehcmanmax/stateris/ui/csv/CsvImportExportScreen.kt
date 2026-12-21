package io.github.tehcmanmax.stateris.ui.csv

import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.tehcmanmax.stateris.data.preferences.UserPreferences
import io.github.tehcmanmax.stateris.data.repository.StaterisRepository
import io.github.tehcmanmax.stateris.domain.csv.TransactionCsvExporter
import io.github.tehcmanmax.stateris.domain.engine.NumberFormatter
import io.github.tehcmanmax.stateris.domain.model.CsvImportPreview
import io.github.tehcmanmax.stateris.domain.model.TransactionCsvBalances
import io.github.tehcmanmax.stateris.ui.components.SectionHeader
import io.github.tehcmanmax.stateris.ui.components.StaterisCard
import io.github.tehcmanmax.stateris.ui.components.TagPill
import io.github.tehcmanmax.stateris.ui.theme.StaterisThemeTokens
import kotlinx.coroutines.launch
import java.io.File
import java.time.LocalDate
import io.github.tehcmanmax.stateris.ui.components.StaterisSwitch
import io.github.tehcmanmax.stateris.ui.components.staterisChipBorder
import io.github.tehcmanmax.stateris.ui.components.staterisChipColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CsvImportExportScreen(
    repo: StaterisRepository,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val ext = StaterisThemeTokens.ext

    val portfolios by repo.portfolios.collectAsStateWithLifecycle(initialValue = emptyList())
    val prefs by repo.prefs.preferences.collectAsStateWithLifecycle(initialValue = UserPreferences())

    var targetPortfolioId by remember { mutableLongStateOf(0L) }
    var preview by remember { mutableStateOf<CsvImportPreview?>(null) }
    var skipDuplicates by remember { mutableStateOf(true) }
    var applyQuoteMovements by remember { mutableStateOf(true) }
    var statusMessage by remember { mutableStateOf<String?>(null) }
    var statusIsError by remember { mutableStateOf(false) }
    var pendingExportKind by rememberSaveable { mutableStateOf<String?>(null) }
    var pendingExportPortfolioId by rememberSaveable { mutableLongStateOf(0L) }

    LaunchedEffect(portfolios, prefs.selectedPortfolioId) {
        // Also re-pick when the remembered portfolio no longer exists (e.g. after clearing data).
        if (portfolios.isNotEmpty() && portfolios.none { it.id == targetPortfolioId }) {
            targetPortfolioId = portfolios.firstOrNull { it.id == prefs.selectedPortfolioId }?.id
                ?: portfolios.first().id
        }
    }

    fun readUriText(uri: Uri): String =
        context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
            ?: error("Could not read selected file.")

    fun queryFileName(uri: Uri): String {
        context.contentResolver.query(uri, null, null, null, null)?.use { c ->
            val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (idx >= 0 && c.moveToFirst()) return c.getString(idx)
        }
        return uri.lastPathSegment ?: "import.csv"
    }

    fun writeUriText(uri: Uri, text: String) {
        context.contentResolver.openOutputStream(uri)?.bufferedWriter(Charsets.UTF_8)?.use { it.write(text) }
            ?: error("Could not write to destination.")
    }

    fun shareTempFile(fileName: String, content: String, mime: String) {
        runCatching {
            val dir = File(context.cacheDir, "exports").apply { mkdirs() }
            val file = File(dir, fileName).apply { writeText(content, Charsets.UTF_8) }
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = mime
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(intent, "Share $fileName"))
        }.onFailure {
            statusMessage = "Share failed: ${it.message}"
            statusIsError = true
        }
    }

    val openCsvLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            runCatching {
                val text = readUriText(uri)
                val name = queryFileName(uri)
                preview = repo.previewCsvImport(text, name)
                statusMessage = null
            }.onFailure {
                statusMessage = "Failed to read CSV: ${it.message}"
                statusIsError = true
            }
        }
    }

    val openJsonLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            runCatching {
                val imported = repo.importFullJsonBackup(readUriText(uri))
                statusMessage = "Restored backup successfully ($imported new transactions imported)."
                statusIsError = false
            }.onFailure {
                statusMessage = "Backup restore failed: ${it.message}"
                statusIsError = true
            }
        }
    }

    val saveFileLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        val kind = pendingExportKind
        val portfolioId = pendingExportPortfolioId
        pendingExportKind = null
        if (uri == null || kind == null) return@rememberLauncherForActivityResult
        scope.launch {
            runCatching {
                val content = when (kind) {
                    "transactions_csv" -> repo.exportTransactionsCsv(portfolioId)
                    "holdings_csv" -> repo.exportHoldingsCsv(portfolioId)
                    else -> return@launch
                }
                writeUriText(uri, content)
                statusMessage = "Saved ${queryFileName(uri)} successfully."
                statusIsError = false
            }.onFailure {
                statusMessage = "Export failed: ${it.message}"
                statusIsError = true
            }
        }
    }

    val saveJsonLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        val kind = pendingExportKind
        pendingExportKind = null
        if (uri == null || kind != "full_json") return@rememberLauncherForActivityResult
        scope.launch {
            runCatching {
                val content = repo.exportFullJsonBackup()
                writeUriText(uri, content)
                statusMessage = "Saved full JSON backup successfully."
                statusIsError = false
            }.onFailure {
                statusMessage = "Backup failed: ${it.message}"
                statusIsError = true
            }
        }
    }

    val today = LocalDate.now().toString()

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                },
                title = { Text("CSV & Backup") }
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
            statusMessage?.let { msg ->
                val color = if (statusIsError) ext.loss else ext.gain
                StaterisCard(
                    cornerRadius = 8.dp,
                    containerColor = color.copy(alpha = 0.14f),
                    borderColor = color.copy(alpha = 0.4f),
                    contentPadding = PaddingValues(14.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            if (statusIsError) Icons.Rounded.Warning else Icons.Rounded.CheckCircle,
                            contentDescription = null,
                            tint = color,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(msg, style = MaterialTheme.typography.bodySmall, color = color, fontWeight = FontWeight.Medium)
                    }
                }
            }

            // Target / Scope portfolio picker
            if (portfolios.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Import Target Portfolio", style = MaterialTheme.typography.labelMedium, color = ext.textMuted)
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        portfolios.forEach { p ->
                            FilterChip(
                                selected = targetPortfolioId == p.id,
                                onClick = { targetPortfolioId = p.id },
                                label = { Text(p.name) },
                                colors = staterisChipColors(),
                                border = staterisChipBorder(targetPortfolioId == p.id)
                            )
                        }
                    }
                }
            }

            // IMPORT CSV SECTION
            SectionHeader(
                title = "Import CSV",
                subtitle = "Transactions from a CSV file"
            )
            StaterisCard {
                Text(
                    "Pick a CSV with one transaction per row. You'll see a preview before anything is saved. Use the template if you're building a file by hand.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(12.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(
                        onClick = { openCsvLauncher.launch(arrayOf("text/csv", "text/comma-separated-values", "text/plain", "*/*")) },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Icon(Icons.Rounded.FileUpload, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Pick CSV File")
                    }
                    OutlinedButton(
                        onClick = {
                            shareTempFile(
                                "stateris-import-template.csv",
                                TransactionCsvExporter.sampleTemplateCsv(),
                                "text/csv"
                            )
                        },
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Icon(Icons.Rounded.Description, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Template")
                    }
                }
            }

            // LIVE CSV PREVIEW CARD
            preview?.let { p ->
                StaterisCard(
                    borderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)
                ) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(p.fileName, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(p.detectedFormat, style = MaterialTheme.typography.labelSmall, color = ext.cyan)
                        }
                        TagPill("${p.rows.size} rows")
                    }
                    Spacer(Modifier.height(10.dp))
                    Text(
                        "Assets detected: ${p.uniqueAssets.take(12).joinToString(", ")}" +
                            if (p.uniqueAssets.size > 12) " +${p.uniqueAssets.size - 12} more" else "",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (p.skippedHeaderLines > 0) {
                        Text(
                            "Skipped ${p.skippedHeaderLines} instruction row(s) above header.",
                            style = MaterialTheme.typography.labelSmall,
                            color = ext.textMuted
                        )
                    }
                    val rowsToImport = if (skipDuplicates) p.rows.filterNot { it.isDuplicate } else p.rows
                    val changes = TransactionCsvBalances.netChanges(rowsToImport, applyQuoteMovements)
                    if (changes.isNotEmpty()) {
                        Spacer(Modifier.height(8.dp))
                        Text("Balance change after import", style = MaterialTheme.typography.labelMedium, color = ext.textMuted)
                        changes.take(12).forEach { (sym, qty) ->
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(sym, style = MaterialTheme.typography.bodySmall)
                                Text(
                                    (if (qty.signum() > 0) "+" else "") + qty.toPlainString(),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (qty.signum() < 0) ext.loss else MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                        if (changes.size > 12) {
                            Text("…and ${changes.size - 12} more", style = MaterialTheme.typography.labelSmall, color = ext.textMuted)
                        }
                    }
                    if (p.duplicateCount > 0) {
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "${p.duplicateCount} duplicate row(s) already in your ledger.",
                            style = MaterialTheme.typography.labelSmall,
                            color = ext.warning
                        )
                    }

                    Spacer(Modifier.height(8.dp))
                    HorizontalDivider(color = ext.cardBorder)
                    p.rows.take(5).forEach { row ->
                        Row(
                            Modifier.fillMaxWidth().padding(vertical = 6.dp),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(
                                    "${row.way.label} ${row.baseAmount} ${row.baseSymbol}" + if (row.isDuplicate) " (DUP)" else "",
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (row.isDuplicate) ext.textMuted else MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    NumberFormatter.formatDateTime(row.timestampMillis),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = ext.textMuted
                                )
                            }
                            if (row.quoteAmount != null) {
                                Text("${row.quoteAmount} ${row.quoteCurrency ?: "USD"}", style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                    if (p.rows.size > 5) {
                        Text("…and ${p.rows.size - 5} more rows", style = MaterialTheme.typography.labelSmall, color = ext.textMuted)
                    }

                    if (p.warnings.isNotEmpty()) {
                        Spacer(Modifier.height(8.dp))
                        Text("Warnings (${p.warnings.size} skipped):", style = MaterialTheme.typography.labelSmall, color = ext.warning, fontWeight = FontWeight.Bold)
                        p.warnings.take(4).forEach { w ->
                            Text("Line ${w.lineNumber}: ${w.message}", style = MaterialTheme.typography.labelSmall, color = ext.warning)
                        }
                    }

                    Spacer(Modifier.height(10.dp))
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Skip duplicate transactions", style = MaterialTheme.typography.bodySmall)
                        StaterisSwitch(checked = skipDuplicates, onCheckedChange = { skipDuplicates = it })
                    }
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                        Column(Modifier.weight(1f)) {
                            Text("Also move the paid currency", style = MaterialTheme.typography.bodySmall)
                            Text(
                                "e.g. buying ETH with BTC subtracts the BTC",
                                style = MaterialTheme.typography.labelSmall,
                                color = ext.textMuted
                            )
                        }
                        StaterisSwitch(checked = applyQuoteMovements, onCheckedChange = { applyQuoteMovements = it })
                    }
                    Spacer(Modifier.height(10.dp))
                    val countToImport = if (skipDuplicates) p.importableCount else p.rows.size
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { preview = null }, modifier = Modifier.weight(0.4f), shape = RoundedCornerShape(8.dp)) {
                            Text("Cancel")
                        }
                        Button(
                            enabled = countToImport > 0,
                            onClick = {
                                scope.launch {
                                    runCatching {
                                        repo.commitCsvImport(p.rows, targetPortfolioId, skipDuplicates, applyQuoteMovements)
                                    }.onSuccess { inserted ->
                                        preview = null
                                        statusMessage = "Imported $inserted transaction(s)."
                                        statusIsError = false
                                        runCatching { repo.refreshMarketCatalog(force = true) }
                                    }.onFailure {
                                        statusMessage = "Import failed, nothing was saved: ${it.message ?: it.javaClass.simpleName}"
                                        statusIsError = true
                                    }
                                }
                            },
                            modifier = Modifier.weight(0.6f),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text("Import $countToImport Row${if (countToImport == 1) "" else "s"}")
                        }
                    }
                }
            }

            // EXPORT CSV SECTION
            SectionHeader(
                title = "Export CSV",
                subtitle = "Opens in any spreadsheet app and can be imported again"
            )
            StaterisCard {
                Text("Transactions CSV", style = MaterialTheme.typography.titleSmall)
                Text(
                    "Every transaction with date, type, amounts, prices, fees, exchange and notes.",
                    style = MaterialTheme.typography.bodySmall,
                    color = ext.textMuted
                )
                Spacer(Modifier.height(10.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = {
                            pendingExportKind = "transactions_csv"
                            pendingExportPortfolioId = prefs.selectedPortfolioId
                            saveFileLauncher.launch("stateris-transactions-$today.csv")
                        },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Icon(Icons.Rounded.FileDownload, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Save CSV")
                    }
                    OutlinedButton(
                        onClick = {
                            scope.launch {
                                val csv = repo.exportTransactionsCsv(prefs.selectedPortfolioId)
                                shareTempFile("stateris-transactions-$today.csv", csv, "text/csv")
                            }
                        },
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Share")
                    }
                }

                Spacer(Modifier.height(14.dp))
                HorizontalDivider(color = ext.cardBorder)
                Spacer(Modifier.height(14.dp))

                Text("Holdings Snapshot CSV", style = MaterialTheme.typography.titleSmall)
                Text(
                    "One row per asset: quantity, average buy price, current price, value and profit/loss.",
                    style = MaterialTheme.typography.bodySmall,
                    color = ext.textMuted
                )
                Spacer(Modifier.height(10.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = {
                            pendingExportKind = "holdings_csv"
                            pendingExportPortfolioId = prefs.selectedPortfolioId
                            saveFileLauncher.launch("stateris-holdings-$today.csv")
                        },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Icon(Icons.Rounded.FileDownload, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Save Holdings CSV")
                    }
                    OutlinedButton(
                        onClick = {
                            scope.launch {
                                val csv = repo.exportHoldingsCsv(prefs.selectedPortfolioId)
                                shareTempFile("stateris-holdings-$today.csv", csv, "text/csv")
                            }
                        },
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                    }
                }
            }

            // FULL JSON BACKUP / RESTORE
            SectionHeader(
                title = "Full Local Backup (JSON)",
                subtitle = "Everything in the app, for moving to another phone"
            )
            StaterisCard {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(
                        onClick = {
                            pendingExportKind = "full_json"
                            saveJsonLauncher.launch("stateris-backup-$today.json")
                        },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Icon(Icons.Rounded.Backup, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Export JSON")
                    }
                    OutlinedButton(
                        onClick = { openJsonLauncher.launch(arrayOf("application/json", "*/*")) },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Icon(Icons.Rounded.Restore, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Restore JSON")
                    }
                }
            }

            Spacer(Modifier.height(24.dp))
        }
    }
}
