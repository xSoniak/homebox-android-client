// SPDX-FileCopyrightText: 2026 HomeBox Android Client contributors
// SPDX-License-Identifier: AGPL-3.0-or-later

package pl.homebox.client.ui.locations

import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.foundation.clickable
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.GroupAdd
import androidx.compose.material.icons.outlined.PersonAdd
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.FilterChip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import pl.homebox.client.data.repository.AccountRepository
import pl.homebox.client.data.repository.Invitation
import pl.homebox.client.data.repository.JoinedCollection
import pl.homebox.client.ui.components.QrImage
import pl.homebox.client.util.formatDateTime
import pl.homebox.client.util.str
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.TextObfuscationMode
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.OutlinedSecureTextField
import pl.homebox.client.ui.components.copySecretToClipboard
import pl.homebox.client.ui.components.hideSecretFromAccessibility
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteForever
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.IconButton
import pl.homebox.client.data.repository.SessionManager
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.ArrowDropDown
import androidx.compose.material.icons.outlined.Category
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import pl.homebox.client.R
import pl.homebox.client.data.repository.CollectionInfo
import pl.homebox.client.data.repository.CollectionRepository
import pl.homebox.client.data.repository.EntityRepository
import pl.homebox.client.util.toUserMessage
import javax.inject.Inject
import kotlin.coroutines.cancellation.CancellationException

data class CollectionsUiState(
    val list: List<CollectionInfo> = emptyList(),
    val loading: Boolean = false,
    /** Trwa przełączanie / tworzenie. */
    val working: Boolean = false,
    val error: String? = null,
    /** Obecna kolekcja nie ma typów obiektów (np. założona na stronie) – nie da się nic dodać. */
    val missingTypes: Boolean = false,
    /** Podane hasło było błędne (okno dodawania/usuwania zostaje otwarte). */
    val wrongPassword: Boolean = false,
    /** Właśnie utworzone zaproszenie (kod widać tylko teraz). */
    val invitation: Invitation? = null,
    /** Błąd w oknie zaproszenia / dołączania (okno zostaje otwarte). */
    val dialogError: String? = null,
)

/** Hasło nie pasuje – dodanie/usunięcie kolekcji wymaga potwierdzenia hasłem konta. */
private class WrongPasswordException : Exception()

@HiltViewModel
class CollectionsViewModel @Inject constructor(
    private val repo: CollectionRepository,
    private val session: SessionManager,
    private val accounts: AccountRepository,
    entities: EntityRepository,
) : ViewModel() {
    val current: StateFlow<CollectionInfo?> = repo.current

    private val _state = MutableStateFlow(CollectionsUiState())
    val state: StateFlow<CollectionsUiState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            repo.refreshCurrent()
            checkTypes()
        }
        viewModelScope.launch { entities.changes.drop(1).collect { checkTypes() } }
    }

    private suspend fun checkTypes() {
        _state.update { it.copy(missingTypes = !repo.hasEntityTypes()) }
    }

    fun loadList() {
        _state.update { it.copy(loading = true, error = null) }
        viewModelScope.launch {
            try {
                val list = repo.list()
                _state.update { it.copy(list = list, loading = false) }
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                _state.update { it.copy(loading = false, error = e.toUserMessage()) }
            }
        }
    }

    private fun work(block: suspend () -> Unit, after: () -> Unit) {
        if (_state.value.working) return
        _state.update { it.copy(working = true, error = null, wrongPassword = false) }
        viewModelScope.launch {
            try {
                block()
                _state.update { it.copy(working = false) }
                after()
                checkTypes()
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                if (e is WrongPasswordException) {
                    _state.update { it.copy(working = false, wrongPassword = true) }
                } else {
                    _state.update { it.copy(working = false, error = e.toUserMessage()) }
                }
            }
        }
    }

    /** Najpierw hasło (logowanie na serwerze), potem właściwa zmiana. */
    private suspend fun requirePassword(password: String) {
        if (!session.verifyPassword(password)) throw WrongPasswordException()
    }

    fun clearPasswordError() = _state.update { it.copy(wrongPassword = false) }

    fun clearDialog() = _state.update { it.copy(invitation = null, dialogError = null) }

    /** Tworzy zaproszenie do obecnej kolekcji (kod + link + kod QR). */
    fun createInvitation(uses: Int, validDays: Int) {
        if (_state.value.working) return
        _state.update { it.copy(working = true, dialogError = null) }
        viewModelScope.launch {
            try {
                val inv = accounts.createInvitation(uses, validDays)
                _state.update { it.copy(working = false, invitation = inv) }
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                _state.update { it.copy(working = false, dialogError = e.toUserMessage()) }
            }
        }
    }

    /** Dołącza do kolekcji kodem (albo linkiem) i – jeśli się da – przełącza na nią. */
    fun join(code: String, onDone: (JoinedCollection) -> Unit) {
        if (_state.value.working) return
        _state.update { it.copy(working = true, dialogError = null) }
        viewModelScope.launch {
            try {
                val joined = accounts.join(code)
                _state.update { it.copy(working = false) }
                onDone(joined)
                loadList()
                checkTypes()
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                _state.update { it.copy(working = false, dialogError = e.toUserMessage()) }
            }
        }
    }

    fun switchTo(c: CollectionInfo, onDone: () -> Unit) = work({ repo.switchTo(c) }, onDone)

    fun create(name: String, password: String, onDone: () -> Unit) = work({
        requirePassword(password)
        repo.create(name)
    }, onDone)

    /** Usuwa kolekcję (po potwierdzeniu hasłem) i odświeża listę. */
    fun delete(c: CollectionInfo, password: String, onDone: () -> Unit) = work({
        requirePassword(password)
        repo.delete(c)
    }) {
        onDone()
        loadList()
    }
    fun createDefaultTypes() = work({ repo.createDefaultTypes() }, {})
}

