// SPDX-FileCopyrightText: 2026 HomeBox Android Client contributors
// SPDX-License-Identifier: AGPL-3.0-or-later

package pl.homebox.client.ui.scanner

import pl.homebox.client.util.str
import pl.homebox.client.R
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import pl.homebox.client.data.repository.AccountRepository
import pl.homebox.client.data.repository.EntityRepository
import pl.homebox.client.domain.model.ScanParser
import pl.homebox.client.domain.model.ScanTarget
import pl.homebox.client.util.toUserMessage
import javax.inject.Inject

sealed interface ScanState {
    /** Aparat szuka kodu. */
    data object Scanning : ScanState
    /** Kod rozpoznany, sprawdzamy na serwerze. */
    data class Resolving(val label: String) : ScanState
    /** Kod HomeBox, ale na serwerze nie ma takiego obiektu. */
    data class NotFound(val label: String) : ScanState
    /** Kod, który nie jest etykietą HomeBox (np. kod kreskowy produktu). */
    data class Foreign(val raw: String) : ScanState
    data class Error(val message: String) : ScanState
    /** Zeskanowano zaproszenie do kolekcji – pytamy, czy dołączyć. */
    data class Invite(val token: String) : ScanState
    /** Dołączono do kolekcji. */
    data class Joined(val name: String, val switched: Boolean) : ScanState
}

sealed interface ScanEvent {
    data class Open(val entityId: String) : ScanEvent
}

@HiltViewModel
class ScannerViewModel @Inject constructor(
    private val repository: EntityRepository,
    private val accounts: AccountRepository,
) : ViewModel() {

    private val _state = MutableStateFlow<ScanState>(ScanState.Scanning)
    val state: StateFlow<ScanState> = _state.asStateFlow()

    private val _events = Channel<ScanEvent>(Channel.BUFFERED)
    val events = _events.receiveAsFlow()

    /**
     * Ostatnio obsłużony kod jest „zablokowany”, dopóki nie zniknie z kadru. Dzięki temu
     * po powrocie „Wstecz” z otwartego przedmiotu aparat, który wciąż widzi tę samą
     * etykietę, nie otwiera jej ponownie w kółko.
     */
    private var blockedRaw: String? = null
    private var framesWithoutBlocked = 0

    /** Wywoływane dla każdej przeanalizowanej klatki – z listą kodów (także pustą). */
    fun onFrame(codes: List<String>) {
        blockedRaw?.let { blocked ->
            if (blocked in codes) {
                framesWithoutBlocked = 0
            } else if (++framesWithoutBlocked >= FRAMES_TO_UNBLOCK) {
                blockedRaw = null
            }
        }
        val raw = codes.firstOrNull { it != blockedRaw } ?: return
        if (_state.value is ScanState.Resolving) return
        blockedRaw = raw
        framesWithoutBlocked = 0
        handle(raw)
    }

    /** Ręcznie wpisany numer zasobu lub link. */
    fun onManualInput(text: String) {
        handle(text)
    }

    private fun handle(raw: String) {
        val target = ScanParser.parse(raw)
        if (target is ScanTarget.Unknown) {
            _state.value = ScanState.Foreign(target.raw)
            return
        }
        if (target is ScanTarget.Invite) {
            _state.value = ScanState.Invite(target.token)
            return
        }
        val label = when (target) {
            is ScanTarget.Asset -> "#${target.assetId}"
            is ScanTarget.Entity -> str(R.string.scanner_label_homebox)
            is ScanTarget.Unknown, is ScanTarget.Invite -> ""
        }
        _state.value = ScanState.Resolving(label)
        viewModelScope.launch {
            try {
                val id = repository.resolveScan(target)
                if (id != null) {
                    _state.value = ScanState.Scanning
                    _events.send(ScanEvent.Open(id))
                } else {
                    _state.value = ScanState.NotFound(label)
                }
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                _state.value = ScanState.Error(e.toUserMessage())
            }
        }
    }

    /** „Dołącz” po zeskanowaniu zaproszenia. */
    fun joinInvite(token: String) {
        _state.value = ScanState.Resolving(str(R.string.join_title))
        viewModelScope.launch {
            try {
                val joined = accounts.join(token)
                _state.value = ScanState.Joined(joined.name, joined.switched)
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                _state.value = ScanState.Error(e.toUserMessage())
            }
        }
    }

    /** Powrót do skanowania (np. po zamknięciu komunikatu). */
    fun reset() {
        _state.value = ScanState.Scanning
    }

    /** Po powrocie na ekran – znów skanujemy (ostatni kod pozostaje zablokowany, aż zniknie z kadru). */
    fun onResumed() {
        if (_state.value is ScanState.Resolving) return
        _state.value = ScanState.Scanning
    }

    private companion object {
        /** Ile kolejnych klatek bez kodu, by uznać, że zniknął z kadru (ok. 0,5–1 s). */
        const val FRAMES_TO_UNBLOCK = 12
    }
}
