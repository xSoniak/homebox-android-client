// SPDX-FileCopyrightText: 2026 HomeBox Android Client contributors
// SPDX-License-Identifier: AGPL-3.0-or-later

package pl.homebox.client.ui.admin

import pl.homebox.client.util.plural
import androidx.compose.runtime.mutableIntStateOf
import pl.homebox.client.util.str
import pl.homebox.client.R
import pl.homebox.client.ui.login.LoginUiState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedSecureTextField
import pl.homebox.client.ui.components.hideSecretFromAccessibility
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import pl.homebox.client.data.remote.dto.ApiKeyCreatedDto
import pl.homebox.client.data.remote.dto.ApiKeyDto
import pl.homebox.client.data.remote.dto.UserSelfDto
import pl.homebox.client.data.repository.AdminLock
import pl.homebox.client.data.repository.AdminRepository
import javax.inject.Inject

@HiltViewModel
class AccountViewModel @Inject constructor(
    private val repo: AdminRepository,
    lock: AdminLock,
) : AdminViewModel(lock) {
    private val _user = MutableStateFlow<UserSelfDto?>(null)
    val user: StateFlow<UserSelfDto?> = _user.asStateFlow()

    private val _keys = MutableStateFlow<List<ApiKeyDto>>(emptyList())
    val keys: StateFlow<List<ApiKeyDto>> = _keys.asStateFlow()

    private val _createdKey = MutableStateFlow<ApiKeyCreatedDto?>(null)
    val createdKey: StateFlow<ApiKeyCreatedDto?> = _createdKey.asStateFlow()

    /** Zwiększany po udanej zmianie hasła – ekran czyści pola. */
    private val _passwordChanged = MutableStateFlow(0)
    val passwordChanged: StateFlow<Int> = _passwordChanged.asStateFlow()

    override suspend fun reload() {
        _user.value = repo.self()
        _keys.value = repo.apiKeys()
    }

    fun saveProfile(name: String, email: String) = action(str(R.string.admin_profile_saved)) { repo.updateProfile(name, email) }

    fun changePassword(current: String, new: String) = action(str(R.string.admin_password_changed), refresh = false) {
        repo.changePassword(current, new)
        _passwordChanged.value++
    }

    fun createKey(name: String, days: Int?) = action(null) { _createdKey.value = repo.createApiKey(name, days) }
    fun keyShown() {
        _createdKey.value = null
    }

    fun deleteKey(id: String) = action(str(R.string.admin_key_deleted)) { repo.deleteApiKey(id) }
    fun logoutEverywhere() = action(null, refresh = false) { repo.logoutEverywhere() }
    fun deleteAccount() = action(null, refresh = false) { repo.deleteAccount() }
}

