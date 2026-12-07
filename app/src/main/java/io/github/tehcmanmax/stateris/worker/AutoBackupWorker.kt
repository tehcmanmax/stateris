package io.github.tehcmanmax.stateris.worker

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import io.github.tehcmanmax.stateris.StaterisApplication
import io.github.tehcmanmax.stateris.data.backup.AutoBackupWriter
import io.github.tehcmanmax.stateris.domain.model.BackupFrequency
import java.util.concurrent.TimeUnit

/** Periodically writes the full JSON backup to the folder chosen in Settings. Works offline. */
class AutoBackupWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext as? StaterisApplication ?: return Result.failure()
        val prefs = app.container.preferences
        val p = prefs.current()
        if (p.autoBackupFrequency == BackupFrequency.OFF || p.autoBackupFolderUri.isBlank()) return Result.success()
        // A lost folder permission will not fix itself; the error is shown in Settings instead of retrying.
        if (!AutoBackupWriter.hasFolderAccess(applicationContext, p.autoBackupFolderUri)) {
            prefs.recordAutoBackup(System.currentTimeMillis(), "No access to the backup folder. Choose the folder again in Settings.")
            return Result.failure()
        }
        return AutoBackupWriter.backUpNow(applicationContext, app.container.repository, prefs)
            .fold(onSuccess = { Result.success() }, onFailure = { if (runAttemptCount < 3) Result.retry() else Result.failure() })
    }

    companion object {
        private const val WORK_NAME = "stateris_periodic_auto_backup"

        fun schedule(context: Context, frequency: BackupFrequency, folderUri: String) {
            val wm = WorkManager.getInstance(context)
            if (frequency == BackupFrequency.OFF || folderUri.isBlank()) {
                wm.cancelUniqueWork(WORK_NAME)
                return
            }
            val request = PeriodicWorkRequestBuilder<AutoBackupWorker>(frequency.days, TimeUnit.DAYS)
                .setConstraints(
                    Constraints.Builder()
                        .setRequiresBatteryNotLow(true)
                        .setRequiresStorageNotLow(true)
                        .build()
                )
                .build()
            wm.enqueueUniquePeriodicWork(WORK_NAME, ExistingPeriodicWorkPolicy.UPDATE, request)
        }
    }
}
