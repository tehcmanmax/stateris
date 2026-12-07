package io.github.tehcmanmax.stateris.worker

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import io.github.tehcmanmax.stateris.StaterisApplication
import io.github.tehcmanmax.stateris.domain.model.SyncInterval
import java.util.concurrent.TimeUnit

class WalletAndAlertSyncWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext as? StaterisApplication ?: return Result.failure()
        val repo = app.container.repository
        return try {
            repo.ensureSeeded()
            repo.refreshMarketCatalog(force = true)

            val triggeredAlerts = repo.evaluatePriceAlerts()
            triggeredAlerts.forEach { NotificationHelper.notifyPriceAlert(applicationContext, it) }

            val (_, inflows) = repo.syncAllWallets(autoOnly = true)
            inflows.forEachIndexed { idx, ev ->
                NotificationHelper.notifyInflow(applicationContext, ev, idx)
            }
            Result.success()
        } catch (_: Throwable) {
            Result.retry()
        }
    }

    companion object {
        private const val WORK_NAME = "stateris_periodic_wallet_alert_sync"

        fun schedule(context: Context, interval: SyncInterval, wifiOnly: Boolean) {
            val wm = WorkManager.getInstance(context)
            if (interval == SyncInterval.MANUAL || interval.minutes <= 0L) {
                wm.cancelUniqueWork(WORK_NAME)
                return
            }
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(if (wifiOnly) NetworkType.UNMETERED else NetworkType.CONNECTED)
                .setRequiresBatteryNotLow(true)
                .build()

            val request = PeriodicWorkRequestBuilder<WalletAndAlertSyncWorker>(
                interval.minutes.coerceAtLeast(15L),
                TimeUnit.MINUTES
            )
                .setConstraints(constraints)
                .build()

            wm.enqueueUniquePeriodicWork(
                WORK_NAME,
                ExistingPeriodicWorkPolicy.UPDATE,
                request
            )
        }
    }
}
