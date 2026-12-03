// SPDX-FileCopyrightText: 2026 HomeBox Android Client contributors
// SPDX-License-Identifier: AGPL-3.0-or-later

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
import pl.homebox.client.data.repository.AccountRepository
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
    /** Tryb „Załóż konto” zamiast logowania. */
    val registering: Boolean = false,
    val name: String = "",
    val repeatPassword: String = "",
    /** Kod zaproszenia albo link z kodem (opcjonalny, gdy serwer pozwala na rejestrację). */
    val inviteCode: String = "",
    /** Czy serwer pozwala zakładać konta bez zaproszenia; null – jeszcze nie sprawdzono. */
    val serverAllowsRegistration: Boolean? = null,
    /** Logowanie kluczem API zamiast e-maila i hasła. */
    val useApiKey: Boolean = false,
    val apiKey: String = "",
) {
    val emailValid: Boolean get() = EMAIL.matches(username.trim())
    val passwordTooShort: Boolean get() = password.isNotEmpty() && password.length < MIN_PASSWORD
    val passwordsDiffer: Boolean get() = repeatPassword.isNotEmpty() && repeatPassword != password
    /** Bez zaproszenia konto można założyć tylko, gdy serwer na to pozwala. */
    val inviteRequired: Boolean get() = serverAllowsRegistration == false
    val canRegister: Boolean
        get() = !isLoading && primaryUrl.isNotBlank() && name.isNotBlank() && emailValid &&
            password.length >= MIN_PASSWORD && repeatPassword == password &&
            (!inviteRequired || inviteCode.isNotBlank())

    val insecureWarning: Boolean
        get() = listOf(primaryUrl, secondaryUrl).any { raw ->
            ServerUrls.normalize(raw)?.let(ServerUrls::isInsecurePublic) == true
        }
    val canSubmit: Boolean
        get() = !isLoading && primaryUrl.isNotBlank() &&
            if (useApiKey) apiKey.isNotBlank() else username.isNotBlank() && password.isNotEmpty()

    companion object {
        /** Minimum serwera HomeBox. */
        const val MIN_PASSWORD = 6
        private val EMAIL = Regex("[^@\\s]+@[^@\\s]+\\.[^@\\s]+")
    }
}

@HiltViewModel
class LoginViewModel @Inject constructor(
    private val serverRepository: ServerRepository,
    private val sessionManager: SessionManager,
    private val settings: SettingsRepository,
    private val accounts: AccountRepository,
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
                    useApiKey = settings.lastLoginApiKey.first(),
                    info = sessionMessage,
                )
            }
        }
        // Ten ViewModel żyje tyle co aktywność – po wylogowaniu/wygaśnięciu sesji
        // pokaż aktualny komunikat i wyczyść hasło.
        viewModelScope.launch {
            sessionManager.state.collect { session ->
                if (session is SessionState.LoggedOut) {
                    _state.update { it.copy(info = session.message, password = "", apiKey = "", isLoading = false) }
                }
            }
        }
    }

    fun onPrimaryUrlChange(v: String) = _state.update {
        it.copy(primaryUrl = v, primaryTest = null, error = null, serverAllowsRegistration = null)
    }
    fun onSecondaryUrlChange(v: String) = _state.update { it.copy(secondaryUrl = v, secondaryTest = null, error = null) }
    fun onUsernameChange(v: String) = _state.update { it.copy(username = v, error = null) }
    fun onPasswordChange(v: String) = _state.update { it.copy(password = v, error = null) }
    fun onRememberChange(v: Boolean) = _state.update { it.copy(rememberPassword = v) }
    fun onApiKeyChange(v: String) = _state.update { it.copy(apiKey = v, error = null) }
    fun setUseApiKey(on: Boolean) = _state.update { it.copy(useApiKey = on, error = null) }

    fun onNameChange(v: String) = _state.update { it.copy(name = v, error = null) }
    fun onRepeatPasswordChange(v: String) = _state.update { it.copy(repeatPassword = v, error = null) }
    fun onInviteCodeChange(v: String) = _state.update { it.copy(inviteCode = v, error = null) }

    /** Przełącza między logowaniem a zakładaniem konta. */
    fun setRegistering(on: Boolean) {
        _state.update { it.copy(registering = on, error = null, info = null, repeatPassword = "") }
        if (on) checkRegistration()
    }

    /** Sprawdza na serwerze, czy można założyć konto bez zaproszenia. */
    fun checkRegistration() {
        val url = _state.value.primaryUrl
        if (url.isBlank()) return
        viewModelScope.launch {
            val allowed = runCatching { serverRepository.testConnection(url).allowRegistration }.getOrNull()
            if (_state.value.primaryUrl == url) _state.update { it.copy(serverAllowsRegistration = allowed) }
        }
    }

    /** Zakłada konto i od razu loguje (MainActivity sama przełączy ekran). */
    fun register() {
        val s = _state.value
        if (!s.canRegister) return
        _state.update { it.copy(isLoading = true, error = null, info = null) }
        viewModelScope.launch {
            try {
                accounts.register(
                    primaryUrl = s.primaryUrl,
                    secondaryUrl = s.secondaryUrl,
                    name = s.name,
                    email = s.username,
                    password = s.password,
                    code = s.inviteCode.takeIf { it.isNotBlank() },
                    rememberPassword = s.rememberPassword,
                )
                // Formularz rejestracji czyścimy – kolejna rejestracja (np. po wylogowaniu) zaczyna od zera.
                _state.update {
                    it.copy(isLoading = false, password = "", repeatPassword = "", registering = false, name = "", inviteCode = "")
                }
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                _state.update { it.copy(isLoading = false, error = e.toUserMessage()) }
            }
        }
    }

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
                if (s.useApiKey) {
                    sessionManager.loginWithApiKey(s.apiKey)
                } else {
                    sessionManager.login(s.username, s.password, s.rememberPassword)
                }
                // Po udanym logowaniu SessionManager zmienia stan na LoggedIn,
                // a MainActivity sama przełącza ekran.
                _state.update { it.copy(isLoading = false, password = "", apiKey = "") }
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                val message = when {
                    !e.isUnauthorized() -> e.toUserMessage()
                    s.useApiKey -> str(R.string.login_bad_api_key)
                    else -> str(R.string.login_bad_credentials)
                }
                _state.update { it.copy(isLoading = false, error = message) }
            }
        }
    }
}
