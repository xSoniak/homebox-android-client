package pl.homebox.client.ui.login

import pl.homebox.client.util.str
import pl.homebox.client.R
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import pl.homebox.client.data.local.SettingsRepository
import pl.homebox.client.data.remote.ServerUrls
import pl.homebox.client.data.repository.ServerRepository
import pl.homebox.client.data.repository.SessionManager
import pl.homebox.client.data.repository.SessionState
import pl.homebox.client.util.isUnauthorized
import pl.homebox.client.util.toUserMessage
import javax.inject.Inject

/** Wynik testu połączenia dla jednego adresu. */
sealed interface TestResult {
    data object Running : TestResult
    data class Ok(val text: String) : TestResult
    data class Failed(val text: String) : TestResult
}

data class LoginUiState(
    val primaryUrl: String = "",
    val secondaryUrl: String = "",
    val username: String = "",
    val password: String = "",
    val rememberPassword: Boolean = true,
    val isLoading: Boolean = false,
    val error: String? = null,
    val info: String? = null,
    val primaryTest: TestResult? = null,
    val secondaryTest: TestResult? = null,
) {
    val insecureWarning: Boolean
        get() = listOf(primaryUrl, secondaryUrl).any { raw ->
            ServerUrls.normalize(raw)?.let(ServerUrls::isInsecurePublic) == true
        }
    val canSubmit: Boolean
        get() = !isLoading && primaryUrl.isNotBlank() && username.isNotBlank() && password.isNotEmpty()
}

@HiltViewModel
class LoginViewModel @Inject constructor(
    private val serverRepository: ServerRepository,
    private val sessionManager: SessionManager,
    private val settings: SettingsRepository,
) : ViewModel() {

    private val _state = MutableStateFlow(LoginUiState())
    val state: StateFlow<LoginUiState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            val config = serverRepository.currentConfig()
            val sessionMessage = (sessionManager.state.value as? SessionState.LoggedOut)?.message
            _state.update {
                it.copy(
                    primaryUrl = config.primaryUrl.orEmpty(),
                    secondaryUrl = config.secondaryUrl.orEmpty(),
                    username = settings.lastUsername.first().orEmpty(),
                    rememberPassword = settings.rememberPassword.first(),
                    info = sessionMessage,
                )
            }
        }
        // Ten ViewModel żyje tyle co aktywność – po wylogowaniu/wygaśnięciu sesji
        // pokaż aktualny komunikat i wyczyść hasło.
        viewModelScope.launch {
            sessionManager.state.collect { session ->
                if (session is SessionState.LoggedOut) {
                    _state.update { it.copy(info = session.message, password = "", isLoading = false) }
                }
            }
        }
    }

    fun onPrimaryUrlChange(v: String) = _state.update { it.copy(primaryUrl = v, primaryTest = null, error = null) }
    fun onSecondaryUrlChange(v: String) = _state.update { it.copy(secondaryUrl = v, secondaryTest = null, error = null) }
    fun onUsernameChange(v: String) = _state.update { it.copy(username = v, error = null) }
    fun onPasswordChange(v: String) = _state.update { it.copy(password = v, error = null) }
    fun onRememberChange(v: Boolean) = _state.update { it.copy(rememberPassword = v) }

    fun testConnections() {
        val s = _state.value
        test(s.primaryUrl, primary = true)
        if (s.secondaryUrl.isNotBlank()) test(s.secondaryUrl, primary = false)
    }

    private fun test(url: String, primary: Boolean) {
        if (url.isBlank()) return
        setTest(primary, TestResult.Running)
        viewModelScope.launch {
            val result = runCatching { serverRepository.testConnection(url) }.fold(
                onSuccess = { TestResult.Ok(str(R.string.login_test_ok, "${it.title} ${it.version.orEmpty()}".trim())) },
                onFailure = { TestResult.Failed(it.toUserMessage()) },
            )
            setTest(primary, result)
        }
    }

    private fun setTest(primary: Boolean, result: TestResult) = _state.update {
        if (primary) it.copy(primaryTest = result) else it.copy(secondaryTest = result)
    }

    fun login() {
        val s = _state.value
        if (!s.canSubmit) return
        _state.update { it.copy(isLoading = true, error = null, info = null) }
        viewModelScope.launch {
            try {
                serverRepository.saveServerUrls(s.primaryUrl, s.secondaryUrl)
                sessionManager.login(s.username, s.password, s.rememberPassword)
                // Po udanym logowaniu SessionManager zmienia stan na LoggedIn,
                // a MainActivity sama przełącza ekran.
                _state.update { it.copy(isLoading = false, password = "") }
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                val message = if (e.isUnauthorized()) str(R.string.login_bad_credentials) else e.toUserMessage()
                _state.update { it.copy(isLoading = false, error = message) }
            }
        }
    }
}