/** Nagłówek „🏠 Dom ▾” nad drzewem lokalizacji – dotknięcie otwiera listę kolekcji. */
@Composable
fun CollectionHeader(modifier: Modifier = Modifier, vm: CollectionsViewModel = hiltViewModel()) {
    val current by vm.current.collectAsStateWithLifecycle()
    val state by vm.state.collectAsStateWithLifecycle()
    var open by rememberSaveable { mutableStateOf(false) }
    Column(modifier) {
        Surface(
            onClick = {
                open = true
                vm.loadList()
            },
            shape = CircleShape,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)),
            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.84f),
            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(start = 12.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
            ) {
                Icon(Icons.Outlined.Home, null, Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(
                    current?.name ?: stringResource(R.string.collections_title),
                    modifier = Modifier.weight(1f, fill = false),
                    style = MaterialTheme.typography.labelLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Icon(Icons.Outlined.ArrowDropDown, stringResource(R.string.collections_change))
            }
        }
        if (state.missingTypes) {
            Spacer(Modifier.size(8.dp))
            MissingTypesCard(working = state.working, onCreate = vm::createDefaultTypes)
        }
    }
    if (open) {
        CollectionsSheet(state = state, vm = vm, onDismiss = { open = false })
    }
}

@Composable
private fun MissingTypesCard(working: Boolean, onCreate: () -> Unit) {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer)) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.Category, null)
                Spacer(Modifier.width(10.dp))
                Text(stringResource(R.string.collections_no_types_title), style = MaterialTheme.typography.titleSmall)
            }
            Text(stringResource(R.string.collections_no_types_body), style = MaterialTheme.typography.bodySmall)
            Button(onClick = onCreate, enabled = !working) { Text(stringResource(R.string.collections_create_types)) }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CollectionsSheet(state: CollectionsUiState, vm: CollectionsViewModel, onDismiss: () -> Unit) {
    var newDialog by rememberSaveable { mutableStateOf(false) }
    var deleteId by rememberSaveable { mutableStateOf<String?>(null) }
    var inviteDialog by rememberSaveable { mutableStateOf(false) }
    var joinDialog by rememberSaveable { mutableStateOf(false) }
    val context = LocalContext.current
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp).navigationBarsPadding()) {
            Text(stringResource(R.string.collections_title), style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.size(4.dp))
            Text(
                stringResource(R.string.collections_sheet_hint),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.size(12.dp))
            state.error?.let {
                Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
                Spacer(Modifier.size(8.dp))
            }
            if (state.loading || state.working) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 12.dp)) {
                    CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(12.dp))
                    Text(stringResource(if (state.working) R.string.collections_switching else R.string.common_loading))
                }
            }
            LazyColumn(Modifier.heightIn(max = 420.dp)) {
                items(state.list, key = { it.id }) { c ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(enabled = !state.working && !c.isActive) { vm.switchTo(c, onDismiss) }
                            .padding(vertical = 8.dp),
                    ) {
                        RadioButton(selected = c.isActive, onClick = null)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(c.name, style = MaterialTheme.typography.bodyLarge)
                            val details = buildList {
                                c.itemCount?.let { add(pluralStringResource(R.plurals.items_count, it, it)) }
                                add(c.currency)
                                if (c.isDefault) add(stringResource(R.string.collections_default))
                            }
                            Text(
                                details.joinToString(" · "),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        // Serwer nie pozwala usunąć jedynej kolekcji konta.
                        if (state.list.size > 1) {
                            IconButton(onClick = { deleteId = c.id }, enabled = !state.working) {
                                Icon(Icons.Outlined.Close, stringResource(R.string.collections_delete_named, c.name))
                            }
                        }
                    }
                }
            }
            HorizontalDivider(Modifier.padding(vertical = 8.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                OutlinedButton(onClick = { newDialog = true }, enabled = !state.working) {
                    Icon(Icons.Outlined.Add, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.collections_new))
                }
                // Zaproszenie do obecnej (zaznaczonej) kolekcji – kod, link i kod QR.
                OutlinedButton(onClick = { vm.clearDialog(); inviteDialog = true }, enabled = !state.working) {
                    Icon(Icons.Outlined.PersonAdd, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.invite_action))
                }
                OutlinedButton(onClick = { vm.clearDialog(); joinDialog = true }, enabled = !state.working) {
                    Icon(Icons.Outlined.GroupAdd, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.join_action))
                }
            }
            Text(
                stringResource(R.string.collections_offline_note),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 10.dp, bottom = 16.dp),
            )
        }
    }
    if (newDialog) {
        NewCollectionDialog(
            working = state.working,
            wrongPassword = state.wrongPassword,
            error = state.error,
            onCreate = { name, password ->
                vm.create(name, password) {
                    newDialog = false
                    onDismiss()
                }
            },
            onPasswordEdited = vm::clearPasswordError,
            onDismiss = {
                newDialog = false
                vm.clearPasswordError()
            },
        )
    }
    if (inviteDialog) {
        InviteDialog(
            collectionName = state.list.firstOrNull { it.isActive }?.name,
            state = state,
            onCreate = vm::createInvitation,
            onDismiss = {
                inviteDialog = false
                vm.clearDialog()
            },
        )
    }
    if (joinDialog) {
        JoinDialog(
            working = state.working,
            error = state.dialogError,
            onJoin = { code ->
                vm.join(code) { joined ->
                    joinDialog = false
                    val text = if (joined.switched) str(R.string.join_done_switched, joined.name)
                    else str(R.string.join_done, joined.name)
                    android.widget.Toast.makeText(context, text, android.widget.Toast.LENGTH_LONG).show()
                    if (joined.switched) onDismiss()
                }
            },
            onDismiss = {
                joinDialog = false
                vm.clearDialog()
            },
        )
    }
    val toDelete = state.list.firstOrNull { it.id == deleteId }
    if (toDelete != null) {
        DeleteCollectionDialog(
            collection = toDelete,
            working = state.working,
            wrongPassword = state.wrongPassword,
            error = state.error,
            onDelete = { password -> vm.delete(toDelete, password) { deleteId = null } },
            onPasswordEdited = vm::clearPasswordError,
            onDismiss = {
                deleteId = null
                vm.clearPasswordError()
            },
        )
    }
}

