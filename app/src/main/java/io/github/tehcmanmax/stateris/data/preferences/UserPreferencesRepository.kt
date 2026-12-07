package io.github.tehcmanmax.stateris.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import io.github.tehcmanmax.stateris.domain.model.AccentPalette
import io.github.tehcmanmax.stateris.domain.model.AppThemeMode
import io.github.tehcmanmax.stateris.domain.model.BackupFrequency
import io.github.tehcmanmax.stateris.domain.model.CostBasisMethod
import io.github.tehcmanmax.stateris.domain.model.DarkStyle
import io.github.tehcmanmax.stateris.domain.model.DisplayCurrency
import io.github.tehcmanmax.stateris.domain.model.SyncInterval
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "stateris_prefs")

data class UserPreferences(
    val selectedPortfolioId: Long = 0L, // 0L = All Portfolios combined
    val displayCurrency: DisplayCurrency = DisplayCurrency.USD,
    val costBasisMethod: CostBasisMethod = CostBasisMethod.WAC,
    val themeMode: AppThemeMode = AppThemeMode.DARK,
    val oledPureBlack: Boolean = false,
    val accentPalette: AccentPalette = AccentPalette.COBALT,
    val darkStyle: DarkStyle = DarkStyle.GRAPHITE,
    val discreetMode: Boolean = false,
    val screenshotProtection: Boolean = false,
    val biometricLockEnabled: Boolean = false,
    val syncInterval: SyncInterval = SyncInterval.MIN_30,
    val syncWifiOnly: Boolean = false,
    val dustFilterUsd: Double = 0.50,
    val showZeroBalances: Boolean = false,
    val hideSpamTokens: Boolean = true,
    val coinGeckoApiKey: String = "",
    val etherscanApiKey: String = "",
    val customSolanaRpcUrl: String = "",
    val customProxyBaseUrl: String = "",
    val hasCompletedOnboarding: Boolean = false,
    val autoBackupFrequency: BackupFrequency = BackupFrequency.OFF,
    /** Persisted SAF tree URI of the folder automatic backups are written to. */
    val autoBackupFolderUri: String = "",
    val autoBackupKeepCount: Int = 10,
    val lastAutoBackupMillis: Long = 0L,
    /** Null after a successful backup, otherwise the last error. */
    val lastAutoBackupError: String? = null
)

class UserPreferencesRepository(private val context: Context) {

    private object Keys {
        val SELECTED_PORTFOLIO_ID = longPreferencesKey("selected_portfolio_id")
        val DISPLAY_CURRENCY = stringPreferencesKey("display_currency")
        val COST_BASIS = stringPreferencesKey("cost_basis")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val OLED_BLACK = booleanPreferencesKey("oled_black")
        val ACCENT_PALETTE = stringPreferencesKey("accent_palette")
        val DARK_STYLE = stringPreferencesKey("dark_style")
        val DISCREET_MODE = booleanPreferencesKey("discreet_mode")
        val SCREENSHOT_PROTECTION = booleanPreferencesKey("screenshot_protection")
        val BIOMETRIC_LOCK = booleanPreferencesKey("biometric_lock")
        val SYNC_INTERVAL = stringPreferencesKey("sync_interval")
        val SYNC_WIFI_ONLY = booleanPreferencesKey("sync_wifi_only")
        val DUST_FILTER_USD = doublePreferencesKey("dust_filter_usd")
        val SHOW_ZERO_BALANCES = booleanPreferencesKey("show_zero_balances")
        val HIDE_SPAM_TOKENS = booleanPreferencesKey("hide_spam_tokens")
        val COINGECKO_API_KEY = stringPreferencesKey("coingecko_api_key")
        val ETHERSCAN_API_KEY = stringPreferencesKey("etherscan_api_key")
        val CUSTOM_SOLANA_RPC = stringPreferencesKey("custom_solana_rpc")
        val CUSTOM_PROXY_URL = stringPreferencesKey("custom_proxy_url")
        val ONBOARDING_DONE = booleanPreferencesKey("onboarding_done")
        val AUTO_BACKUP_FREQUENCY = stringPreferencesKey("auto_backup_frequency")
        val AUTO_BACKUP_FOLDER = stringPreferencesKey("auto_backup_folder")
        val AUTO_BACKUP_KEEP = intPreferencesKey("auto_backup_keep")
        val LAST_AUTO_BACKUP = longPreferencesKey("last_auto_backup")
        val LAST_AUTO_BACKUP_ERROR = stringPreferencesKey("last_auto_backup_error")
    }

