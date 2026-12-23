// SPDX-FileCopyrightText: 2026 HomeBox Android Client contributors
// SPDX-License-Identifier: AGPL-3.0-or-later

package pl.homebox.client.ui.admin

import pl.homebox.client.ui.navigation.FloatingHeader
import pl.homebox.client.ui.navigation.glass
import dev.chrisbanes.haze.rememberHazeState
import dev.chrisbanes.haze.hazeSource
import androidx.compose.ui.unit.Dp
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.ui.platform.LocalLayoutDirection
import pl.homebox.client.util.str
import pl.homebox.client.R
import androidx.annotation.StringRes
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.input.TextObfuscationMode
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.AdminPanelSettings
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedSecureTextField
import pl.homebox.client.ui.components.copySecretToClipboard
import pl.homebox.client.ui.components.hideSecretFromAccessibility
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import pl.homebox.client.ui.components.QrImage
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import pl.homebox.client.data.repository.AdminLock
import pl.homebox.client.ui.navigation.LocalFloatingBarPadding
import pl.homebox.client.util.formatDate
import pl.homebox.client.util.formatDateTime
import pl.homebox.client.util.toUserMessage
import java.time.Instant
import javax.inject.Inject
import kotlin.coroutines.cancellation.CancellationException

/** Sekcje administracji – jak zakładki na stronie HomeBox. */
enum class AdminSection(@StringRes private val titleRes: Int) {
    ACCOUNT(R.string.admin_account),
    COLLECTION(R.string.admin_collection),
    NOTIFIERS(R.string.admin_notifiers),
    TYPES(R.string.admin_types),
    TAGS(R.string.common_tags),
    TOOLS(R.string.admin_tools);

    val title: String get() = str(titleRes)
}

// ---------------------------------------------------------------------- blokada

@HiltViewModel
class AdminLockViewModel @Inject constructor(private val lock: AdminLock) : ViewModel() {
    val unlocked: StateFlow<Boolean> = lock.unlocked

    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy.asStateFlow()

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()

    fun unlock(password: String) {
        if (password.isEmpty() || _busy.value) return
        _busy.value = true
        _error.value = null
        viewModelScope.launch {
            try {
                if (!lock.unlock(password)) _error.value = str(R.string.admin_wrong_password)
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                _error.value = e.toUserMessage()
            } finally {
                _busy.value = false
            }
        }
    }

    fun touch() = lock.touch()
    fun lockNow() = lock.lock()
}

/**
 * Szkielet ekranu administracji: pasek tytułu, komunikaty na dole i blokada –
 * dopóki hasło nie zostanie potwierdzone, zamiast treści widać pole hasła.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdminScaffold(
    title: String,
    onBack: () -> Unit,
    snackbar: SnackbarHostState = remember { SnackbarHostState() },
    actions: @Composable (dev.chrisbanes.haze.HazeState) -> Unit = {},
    floatingActionButton: @Composable () -> Unit = {},
    lockVm: AdminLockViewModel = hiltViewModel(),
    content: @Composable (Dp) -> Unit,
) {
    val headerHaze = rememberHazeState()
    val unlocked by lockVm.unlocked.collectAsStateWithLifecycle()
    // Każde wejście na ekran przedłuża odblokowanie (albo blokuje po czasie bezczynności).
    LaunchedEffect(Unit) { lockVm.touch() }
    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal),
        topBar = {
            FloatingHeader(
                title = title,
                haze = headerHaze,
                leading = {
                    IconButton(onClick = onBack, modifier = Modifier.size(48.dp).glass(headerHaze)) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, str(R.string.common_back))
                    }
                },
                trailing = { if (unlocked) actions(headerHaze) },
            )
        },
        snackbarHost = { SnackbarHost(snackbar, Modifier.padding(bottom = LocalFloatingBarPadding.current)) },
        floatingActionButton = {
            if (unlocked) Box(Modifier.padding(bottom = LocalFloatingBarPadding.current)) { floatingActionButton() }
        },
    ) { padding ->
        val direction = LocalLayoutDirection.current
        val top = padding.calculateTopPadding()
        Box(
            Modifier.fillMaxSize().padding(
                start = padding.calculateStartPadding(direction),
                end = padding.calculateEndPadding(direction),
            ).hazeSource(headerHaze)
        ) {
            if (unlocked) content(top) else UnlockPanel(lockVm, top)
        }
    }
}

@Composable
private fun UnlockPanel(vm: AdminLockViewModel, top: Dp) {
    val busy by vm.busy.collectAsStateWithLifecycle()
    val error by vm.error.collectAsStateWithLifecycle()
    val password = rememberTextFieldState()
    var visible by remember { mutableStateOf(false) }
    Box(
        Modifier.fillMaxSize().imePadding().verticalScroll(rememberScrollState()).padding(top = top, bottom = LocalFloatingBarPadding.current).padding(24.dp),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            Modifier.widthIn(max = 420.dp).fillMaxWidth().padding(top = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Icon(Icons.Outlined.AdminPanelSettings, null, Modifier.size(56.dp), tint = MaterialTheme.colorScheme.primary)
            Text(str(R.string.admin_confirm_password), style = MaterialTheme.typography.titleLarge)
            Text(
                str(R.string.admin_unlock_text),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            OutlinedSecureTextField(
                state = password,
                label = { Text(str(R.string.common_password)) },
                leadingIcon = { Icon(Icons.Outlined.Lock, null) },
                trailingIcon = {
                    IconButton(onClick = { visible = !visible }) {
                        Icon(
                            if (visible) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                            if (visible) str(R.string.common_hide_password) else str(R.string.common_show_password),
                        )
                    }
                },
                textObfuscationMode = if (visible) TextObfuscationMode.Visible else TextObfuscationMode.RevealLastTyped,
                isError = error != null,
                supportingText = error?.let { e -> { Text(e) } },
                onKeyboardAction = { vm.unlock(password.text.toString()) },
                modifier = Modifier.fillMaxWidth().hideSecretFromAccessibility(password),
            )
            Button(
                onClick = { vm.unlock(password.text.toString()) },
                enabled = !busy && password.text.isNotEmpty(),
                modifier = Modifier.fillMaxWidth(),
            ) {
                if (busy) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
                else Text(str(R.string.admin_unlock))
            }
            Text(
                str(R.string.admin_unlock_note),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
    }
}

// ---------------------------------------------------------------------- wspólny stan ekranów

/** Prosty stan „wczytane dane + komunikat + trwa operacja” dla ekranów administracji. */
abstract class AdminViewModel(private val lock: AdminLock) : ViewModel() {
    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy.asStateFlow()