/** Pole hasła z przyciskiem pokaż/ukryj i komunikatem o błędnym haśle. */
@Composable
private fun PasswordField(state: TextFieldState, wrong: Boolean, onEdited: () -> Unit) {
    var visible by rememberSaveable { mutableStateOf(false) }
    // Zmiana treści kasuje komunikat „Nieprawidłowe hasło”.
    LaunchedEffect(state.text) { onEdited() }
    OutlinedSecureTextField(
        state = state,
        label = { Text(stringResource(R.string.common_password)) },
        isError = wrong,
        supportingText = if (wrong) ({ Text(stringResource(R.string.admin_wrong_password)) }) else null,
        textObfuscationMode = if (visible) TextObfuscationMode.Visible else TextObfuscationMode.RevealLastTyped,
        trailingIcon = {
            IconButton(onClick = { visible = !visible }) {
                Icon(
                    if (visible) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                    stringResource(if (visible) R.string.common_hide_password else R.string.common_show_password),
                )
            }
        },
        modifier = Modifier.fillMaxWidth().hideSecretFromAccessibility(state),
    )
}

/**
 * Usunięcie kolekcji: nieodwracalne (cała zawartość znika z serwera),
 * dlatego z ostrzeżeniem i potwierdzeniem hasłem.
 */