    val preferences: Flow<UserPreferences> = context.dataStore.data.map { p ->
        UserPreferences(
            selectedPortfolioId = p[Keys.SELECTED_PORTFOLIO_ID] ?: 0L,
            displayCurrency = DisplayCurrency.fromCode(p[Keys.DISPLAY_CURRENCY] ?: "USD"),
            costBasisMethod = p[Keys.COST_BASIS]?.let { name ->
                CostBasisMethod.entries.firstOrNull { it.name == name }
            } ?: CostBasisMethod.WAC,
            themeMode = p[Keys.THEME_MODE]?.let { name ->
                AppThemeMode.entries.firstOrNull { it.name == name }
            } ?: AppThemeMode.DARK,
            oledPureBlack = p[Keys.OLED_BLACK] ?: false,
            accentPalette = p[Keys.ACCENT_PALETTE]?.let { name ->
                AccentPalette.entries.firstOrNull { it.name == name }
            } ?: AccentPalette.COBALT,
            // Installs from before dark styles existed only had the pure-black switch.
            darkStyle = p[Keys.DARK_STYLE]?.let { name ->
                DarkStyle.entries.firstOrNull { it.name == name }
            } ?: if (p[Keys.OLED_BLACK] == true) DarkStyle.OLED else DarkStyle.GRAPHITE,
            discreetMode = p[Keys.DISCREET_MODE] ?: false,
            screenshotProtection = p[Keys.SCREENSHOT_PROTECTION] ?: false,
            biometricLockEnabled = p[Keys.BIOMETRIC_LOCK] ?: false,
            syncInterval = p[Keys.SYNC_INTERVAL]?.let { name ->
                SyncInterval.entries.firstOrNull { it.name == name }
            } ?: SyncInterval.MIN_30,
            syncWifiOnly = p[Keys.SYNC_WIFI_ONLY] ?: false,
            dustFilterUsd = p[Keys.DUST_FILTER_USD] ?: 0.50,
            showZeroBalances = p[Keys.SHOW_ZERO_BALANCES] ?: false,
            hideSpamTokens = p[Keys.HIDE_SPAM_TOKENS] ?: true,
            coinGeckoApiKey = p[Keys.COINGECKO_API_KEY] ?: "",
            etherscanApiKey = p[Keys.ETHERSCAN_API_KEY] ?: "",
            customSolanaRpcUrl = p[Keys.CUSTOM_SOLANA_RPC] ?: "",
            customProxyBaseUrl = p[Keys.CUSTOM_PROXY_URL] ?: "",
            hasCompletedOnboarding = p[Keys.ONBOARDING_DONE] ?: false,
            autoBackupFrequency = p[Keys.AUTO_BACKUP_FREQUENCY]?.let { name ->
                BackupFrequency.entries.firstOrNull { it.name == name }
            } ?: BackupFrequency.OFF,
            autoBackupFolderUri = p[Keys.AUTO_BACKUP_FOLDER] ?: "",
            autoBackupKeepCount = p[Keys.AUTO_BACKUP_KEEP] ?: 10,
            lastAutoBackupMillis = p[Keys.LAST_AUTO_BACKUP] ?: 0L,
            lastAutoBackupError = p[Keys.LAST_AUTO_BACKUP_ERROR]
        )
    }

