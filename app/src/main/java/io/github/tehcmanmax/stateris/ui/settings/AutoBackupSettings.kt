package io.github.tehcmanmax.stateris.ui.settings

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import io.github.tehcmanmax.stateris.data.backup.AutoBackupWriter
import io.github.tehcmanmax.stateris.data.preferences.UserPreferences
import io.github.tehcmanmax.stateris.data.repository.StaterisRepository
import io.github.tehcmanmax.stateris.domain.engine.NumberFormatter
import io.github.tehcmanmax.stateris.domain.model.BackupFrequency
import io.github.tehcmanmax.stateris.ui.components.SegmentedSelector
import io.github.tehcmanmax.stateris.ui.theme.StaterisThemeTokens
import io.github.tehcmanmax.stateris.worker.AutoBackupWorker
import kotlinx.coroutines.launch

private val KEEP_OPTIONS = listOf(5, 10, 30)

/** Settings card body for scheduled JSON backups to a user-chosen folder. */
@Composable
internal fun AutoBackupSettings(repo: StaterisRepository, prefs: UserPreferences) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val ext = StaterisThemeTokens.ext
    val hasFolder = prefs.autoBackupFolderUri.isNotBlank()
    var running by remember { mutableStateOf(false) }
    // Frequency chosen before a folder exists: applied once the picker returns a folder.
    var pendingFrequencyName by rememberSaveable { mutableStateOf<String?>(null) }

    val folderPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri: Uri? ->
        val chosenFrequency = pendingFrequencyName?.let { name ->
            BackupFrequency.entries.firstOrNull { it.name == name }
        }
        pendingFrequencyName = null
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            runCatching { AutoBackupWriter.persistFolderAccess(context, uri) }
            val frequency = chosenFrequency ?: prefs.autoBackupFrequency
            repo.prefs.setAutoBackupFolder(uri.toString())
            repo.prefs.setAutoBackupFrequency(frequency)
            AutoBackupWorker.schedule(context, frequency, uri.toString())
        }
    }

    Column {
        Column(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text("Frequency", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            SegmentedSelector(
                options = BackupFrequency.entries,
                selected = prefs.autoBackupFrequency,
                label = { it.label },
                onSelect = { f ->
                    if (f != BackupFrequency.OFF && !hasFolder) {
                        pendingFrequencyName = f.name
                        folderPicker.launch(null)
                    } else {
                        scope.launch {
                            repo.prefs.setAutoBackupFrequency(f)
                            AutoBackupWorker.schedule(context, f, prefs.autoBackupFolderUri)
                        }
                    }
                }
            )
        }
        HorizontalDivider(color = ext.cardBorder.copy(alpha = 0.5f))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { folderPicker.launch(prefs.autoBackupFolderUri.takeIf { it.isNotBlank() }?.let(Uri::parse)) }
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Rounded.Folder, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text("Backup folder", style = MaterialTheme.typography.bodyLarge)
                Text(
                    if (hasFolder) AutoBackupWriter.describeFolder(prefs.autoBackupFolderUri) else "Not set. Tap to choose a folder",
                    style = MaterialTheme.typography.bodySmall,
                    color = ext.textMuted
                )
            }
            Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = ext.textMuted)
        }
        HorizontalDivider(color = ext.cardBorder.copy(alpha = 0.5f))

        Column(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text("Keep newest", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            SegmentedSelector(
                options = KEEP_OPTIONS,
                selected = KEEP_OPTIONS.firstOrNull { it == prefs.autoBackupKeepCount } ?: 10,
                label = { "$it backups" },
                onSelect = { n -> scope.launch { repo.prefs.setAutoBackupKeepCount(n) } },
                compact = true
            )
        }
        HorizontalDivider(color = ext.cardBorder.copy(alpha = 0.5f))

        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val error = prefs.lastAutoBackupError
            Icon(
                imageVector = if (error != null) Icons.Rounded.ErrorOutline else Icons.Rounded.CheckCircle,
                contentDescription = null,
                tint = when {
                    error != null -> ext.loss
                    prefs.lastAutoBackupMillis > 0L -> ext.gain
                    else -> ext.textMuted
                },
                modifier = Modifier.size(18.dp)
            )
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    "Last backup: ${NumberFormatter.formatRelativeTime(prefs.lastAutoBackupMillis)}",
                    style = MaterialTheme.typography.bodyMedium
                )
                Text(
                    error ?: "Restore in CSV & Backup",
                    style = MaterialTheme.typography.bodySmall,
                    color = if (error != null) ext.loss else ext.textMuted
                )
            }
            Spacer(Modifier.width(8.dp))
            OutlinedButton(
                enabled = hasFolder && !running,
                onClick = {
                    running = true
                    scope.launch {
                        AutoBackupWriter.backUpNow(context, repo, repo.prefs)
                        running = false
                    }
                }
            ) {
                if (running) {
                    CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                } else {
                    Icon(Icons.Rounded.Backup, contentDescription = null, modifier = Modifier.size(16.dp))
                }
                Spacer(Modifier.width(6.dp))
                Text("Back up now")
            }
        }
    }
}