@Composable
fun AccountScreen(onBack: () -> Unit) {
    val snackbar = rememberAdminSnackbar()
    AdminScaffold(title = AdminSection.ACCOUNT.title, onBack = onBack, snackbar = snackbar) { top ->
        val vm: AccountViewModel = hiltViewModel()
        MessageEffect(vm, snackbar)
        val user by vm.user.collectAsStateWithLifecycle()
        val keys by vm.keys.collectAsStateWithLifecycle()
        val createdKey by vm.createdKey.collectAsStateWithLifecycle()
        val busy by vm.busy.collectAsStateWithLifecycle()
        val passwordChanged by vm.passwordChanged.collectAsStateWithLifecycle()
        var newKeyDialog by rememberSaveable { mutableStateOf(false) }
        var deleteKey by remember { mutableStateOf<ApiKeyDto?>(null) }
        var confirmLogoutAll by rememberSaveable { mutableStateOf(false) }
        var confirmDelete by rememberSaveable { mutableStateOf(false) }

        AdminContent(vm, top) {
            user?.let { u ->
                ProfileCard(u, busy, onSave = vm::saveProfile)
                if (u.oidcIssuer.isNullOrBlank()) PasswordCard(busy, passwordChanged, onChange = vm::changePassword)
            }

            AdminCard(str(R.string.admin_api_keys), str(R.string.admin_api_keys_sub)) {
                if (keys.isEmpty()) {
                    Text(str(R.string.admin_no_keys), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                keys.forEach { key ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Outlined.Key, null, tint = MaterialTheme.colorScheme.outline)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(key.name, style = MaterialTheme.typography.bodyLarge)
                            Text(
                                str(
                                    R.string.admin_key_info,
                                    key.expiresAt?.let { formatServerDate(it, withTime = false) }?.takeIf { it != "—" } ?: str(R.string.common_never),
                                    key.lastUsedAt?.let { formatServerDate(it) }?.takeIf { it != "—" } ?: str(R.string.common_never),
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        IconButton(onClick = { deleteKey = key }, enabled = !busy) { Icon(Icons.Outlined.Delete, str(R.string.admin_delete_key)) }
                    }
                }
                OutlinedButton(onClick = { newKeyDialog = true }, enabled = !busy) {
                    Icon(Icons.Outlined.Add, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(str(R.string.admin_new_key))
                }
            }

            AdminCard(str(R.string.admin_sessions), danger = true) {
                OutlinedButton(onClick = { confirmLogoutAll = true }, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.AutoMirrored.Outlined.Logout, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(str(R.string.admin_logout_all))
                }
                HorizontalDivider()
                Text(
                    str(R.string.admin_delete_account_note),
                    style = MaterialTheme.typography.bodySmall,
                )
                TextButton(onClick = { confirmDelete = true }, enabled = !busy) {
                    Icon(Icons.Outlined.Delete, null, tint = MaterialTheme.colorScheme.error)
                    Spacer(Modifier.width(6.dp))
                    Text(str(R.string.admin_delete_account), color = MaterialTheme.colorScheme.error)
                }
            }
        }

        if (newKeyDialog) {
            NewKeyDialog(
                onCreate = { name, days ->
                    newKeyDialog = false
                    vm.createKey(name, days)
                },
                onDismiss = { newKeyDialog = false },
            )
        }
        createdKey?.let { k ->
            SecretDialog(
                title = str(R.string.admin_key_title, k.name),
                secret = k.token,
                note = str(R.string.admin_key_note),
                onDismiss = vm::keyShown,
            )
        }
        deleteKey?.let { k ->
            ConfirmDialog(
                title = str(R.string.admin_delete_key_title, k.name),
                text = str(R.string.admin_delete_key_text),
                confirmLabel = str(R.string.common_delete),
                destructive = true,
                onConfirm = {
                    deleteKey = null
                    vm.deleteKey(k.id)
                },
                onDismiss = { deleteKey = null },
            )
        }
        if (confirmLogoutAll) {
            ConfirmDialog(
                title = str(R.string.admin_logout_all_title),
                text = str(R.string.admin_logout_all_text),
                confirmLabel = str(R.string.admin_logout_all_confirm),
                destructive = true,
                onConfirm = {
                    confirmLogoutAll = false
                    vm.logoutEverywhere()
                },
                onDismiss = { confirmLogoutAll = false },
            )
        }
        if (confirmDelete) {
            ConfirmDialog(
                title = str(R.string.admin_delete_account_title),
                text = str(R.string.admin_delete_account_text, user?.email.orEmpty()),
                confirmLabel = str(R.string.admin_delete_account),
                destructive = true,
                requireText = str(R.string.admin_confirm_word),
                onConfirm = {
                    confirmDelete = false
                    vm.deleteAccount()
                },
                onDismiss = { confirmDelete = false },
            )
        }
    }
}

@Composable
private fun ProfileCard(user: UserSelfDto, busy: Boolean, onSave: (String, String) -> Unit) {
    var name by rememberSaveable(user.id) { mutableStateOf(user.name) }
    var email by rememberSaveable(user.id) { mutableStateOf(user.email) }
    val changed = name.trim() != user.name || email.trim() != user.email
    AdminCard(str(R.string.admin_profile), str(R.string.admin_profile_sub)) {
        OutlinedTextField(name, { name = it }, label = { Text(str(R.string.common_name)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(
            email, { email = it }, label = { Text(str(R.string.common_email)) }, singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
            isError = email.isNotBlank() && !email.contains('@'),
            modifier = Modifier.fillMaxWidth(),
        )
        Button(
            onClick = { onSave(name, email) },
            enabled = !busy && changed && name.isNotBlank() && email.contains('@'),
        ) { Text(str(R.string.admin_save_profile)) }
    }
}

@Composable
private fun PasswordCard(busy: Boolean, changedCounter: Int, onChange: (String, String) -> Unit) {
    val current = rememberTextFieldState()
    val new = rememberTextFieldState()
    val repeat = rememberTextFieldState()
    LaunchedEffect(changedCounter) {
        if (changedCounter > 0) {
            current.clearText()
            new.clearText()
            repeat.clearText()
        }
    }
    val mismatch = repeat.text.isNotEmpty() && repeat.text.toString() != new.text.toString()
    // Serwer przy zmianie hasła nie sprawdza długości (przy rejestracji – tak), pilnujemy tego sami.
    val tooShort = new.text.isNotEmpty() && new.text.length < LoginUiState.MIN_PASSWORD
    AdminCard(str(R.string.admin_change_password_title), str(R.string.admin_change_password_sub)) {
        OutlinedSecureTextField(state = current, label = { Text(str(R.string.admin_current_password)) }, modifier = Modifier.fillMaxWidth().hideSecretFromAccessibility(current))
        OutlinedSecureTextField(
            state = new,
            label = { Text(str(R.string.admin_new_password)) },
            isError = tooShort,
            supportingText = if (tooShort) ({ Text(str(R.string.account_error_password_short)) }) else null,
            modifier = Modifier.fillMaxWidth().hideSecretFromAccessibility(new),
        )
        OutlinedSecureTextField(
            state = repeat,
            label = { Text(str(R.string.admin_repeat_password)) },
            isError = mismatch,
            supportingText = if (mismatch) ({ Text(str(R.string.admin_passwords_differ)) }) else null,
            modifier = Modifier.fillMaxWidth().hideSecretFromAccessibility(repeat),
        )
        Button(
            onClick = { onChange(current.text.toString(), new.text.toString()) },
            enabled = !busy && current.text.isNotEmpty() && new.text.isNotEmpty() && !tooShort && !mismatch && repeat.text.isNotEmpty(),
        ) { Text(str(R.string.admin_change_password)) }
    }
}

@Composable
private fun NewKeyDialog(onCreate: (String, Int?) -> Unit, onDismiss: () -> Unit) {
    var name by rememberSaveable { mutableStateOf("") }
    val options = listOf<Pair<String, Int?>>(str(R.string.admin_no_limit) to null, plural(R.plurals.admin_days, 30) to 30, plural(R.plurals.admin_days, 90) to 90, str(R.string.admin_one_year) to 365)
    var selected by rememberSaveable { mutableIntStateOf(0) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(str(R.string.admin_new_api_key)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(name, { name = it }, label = { Text(str(R.string.admin_key_name)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Text(str(R.string.admin_validity), style = MaterialTheme.typography.labelLarge)
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    options.forEachIndexed { i, (label, _) ->
                        SegmentedButton(
                            selected = selected == i,
                            onClick = { selected = i },
                            shape = SegmentedButtonDefaults.itemShape(i, options.size),
                        ) { Text(label, style = MaterialTheme.typography.labelSmall, maxLines = 1) }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onCreate(name, options[selected].second) }, enabled = name.isNotBlank()) { Text(str(R.string.common_create)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(str(R.string.common_cancel)) } },
    )
}
