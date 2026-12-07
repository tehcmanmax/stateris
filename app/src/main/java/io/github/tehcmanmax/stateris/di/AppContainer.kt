package io.github.tehcmanmax.stateris.di

import android.content.Context
import io.github.tehcmanmax.stateris.data.local.StaterisDatabase
import io.github.tehcmanmax.stateris.data.preferences.UserPreferencesRepository
import io.github.tehcmanmax.stateris.data.remote.HttpHelper
import io.github.tehcmanmax.stateris.data.remote.MarketDataService
import io.github.tehcmanmax.stateris.data.remote.WalletSyncService
import io.github.tehcmanmax.stateris.data.repository.StaterisRepository

class AppContainer(context: Context) {
    val appContext: Context = context.applicationContext
    val database: StaterisDatabase = StaterisDatabase.build(appContext)
    val preferences: UserPreferencesRepository = UserPreferencesRepository(appContext)
    val httpHelper: HttpHelper = HttpHelper(appContext)
    val marketDataService: MarketDataService = MarketDataService(httpHelper)
    val walletSyncService: WalletSyncService = WalletSyncService(httpHelper)
    val repository: StaterisRepository = StaterisRepository(
        db = database,
        prefs = preferences,
        marketService = marketDataService,
        walletService = walletSyncService
    )
}
