package io.github.tehcmanmax.stateris.data.backup

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import io.github.tehcmanmax.stateris.data.preferences.UserPreferencesRepository
import io.github.tehcmanmax.stateris.data.repository.StaterisRepository
import io.github.tehcmanmax.stateris.domain.model.BackupIntegrity
import io.github.tehcmanmax.stateris.domain.model.BackupPayload
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

/**
 * Writes the full JSON backup into a folder the user picked (Storage Access Framework tree URI)
 * and keeps only the newest [UserPreferences.autoBackupKeepCount] automatic backups there.
 * Files written by the manual "Export backup" button are never touched.
 */
object AutoBackupWriter {

    const val FILE_PREFIX = "stateris-auto-backup-"
    private const val MIME_JSON = "application/json"
    private val stamp = DateTimeFormatter.ofPattern("yyyy-MM-dd_HHmmss")
    private val backupJson = Json { ignoreUnknownKeys = true }

    /** Flags to request from the folder picker and to persist. */
    const val TREE_PERMISSION_FLAGS =
        Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION

    /** Keeps access to a picked folder across reboots. Call right after the picker returns. */
    fun persistFolderAccess(context: Context, treeUri: Uri) {
        context.contentResolver.takePersistableUriPermission(treeUri, TREE_PERMISSION_FLAGS)
    }

    fun hasFolderAccess(context: Context, treeUri: String): Boolean {
        if (treeUri.isBlank()) return false
        return context.contentResolver.persistedUriPermissions.any {
            it.uri.toString() == treeUri && it.isWritePermission
        }
    }

    /** Human-readable folder name, e.g. "Documents/Stateris" for primary:Documents/Stateris. */
    fun describeFolder(treeUri: String): String = runCatching {
        val docId = DocumentsContract.getTreeDocumentId(Uri.parse(treeUri))
        val path = docId.substringAfter(':', docId).trim('/')
        val volume = docId.substringBefore(':', "")
        when {
            path.isNotEmpty() -> path
            volume == "primary" -> "Internal storage"
            else -> volume.ifEmpty { "Selected folder" }
        }
    }.getOrDefault("Selected folder")

    /**
     * Writes one backup now and prunes old ones. Records the outcome in preferences either way.
     * @return the file name written.
     */
    suspend fun backUpNow(
        context: Context,
        repo: StaterisRepository,
        prefs: UserPreferencesRepository
    ): Result<String> = withContext(Dispatchers.IO) {
        val p = prefs.current()
        val result = runCatching {
            check(hasFolderAccess(context, p.autoBackupFolderUri)) {
                "No access to the backup folder. Choose the folder again in Settings."
            }
            val treeUri = Uri.parse(p.autoBackupFolderUri)
            val json = repo.exportFullJsonBackup()
            validateBackupJson(json)
            val name = "$FILE_PREFIX${LocalDateTime.now().format(stamp)}.json"
            writeFile(context, treeUri, name, json)
            prune(context, treeUri, p.autoBackupKeepCount)
            name
        }
        prefs.recordAutoBackup(
            atMillis = System.currentTimeMillis(),
            error = result.exceptionOrNull()?.let { it.message ?: it.javaClass.simpleName }
        )
        result
    }

    private fun parentDocument(treeUri: Uri): Uri =
        DocumentsContract.buildDocumentUriUsingTree(treeUri, DocumentsContract.getTreeDocumentId(treeUri))

    private fun validateBackupJson(content: String) {
        check(content.isNotBlank()) { "Backup JSON is empty." }
        val payload = backupJson.decodeFromString(BackupPayload.serializer(), content)
        BackupIntegrity.verify(payload)
    }

    private fun writeFile(context: Context, treeUri: Uri, name: String, content: String) {
        validateBackupJson(content)
        val resolver = context.contentResolver
        val doc = DocumentsContract.createDocument(resolver, parentDocument(treeUri), MIME_JSON, name)
            ?: error("Could not create $name in the backup folder.")
        try {
            val bytes = content.toByteArray(Charsets.UTF_8)
            resolver.openOutputStream(doc, "wt")?.use { out ->
                out.write(bytes)
                out.flush()
            } ?: error("Could not open $name for writing.")
            val written = resolver.openInputStream(doc)?.use { it.readBytes().toString(Charsets.UTF_8) }
                ?: error("Could not verify $name after writing.")
            validateBackupJson(written)
        } catch (t: Throwable) {
            // Don't leave an empty or partial file behind that pruning would count as a backup.
            runCatching { DocumentsContract.deleteDocument(resolver, doc) }
            throw t
        }
    }

    /** Deletes automatic backups beyond the newest [keep]. Names sort chronologically. */
    private fun prune(context: Context, treeUri: Uri, keep: Int) {
        val resolver = context.contentResolver
        val children = DocumentsContract.buildChildDocumentsUriUsingTree(
            treeUri, DocumentsContract.getTreeDocumentId(treeUri)
        )
        val backups = mutableListOf<Pair<String, String>>() // documentId to displayName
        resolver.query(
            children,
            arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID, DocumentsContract.Document.COLUMN_DISPLAY_NAME),
            null, null, null
        )?.use { c ->
            while (c.moveToNext()) {
                val id = c.getString(0) ?: continue
                val displayName = c.getString(1) ?: continue
                if (displayName.startsWith(FILE_PREFIX) && displayName.endsWith(".json")) {
                    backups += id to displayName
                }
            }
        }
        backups.sortedByDescending { it.second }.drop(keep.coerceAtLeast(1)).forEach { (id, _) ->
            runCatching {
                DocumentsContract.deleteDocument(resolver, DocumentsContract.buildDocumentUriUsingTree(treeUri, id))
            }
        }
    }
}