    private val _loadError = MutableStateFlow<String?>(null)
    val loadError: StateFlow<String?> = _loadError.asStateFlow()

    private val _loading = MutableStateFlow(true)
    val loading: StateFlow<Boolean> = _loading.asStateFlow()

    abstract suspend fun reload()

    fun load() {
        _loading.value = true
        _loadError.value = null
        viewModelScope.launch {
            try {
                reload()
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                _loadError.value = e.toUserMessage()
            } finally {
                _loading.value = false
            }
        }
    }

    /** Operacja zmieniająca coś na serwerze: blokada przycisków, komunikat, odświeżenie. */
    protected fun action(success: String?, refresh: Boolean = true, block: suspend () -> Unit) {
        lock.touch()
        if (_busy.value) return
        _busy.value = true
        viewModelScope.launch {
            try {
                block()
                if (success != null) _message.value = success
                if (refresh) runCatching { reload() }
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                _message.value = e.toUserMessage()
            } finally {
                _busy.value = false
            }
        }
    }

    protected fun say(text: String) {
        _message.value = text
    }

    fun messageShown() {
        _message.value = null
    }
}

/** Pokazuje komunikaty ViewModelu na pasku na dole. */
@Composable
fun MessageEffect(vm: AdminViewModel, snackbar: SnackbarHostState) {
    val message by vm.message.collectAsStateWithLifecycle()
    LaunchedEffect(message) {
        message?.let {
            snackbar.showSnackbar(it)
            vm.messageShown()
        }
    }
}

/** Treść ekranu: przewijana kolumna z kartami, z obsługą wczytywania i błędu. */
@Composable
fun AdminContent(vm: AdminViewModel, top: Dp, content: @Composable ColumnScope.() -> Unit) {
    val loading by vm.loading.collectAsStateWithLifecycle()
    val error by vm.loadError.collectAsStateWithLifecycle()
    val busy by vm.busy.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { vm.load() }
    Column(Modifier.fillMaxSize()) {
        if (busy) LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = top))
        val inset = if (busy) 0.dp else top
        when {
            loading && error == null -> Box(Modifier.fillMaxSize().padding(top = inset), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            error != null -> Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(top = inset).padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Text(error!!, textAlign = TextAlign.Center)
                Spacer(Modifier.size(12.dp))
                OutlinedButton(onClick = vm::load) { Text(str(R.string.common_retry)) }
            }
            else -> Box(
                Modifier.fillMaxSize().imePadding().verticalScroll(rememberScrollState()),
                contentAlignment = Alignment.TopCenter,
            ) {
                Column(
                    Modifier
                        .widthIn(max = 680.dp)
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 16.dp, top = inset + 8.dp, bottom = 96.dp + LocalFloatingBarPadding.current),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                    content = content,
                )
            }
        }
    }
}

