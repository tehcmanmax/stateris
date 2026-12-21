package io.github.tehcmanmax.stateris

import android.app.Application
import coil3.ImageLoader
import coil3.SingletonImageLoader
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import coil3.request.crossfade
import io.github.tehcmanmax.stateris.di.AppContainer
import io.github.tehcmanmax.stateris.worker.AutoBackupWorker
import io.github.tehcmanmax.stateris.worker.NotificationHelper
import io.github.tehcmanmax.stateris.worker.WalletAndAlertSyncWorker
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class StaterisApplication : Application(), SingletonImageLoader.Factory {

    lateinit var container: AppContainer
        private set

    private val appScope = CoroutineScope(
        SupervisorJob() + Dispatchers.IO + CoroutineExceptionHandler { _, _ -> }
    )

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        NotificationHelper.createChannels(this)

        appScope.launch {
            try {
                container.repository.ensureSeeded()
                val p = container.preferences.current()
                WalletAndAlertSyncWorker.schedule(this@StaterisApplication, p.syncInterval, p.syncWifiOnly)
                AutoBackupWorker.schedule(this@StaterisApplication, p.autoBackupFrequency, p.autoBackupFolderUri)
                runCatching { container.repository.refreshMarketCatalog(force = false) }
            } catch (ce: CancellationException) {
                throw ce
            } catch (_: Exception) {
                // Prevent startup DataStore/Room errors from crashing the process
            }
        }
    }

    override fun newImageLoader(context: android.content.Context): ImageLoader =
        ImageLoader.Builder(context)
            .components {
                add(OkHttpNetworkFetcherFactory(callFactory = { container.httpHelper.client }))
            }
            .crossfade(true)
            .build()
}
