// SPDX-FileCopyrightText: 2026 HomeBox Android Client contributors
// SPDX-License-Identifier: AGPL-3.0-or-later

package pl.homebox.client.ui.settings

import pl.homebox.client.util.AppLanguage
import pl.homebox.client.util.str
import pl.homebox.client.R
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import pl.homebox.client.data.local.AppearanceSettings
import pl.homebox.client.data.local.SettingsRepository
import pl.homebox.client.data.local.ThemeMode
import pl.homebox.client.data.offline.DownloadProgress
import pl.homebox.client.data.offline.OfflineStats
import pl.homebox.client.data.offline.SyncManager
import pl.homebox.client.data.remote.ServerSlot
import pl.homebox.client.data.remote.ServerUrls
import pl.homebox.client.data.repository.ServerRepository
import pl.homebox.client.data.repository.SessionManager
import pl.homebox.client.data.repository.SessionState
import pl.homebox.client.ui.login.TestResult
import pl.homebox.client.util.toUserMessage
import javax.inject.Inject

data class ServerEditState(
    val primary: String = "",
    val secondary: String = "",
    val primaryTest: TestResult? = null,
    val secondaryTest: TestResult? = null,
    val saveMessage: String? = null,
    val saveError: String? = null,
    val dirty: Boolean = false,
) {
    val insecureWarning: Boolean
        get() = listOf(primary, secondary).any { raw ->
            ServerUrls.normalize(raw)?.let(ServerUrls::isInsecurePublic) == true
        }
}

