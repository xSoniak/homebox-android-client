// SPDX-FileCopyrightText: 2026 HomeBox Android Client contributors
// SPDX-License-Identifier: AGPL-3.0-or-later

package pl.homebox.client

import android.graphics.Color
import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.AndroidEntryPoint
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import pl.homebox.client.data.local.AppearanceSettings
import pl.homebox.client.data.local.SettingsRepository
import pl.homebox.client.data.repository.SessionManager
import pl.homebox.client.data.repository.SessionState
import pl.homebox.client.ui.login.LoginScreen
import pl.homebox.client.ui.navigation.MainScaffold
import pl.homebox.client.ui.theme.HomeBoxTheme
import pl.homebox.client.ui.theme.isAppInDarkTheme
import pl.homebox.client.util.Texts
import javax.inject.Inject

@HiltViewModel
class AppViewModel @Inject constructor(
    sessionManager: SessionManager,
    settings: SettingsRepository,
) : ViewModel() {
    val session: StateFlow<SessionState> = sessionManager.state
    val appearance: StateFlow<AppearanceSettings> =
        settings.appearance.stateIn(viewModelScope, SharingStarted.Eagerly, AppearanceSettings())
}

/**
 * Jedyna aktywność aplikacji – pokazuje logowanie albo główny ekran.
 * AppCompatActivity: dzięki niej wybrany w ustawieniach język działa też na Androidzie < 13.
 */
@AndroidEntryPoint
class MainActivity : AppCompatActivity() {

    private val viewModel: AppViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        val splash = installSplashScreen()
        super.onCreate(savedInstanceState)
        // Język aplikacji mógł się zmienić (w aplikacji albo w ustawieniach systemu).
        Texts.refresh()
        // Ekran startowy znika, gdy wiadomo, czy użytkownik jest zalogowany.
        splash.setKeepOnScreenCondition { viewModel.session.value is SessionState.Loading }
        enableEdgeToEdge()

        setContent {
            val appearance by viewModel.appearance.collectAsStateWithLifecycle()
            val session by viewModel.session.collectAsStateWithLifecycle()
            val darkTheme = isAppInDarkTheme(appearance.themeMode)

            // Kolor ikon paska stanu zgodny z motywem aplikacji (nie tylko systemu).
            DisposableEffect(darkTheme) {
                enableEdgeToEdge(
                    statusBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT) { darkTheme },
                    navigationBarStyle = SystemBarStyle.auto(LIGHT_SCRIM, DARK_SCRIM) { darkTheme },
                )
                onDispose {}
            }

            HomeBoxTheme(darkTheme = darkTheme, dynamicColor = appearance.dynamicColor) {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    Crossfade(targetState = session.screenKey(), label = "session") { key ->
                        when (key) {
                            ScreenKey.LOADING -> Unit
                            ScreenKey.LOGIN -> LoginScreen()
                            ScreenKey.MAIN -> MainScaffold()
                        }
                    }
                }
            }
        }
    }

    private enum class ScreenKey { LOADING, LOGIN, MAIN }

    private fun SessionState.screenKey() = when (this) {
        SessionState.Loading -> ScreenKey.LOADING
        is SessionState.LoggedOut -> ScreenKey.LOGIN
        is SessionState.LoggedIn -> ScreenKey.MAIN
    }

    private companion object {
        val LIGHT_SCRIM = Color.argb(0xe6, 0xFF, 0xFF, 0xFF)
        val DARK_SCRIM = Color.argb(0x80, 0x1b, 0x1b, 0x1b)
    }
}