    suspend fun current(): UserPreferences = preferences.first()

    suspend fun setSelectedPortfolio(id: Long) = edit { it[Keys.SELECTED_PORTFOLIO_ID] = id }
    suspend fun setDisplayCurrency(c: DisplayCurrency) = edit { it[Keys.DISPLAY_CURRENCY] = c.code }
    suspend fun setCostBasisMethod(m: CostBasisMethod) = edit { it[Keys.COST_BASIS] = m.name }
    suspend fun setThemeMode(m: AppThemeMode) = edit { it[Keys.THEME_MODE] = m.name }
    suspend fun setOledPureBlack(v: Boolean) = edit { it[Keys.OLED_BLACK] = v }
    suspend fun setAccentPalette(p: AccentPalette) = edit { it[Keys.ACCENT_PALETTE] = p.name }
    suspend fun setDarkStyle(style: DarkStyle) = edit {
        it[Keys.DARK_STYLE] = style.name
        it[Keys.OLED_BLACK] = style == DarkStyle.OLED
    }
    suspend fun setDiscreetMode(v: Boolean) = edit { it[Keys.DISCREET_MODE] = v }
    suspend fun toggleDiscreetMode() = edit { it[Keys.DISCREET_MODE] = !(it[Keys.DISCREET_MODE] ?: false) }
    suspend fun setScreenshotProtection(v: Boolean) = edit { it[Keys.SCREENSHOT_PROTECTION] = v }
    suspend fun setBiometricLock(v: Boolean) = edit { it[Keys.BIOMETRIC_LOCK] = v }
    suspend fun setSyncInterval(interval: SyncInterval) = edit { it[Keys.SYNC_INTERVAL] = interval.name }
    suspend fun setSyncWifiOnly(v: Boolean) = edit { it[Keys.SYNC_WIFI_ONLY] = v }
    suspend fun setDustFilterUsd(v: Double) = edit { it[Keys.DUST_FILTER_USD] = v.coerceAtLeast(0.0) }
    suspend fun setShowZeroBalances(v: Boolean) = edit { it[Keys.SHOW_ZERO_BALANCES] = v }
    suspend fun setHideSpamTokens(v: Boolean) = edit { it[Keys.HIDE_SPAM_TOKENS] = v }
    suspend fun setCoinGeckoApiKey(v: String) = edit { it[Keys.COINGECKO_API_KEY] = v.trim() }
    suspend fun setEtherscanApiKey(v: String) = edit { it[Keys.ETHERSCAN_API_KEY] = v.trim() }
    suspend fun setCustomSolanaRpcUrl(v: String) = edit { it[Keys.CUSTOM_SOLANA_RPC] = v.trim() }
    suspend fun setCustomProxyBaseUrl(v: String) = edit { it[Keys.CUSTOM_PROXY_URL] = v.trim().trimEnd('/') }
    suspend fun setOnboardingComplete(v: Boolean) = edit { it[Keys.ONBOARDING_DONE] = v }
    suspend fun setAutoBackupFrequency(f: BackupFrequency) = edit { it[Keys.AUTO_BACKUP_FREQUENCY] = f.name }
    suspend fun setAutoBackupFolder(uri: String) = edit { it[Keys.AUTO_BACKUP_FOLDER] = uri }
    suspend fun setAutoBackupKeepCount(n: Int) = edit { it[Keys.AUTO_BACKUP_KEEP] = n.coerceIn(1, 100) }
    suspend fun recordAutoBackup(atMillis: Long, error: String?) = edit {
        if (error == null) {
            it[Keys.LAST_AUTO_BACKUP] = atMillis
            it.remove(Keys.LAST_AUTO_BACKUP_ERROR)
        } else {
            it[Keys.LAST_AUTO_BACKUP_ERROR] = error
        }
    }

    private suspend fun edit(block: (androidx.datastore.preferences.core.MutablePreferences) -> Unit) {
        context.dataStore.edit(block)
    }
}