@Composable
private fun DeleteCollectionDialog(
    collection: CollectionInfo,
    working: Boolean,
    wrongPassword: Boolean,
    error: String?,
    onDelete: (password: String) -> Unit,
    onPasswordEdited: () -> Unit,
    onDismiss: () -> Unit,
) {
    val password = rememberTextFieldState()
    AlertDialog(
        onDismissRequest = { if (!working) onDismiss() },
        icon = { Icon(Icons.Outlined.DeleteForever, null, tint = MaterialTheme.colorScheme.error) },
        title = { Text(stringResource(R.string.collections_delete_title, collection.name)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(stringResource(R.string.collections_delete_text), style = MaterialTheme.typography.bodyMedium)
                collection.itemCount?.takeIf { it > 0 }?.let { count ->
                    Text(
                        pluralStringResource(R.plurals.collections_delete_items, count, count),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
                if (collection.isActive) {
                    Text(stringResource(R.string.collections_delete_active), style = MaterialTheme.typography.bodySmall)
                }
                Text(stringResource(R.string.collections_password_hint), style = MaterialTheme.typography.bodySmall)
                PasswordField(password, wrongPassword, onPasswordEdited)
                error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
            }
        },
        confirmButton = {
            TextButton(onClick = { onDelete(password.text.toString()) }, enabled = password.text.isNotEmpty() && !working) {
                if (working) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                else Text(stringResource(R.string.collections_delete), color = MaterialTheme.colorScheme.error)
            }
        },
        dismissButton = { TextButton(onClick = onDismiss, enabled = !working) { Text(stringResource(R.string.common_cancel)) } },
    )
}

@Composable
private fun NewCollectionDialog(
    working: Boolean,
    wrongPassword: Boolean,
    error: String?,
    onCreate: (name: String, password: String) -> Unit,
    onPasswordEdited: () -> Unit,
    onDismiss: () -> Unit,
) {
    var name by rememberSaveable { mutableStateOf("") }
    val password = rememberTextFieldState()
    AlertDialog(
        onDismissRequest = { if (!working) onDismiss() },
        title = { Text(stringResource(R.string.collections_new)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(stringResource(R.string.collections_new_hint), style = MaterialTheme.typography.bodyMedium)
                OutlinedTextField(
                    name, { name = it },
                    label = { Text(stringResource(R.string.collections_name)) },
                    placeholder = { Text(stringResource(R.string.collections_name_placeholder)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(stringResource(R.string.collections_password_hint), style = MaterialTheme.typography.bodySmall)
                PasswordField(password, wrongPassword, onPasswordEdited)
                error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
            }
        },
        confirmButton = {
            TextButton(onClick = { onCreate(name, password.text.toString()) }, enabled = name.isNotBlank() && password.text.isNotEmpty() && !working) {
                if (working) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                else Text(stringResource(R.string.common_create))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss, enabled = !working) { Text(stringResource(R.string.common_cancel)) } },
    )
}

/**
 * Zaproszenie do kolekcji: najpierw liczba osób i ważność, potem kod, link i kod QR.
 * Kod widać tylko teraz – serwer przechowuje go zaszyfrowany.
 */
@Composable
private fun InviteDialog(
    collectionName: String?,
    state: CollectionsUiState,
    onCreate: (uses: Int, days: Int) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    var uses by rememberSaveable { mutableIntStateOf(1) }
    var days by rememberSaveable { mutableIntStateOf(7) }
    val inv = state.invitation
    AlertDialog(
        onDismissRequest = { if (!state.working) onDismiss() },
        icon = { Icon(Icons.Outlined.PersonAdd, null) },
        title = { Text(stringResource(R.string.invite_title, inv?.collectionName?.takeIf { it.isNotBlank() } ?: collectionName.orEmpty())) },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.verticalScroll(rememberScrollState()),
            ) {
                if (inv == null) {
                    Text(stringResource(R.string.invite_intro), style = MaterialTheme.typography.bodyMedium)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(stringResource(R.string.invite_uses), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                        IconButton(onClick = { uses-- }, enabled = uses > 1) { Icon(Icons.Outlined.Remove, stringResource(R.string.detail_qty_decrease)) }
                        Text(uses.toString(), style = MaterialTheme.typography.titleMedium)
                        IconButton(onClick = { uses++ }, enabled = uses < 100) { Icon(Icons.Outlined.Add, stringResource(R.string.detail_qty_increase)) }
                    }
                    Text(stringResource(R.string.invite_valid), style = MaterialTheme.typography.bodyMedium)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(1, 7, 30).forEach { d ->
                            FilterChip(
                                selected = days == d,
                                onClick = { days = d },
                                label = { Text(pluralStringResource(R.plurals.invite_days, d, d)) },
                            )
                        }
                    }
                    state.dialogError?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
                } else {
                    Text(stringResource(R.string.invite_created_hint), style = MaterialTheme.typography.bodyMedium)
                    SelectionContainer {
                        Text(
                            inv.token,
                            style = MaterialTheme.typography.titleMedium.copy(fontFamily = FontFamily.Monospace),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    inv.link?.let { link ->
                        QrImage(
                            link,
                            contentDescription = stringResource(R.string.invite_qr),
                            size = 180.dp,
                            modifier = Modifier.align(Alignment.CenterHorizontally),
                        )
                        Text(link, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Text(
                        pluralStringResource(R.plurals.invite_summary, inv.uses, inv.uses, expiryText(inv.expiresAt)),
                        style = MaterialTheme.typography.bodySmall,
                    )
                    Text(
                        stringResource(R.string.invite_once_note),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { copyToClipboard(context, inv.token) }) {
                            Icon(Icons.Outlined.ContentCopy, null, Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(R.string.invite_copy))
                        }
                        Button(onClick = { shareInvitation(context, inv) }) {
                            Icon(Icons.Outlined.Share, null, Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(R.string.invite_share))
                        }
                    }
                }
            }
        },
        confirmButton = {
            if (inv == null) {
                TextButton(onClick = { onCreate(uses, days) }, enabled = !state.working) {
                    if (state.working) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                    else Text(stringResource(R.string.invite_create))
                }
            } else {
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.common_done)) }
            }
        },
        dismissButton = if (inv == null) {
            { TextButton(onClick = onDismiss, enabled = !state.working) { Text(stringResource(R.string.common_cancel)) } }
        } else null,
    )
}

/** Dołączenie do kolekcji: kod albo cały link z zaproszenia. */
@Composable
private fun JoinDialog(working: Boolean, error: String?, onJoin: (String) -> Unit, onDismiss: () -> Unit) {
    var code by rememberSaveable { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = { if (!working) onDismiss() },
        icon = { Icon(Icons.Outlined.GroupAdd, null) },
        title = { Text(stringResource(R.string.join_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(stringResource(R.string.join_hint), style = MaterialTheme.typography.bodyMedium)
                OutlinedTextField(
                    code, { code = it },
                    label = { Text(stringResource(R.string.join_code)) },
                    singleLine = true,
                    isError = error != null,
                    supportingText = error?.let { e -> { Text(e) } },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onJoin(code) }, enabled = code.isNotBlank() && !working) {
                if (working) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                else Text(stringResource(R.string.join_submit))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss, enabled = !working) { Text(stringResource(R.string.common_cancel)) } },
    )
}

private fun copyToClipboard(context: Context, text: String) {
    copySecretToClipboard(context, "HomeBox", text)
    Toast.makeText(context, context.getString(R.string.invite_copied), Toast.LENGTH_SHORT).show()
}

/** Wiadomość z zaproszeniem (komunikator, e-mail…): nazwa kolekcji, kod i link. */
private fun shareInvitation(context: Context, inv: Invitation) {
    val text = buildString {
        append(context.getString(R.string.invite_share_text, inv.collectionName, inv.token))
        inv.link?.let { append("\n").append(it) }
    }
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, text)
    }
    runCatching { context.startActivity(Intent.createChooser(intent, context.getString(R.string.invite_share))) }
}

/** Data ważności z serwera (ISO 8601, z przesunięciem strefy albo „Z”) w formacie telefonu. */
private fun expiryText(iso: String): String = runCatching {
    formatDateTime(java.time.OffsetDateTime.parse(iso).toInstant())
}.getOrElse { iso.take(16).replace('T', ' ') }