@Composable
fun AdminCard(
    title: String,
    subtitle: String? = null,
    danger: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    Card(
        colors = CardDefaults.cardColors(
            containerColor = if (danger) MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.35f)
            else MaterialTheme.colorScheme.surfaceContainerLow,
        ),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                title,
                style = MaterialTheme.typography.titleMedium,
                color = if (danger) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
            )
            subtitle?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            content()
        }
    }
}

@Composable
fun InfoLine(label: String, value: String) {
    Row(Modifier.fillMaxWidth()) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(0.45f))
        Text(value, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(0.55f))
    }
}

/**
 * Potwierdzenie operacji. requireText – dla operacji nieodwracalnych trzeba przepisać
 * podane słowo (np. „USUŃ”), żeby przycisk się odblokował.
 */
@Composable
fun ConfirmDialog(
    title: String,
    text: String,
    confirmLabel: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    destructive: Boolean = false,
    requireText: String? = null,
    extra: @Composable ColumnScope.() -> Unit = {},
) {
    var typed by rememberSaveable { mutableStateOf("") }
    val ok = requireText == null || confirmWordMatches(typed, requireText)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(text)
                extra()
                if (requireText != null) {
                    OutlinedTextField(
                        value = typed,
                        onValueChange = { typed = it },
                        label = { Text(str(R.string.admin_type_to_confirm, requireText)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onConfirm, enabled = ok) {
                Text(confirmLabel, color = if (destructive && ok) MaterialTheme.colorScheme.error else Color.Unspecified)
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(str(R.string.common_cancel)) } },
    )
}

/** Jednorazowo widoczny sekret (klucz API, kod zaproszenia) z kopiowaniem i udostępnianiem. */
@Composable
fun SecretDialog(
    title: String,
    secret: String,
    note: String,
    onDismiss: () -> Unit,
    /** Link pokazany jako kod QR pod sekretem i dołączany do udostępnianego tekstu. */
    qrLink: String? = null,
) {
    val context = LocalContext.current
    var copied by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = {},
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(note, style = MaterialTheme.typography.bodyMedium)
                Surface(color = MaterialTheme.colorScheme.surfaceContainerHighest, shape = MaterialTheme.shapes.small) {
                    SelectionContainer {
                        Text(
                            secret,
                            fontFamily = FontFamily.Monospace,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(10.dp),
                        )
                    }
                }
                qrLink?.let { link ->
                    QrImage(
                        link,
                        contentDescription = str(R.string.invite_qr),
                        size = 180.dp,
                        modifier = Modifier.align(Alignment.CenterHorizontally),
                    )
                    Text(link, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = {
                        copySecretToClipboard(context, title, secret)
                        copied = true
                    }) {
                        Icon(Icons.Outlined.ContentCopy, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(if (copied) str(R.string.admin_copied) else str(R.string.admin_copy))
                    }
                    OutlinedButton(onClick = { shareText(context, if (qrLink == null) secret else "$secret\n$qrLink") }) {
                        Icon(Icons.Outlined.Share, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(str(R.string.admin_share))
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(str(R.string.common_done), fontWeight = FontWeight.SemiBold) } },
    )
}


fun shareText(context: Context, text: String) {
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, text)
    }
    context.startActivity(Intent.createChooser(intent, str(R.string.admin_share)))
}

/** Data z serwera (ISO) w formacie języka aplikacji; null/rok 0001 = „—”. */
fun formatServerDate(iso: String?, withTime: Boolean = true): String {
    if (iso.isNullOrBlank() || iso.startsWith("0001")) return "—"
    val instant = runCatching { Instant.parse(iso) }.getOrNull() ?: return iso.take(10)
    return if (withTime) formatDateTime(instant) else formatDate(instant)
}

fun formatBytes(bytes: Long): String = when {
    bytes >= 1L shl 30 -> "%.1f GB".format(bytes / (1L shl 30).toDouble())
    bytes >= 1L shl 20 -> "%.1f MB".format(bytes / (1L shl 20).toDouble())
    bytes >= 1L shl 10 -> "%.0f kB".format(bytes / (1L shl 10).toDouble())
    else -> "$bytes B"
}

@Composable
fun rememberAdminSnackbar(): SnackbarHostState = remember { SnackbarHostState() }

/**
 * Czy wpisane słowo potwierdzenia pasuje: bez względu na wielkość liter i polskie znaki
 * („usun” = „USUŃ”) – nie każdy ma polską klawiaturę.
 */
internal fun confirmWordMatches(typed: String, word: String): Boolean = foldConfirmWord(typed) == foldConfirmWord(word)

private fun foldConfirmWord(text: String): String =
    java.text.Normalizer.normalize(text.trim().replace('ł', 'l').replace('Ł', 'L'), java.text.Normalizer.Form.NFD)
        .replace(Regex("\\p{Mn}+"), "")
        .uppercase(java.util.Locale.ROOT)