data class ActiveServerInfo(val slot: ServerSlot, val url: String?)

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val serverRepository: ServerRepository,
    private val sessionManager: SessionManager,
    private val settings: SettingsRepository,
    private val sync: SyncManager,
) : ViewModel() {

    /** Stan kopii offline: ile obiektów, ile pełnych szczegółów, kiedy ostatnio. */
    val offlineStats: StateFlow<OfflineStats?> =
        sync.stats.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val download: StateFlow<DownloadProgress?> = sync.download

    /** Liczba zmian czekających na wysłanie (ostrzeżenie przy wylogowaniu). */
    val pendingCount: StateFlow<Int> = sync.queue.map { it.size }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    private val _downloadMessage = MutableStateFlow<String?>(null)
    val downloadMessage: StateFlow<String?> = _downloadMessage.asStateFlow()

    fun downloadAll() {
        if (sync.download.value != null) return
        _downloadMessage.value = null
        viewModelScope.launch {
            _downloadMessage.value = sync.downloadAll().fold(
                onSuccess = { str(R.string.settings_download_done) },
                onFailure = { str(R.string.common_failed, it.toUserMessage()) },
            )
        }
    }

    private val _server = MutableStateFlow(ServerEditState())
    val server: StateFlow<ServerEditState> = _server.asStateFlow()

    val appearance: StateFlow<AppearanceSettings> =
        settings.appearance.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AppearanceSettings())

    val compressPhotos: StateFlow<Boolean> =
        settings.compressPhotos.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), true)

    fun setCompressPhotos(enabled: Boolean) = viewModelScope.launch { settings.setCompressPhotos(enabled) }

    val backgroundSync: StateFlow<Boolean> =
        settings.backgroundSync.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), true)

    fun setBackgroundSync(enabled: Boolean) = viewModelScope.launch { settings.setBackgroundSync(enabled) }

    val showValueSummary: StateFlow<Boolean> =
        settings.showValueSummary.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    fun setShowValueSummary(enabled: Boolean) = viewModelScope.launch { settings.setShowValueSummary(enabled) }

    val showMaintenance: StateFlow<Boolean> =
        settings.showMaintenance.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), true)

    fun setShowMaintenance(enabled: Boolean) = viewModelScope.launch { settings.setShowMaintenance(enabled) }

    val rememberPassword: StateFlow<Boolean> =
        settings.rememberPassword.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), true)

    val username: StateFlow<String?> = combine(sessionManager.state, settings.lastUsername) { s, last ->
        (s as? SessionState.LoggedIn)?.username ?: last
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** Zalogowano kluczem API – nie ma hasła do zapamiętania. */
    val apiKeySession: StateFlow<Boolean> = sessionManager.state
        .map { (it as? SessionState.LoggedIn)?.apiKey == true }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    val activeServer: StateFlow<ActiveServerInfo?> = combine(serverRepository.activeSlot, serverRepository.serverConfig) { slot, _ ->
        ActiveServerInfo(slot, serverRepository.activeUrl(slot))
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val _serverVersion = MutableStateFlow<String?>(null)
    val serverVersion: StateFlow<String?> = _serverVersion.asStateFlow()

    init {
        viewModelScope.launch {
            val cfg = serverRepository.currentConfig()
            _server.update { it.copy(primary = cfg.primaryUrl.orEmpty(), secondary = cfg.secondaryUrl.orEmpty()) }
            val active = serverRepository.activeUrl(serverRepository.activeSlot.value) ?: cfg.primaryUrl
            if (active != null) {
                _serverVersion.value = runCatching { serverRepository.testConnection(active).version }.getOrNull()
            }
        }
    }

    fun onPrimaryChange(v: String) = _server.update { it.copy(primary = v, primaryTest = null, dirty = true, saveMessage = null, saveError = null) }
    fun onSecondaryChange(v: String) = _server.update { it.copy(secondary = v, secondaryTest = null, dirty = true, saveMessage = null, saveError = null) }

    fun testConnections() {
        val s = _server.value
        if (s.primary.isNotBlank()) runTest(s.primary, primary = true)
        if (s.secondary.isNotBlank()) runTest(s.secondary, primary = false)
    }

    private fun runTest(url: String, primary: Boolean) {
        setTest(primary, TestResult.Running)
        viewModelScope.launch {
            val result = runCatching { serverRepository.testConnection(url) }.fold(
                onSuccess = { TestResult.Ok(str(R.string.login_test_ok, "${it.title} ${it.version.orEmpty()}".trim())) },
                onFailure = { TestResult.Failed(it.toUserMessage()) },
            )
            setTest(primary, result)
        }
    }

    private fun setTest(primary: Boolean, r: TestResult) =
        _server.update { if (primary) it.copy(primaryTest = r) else it.copy(secondaryTest = r) }

    fun saveServers() {
        val s = _server.value
        if (s.primary.isBlank()) {
            _server.update { it.copy(saveError = str(R.string.settings_primary_empty)) }
            return
        }
        viewModelScope.launch {
            try {
                serverRepository.saveServerUrls(s.primary, s.secondary)
                val cfg = serverRepository.currentConfig()
                _server.update {
                    it.copy(
                        primary = cfg.primaryUrl.orEmpty(),
                        secondary = cfg.secondaryUrl.orEmpty(),
                        dirty = false,
                        saveMessage = str(R.string.settings_saved_urls),
                        saveError = null,
                    )
                }
            } catch (e: Exception) {
                _server.update { it.copy(saveError = e.toUserMessage(), saveMessage = null) }
            }
        }
    }

    private val _language = MutableStateFlow(AppLanguage.current())
    /** Język aplikacji: systemowy (domyślnie), polski albo angielski. */
    val language: StateFlow<AppLanguage> = _language.asStateFlow()

    /** Zmienia język – ekran przerysuje się od razu w nowym języku. */
    fun setLanguage(language: AppLanguage) {
        _language.value = language
        AppLanguage.apply(language)
    }

    fun setThemeMode(mode: ThemeMode) = viewModelScope.launch { settings.setThemeMode(mode) }
    fun setDynamicColor(enabled: Boolean) = viewModelScope.launch { settings.setDynamicColor(enabled) }
    fun setRememberPassword(enabled: Boolean) = viewModelScope.launch { sessionManager.setRememberPassword(enabled) }
    fun logout() = viewModelScope.launch { sessionManager.logout() }
}
