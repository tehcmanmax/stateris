package io.github.tehcmanmax.stateris

import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.view.WindowManager
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.hideFromAccessibility
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.tehcmanmax.stateris.data.preferences.UserPreferences
import io.github.tehcmanmax.stateris.domain.model.AppThemeMode
import io.github.tehcmanmax.stateris.ui.components.StaterisLogo
import io.github.tehcmanmax.stateris.ui.navigation.StaterisNavHost
import io.github.tehcmanmax.stateris.ui.theme.StaterisTheme
import io.github.tehcmanmax.stateris.ui.theme.StaterisThemeTokens

class LockStateViewModel : ViewModel() {
    var unlocked by mutableStateOf(false)
    var lockArmed by mutableStateOf(false)
    var biometricLockEnabled: Boolean = false
    var backgroundedAtMillis: Long = 0L
}

class MainActivity : FragmentActivity() {

    private val lockState: LockStateViewModel by viewModels()
    private var isAuthenticating = false

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)

        lifecycle.addObserver(
            LifecycleEventObserver { _, event ->
                when (event) {
                    Lifecycle.Event.ON_STOP -> {
                        if (!isAuthenticating && !isChangingConfigurations) {
                            lockState.backgroundedAtMillis = SystemClock.elapsedRealtime()
                        }
                    }
                    Lifecycle.Event.ON_START -> {
                        val elapsed = if (lockState.backgroundedAtMillis > 0L) {
                            SystemClock.elapsedRealtime() - lockState.backgroundedAtMillis
                        } else {
                            0L
                        }
                        lockState.backgroundedAtMillis = 0L
                        if (lockState.biometricLockEnabled && lockState.unlocked && elapsed >= RELOCK_TIMEOUT_MS && !isAuthenticating) {
                            lockState.unlocked = false
                            promptBiometric()
                        }
                    }
                    else -> Unit
                }
            }
        )

        val app = application as StaterisApplication
        val repo = app.container.repository

        setContent {
            val prefsState: UserPreferences? by repo.prefs.preferences.collectAsStateWithLifecycle(initialValue = null)
            val prefs = prefsState
            if (prefs == null) {
                StaterisTheme {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(MaterialTheme.colorScheme.background)
                    )
                }
                return@setContent
            }

            val isDark = when (prefs.themeMode) {
                AppThemeMode.DARK -> true
                AppThemeMode.LIGHT -> false
                AppThemeMode.SYSTEM -> isSystemInDarkTheme()
            }

            LaunchedEffect(isDark) {
                enableEdgeToEdge(
                    statusBarStyle = if (isDark) SystemBarStyle.dark(Color.TRANSPARENT)
                    else SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
                    navigationBarStyle = if (isDark) SystemBarStyle.dark(Color.TRANSPARENT)
                    else SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                )
            }

            LaunchedEffect(prefs.screenshotProtection, prefs.biometricLockEnabled) {
                if (prefs.screenshotProtection) {
                    window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
                } else {
                    window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    setRecentsScreenshotEnabled(!prefs.screenshotProtection && !prefs.biometricLockEnabled)
                }
            }

            LaunchedEffect(prefs.biometricLockEnabled) {
                lockState.biometricLockEnabled = prefs.biometricLockEnabled
                if (prefs.biometricLockEnabled && !lockState.lockArmed) {
                    lockState.lockArmed = true
                    lockState.unlocked = false
                    promptBiometric()
                } else if (!prefs.biometricLockEnabled) {
                    lockState.lockArmed = false
                    lockState.unlocked = true
                }
            }

            StaterisTheme(themeMode = prefs.themeMode, accent = prefs.accentPalette, darkStyle = prefs.darkStyle) {
                val isLocked = prefs.biometricLockEnabled && !lockState.unlocked
                Box(modifier = Modifier.fillMaxSize()) {
                    Box(
                        modifier = if (isLocked) {
                            Modifier
                                .fillMaxSize()
                                .clearAndSetSemantics { hideFromAccessibility() }
                                .focusProperties { canFocus = false }
                        } else {
                            Modifier.fillMaxSize()
                        }
                    ) {
                        StaterisNavHost(repo = repo)
                    }
                    if (isLocked) {
                        BackHandler(enabled = true) {}
                        LockScreen(
                            onUnlock = { promptBiometric() },
                            modifier = Modifier
                                .fillMaxSize()
                                .pointerInput(Unit) {
                                    awaitPointerEventScope {
                                        while (true) {
                                            awaitPointerEvent().changes.forEach { it.consume() }
                                        }
                                    }
                                }
                        )
                    }
                }
            }
        }
    }

    private fun promptBiometric() {
        if (isAuthenticating) return
        val authenticators = BiometricManager.Authenticators.BIOMETRIC_STRONG or
            BiometricManager.Authenticators.BIOMETRIC_WEAK or
            BiometricManager.Authenticators.DEVICE_CREDENTIAL
        val manager = BiometricManager.from(this)
        if (manager.canAuthenticate(authenticators) != BiometricManager.BIOMETRIC_SUCCESS) {
            // Device has no enrolled biometrics or lock screen PIN — do not strand user
            isAuthenticating = false
            lockState.unlocked = true
            return
        }
        isAuthenticating = true
        val prompt = BiometricPrompt(
            this,
            ContextCompat.getMainExecutor(this),
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    isAuthenticating = false
                    lockState.unlocked = true
                }

                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    isAuthenticating = false
                }
            }
        )
        val info = BiometricPrompt.PromptInfo.Builder()
            .setTitle("Unlock Stateris")
            .setSubtitle("Authenticate to view your portfolio")
            .setAllowedAuthenticators(authenticators)
            .build()
        prompt.authenticate(info)
    }

    companion object {
        private const val RELOCK_TIMEOUT_MS = 15_000L
    }
}

@Composable
private fun LockScreen(onUnlock: () -> Unit, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        StaterisLogo(size = 64.dp)
        Spacer(Modifier.height(16.dp))
        Text("Stateris is locked", style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.onBackground)
        Spacer(Modifier.height(6.dp))
        Text(
            "Verify your identity to access your holdings",
            style = MaterialTheme.typography.bodyMedium,
            color = StaterisThemeTokens.ext.textMuted
        )
        Spacer(Modifier.height(24.dp))
        Button(onClick = onUnlock, shape = RoundedCornerShape(14.dp)) {
            Icon(Icons.Rounded.Fingerprint, contentDescription = null, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
            Text("Unlock")
        }
    }
}
