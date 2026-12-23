// SPDX-FileCopyrightText: 2026 HomeBox Android Client contributors
// SPDX-License-Identifier: AGPL-3.0-or-later

package pl.homebox.client.ui.admin

import pl.homebox.client.util.plural
import androidx.compose.runtime.mutableIntStateOf
import pl.homebox.client.util.str
import pl.homebox.client.R
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.ArrowDropDown
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Mail
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import pl.homebox.client.data.remote.dto.CurrencyDto
import pl.homebox.client.data.remote.dto.GroupDto
import pl.homebox.client.data.remote.dto.GroupStatisticsDto
import pl.homebox.client.data.remote.dto.InvitationCreatedDto
import pl.homebox.client.data.remote.dto.InvitationDto
import pl.homebox.client.data.remote.dto.MemberDto
import pl.homebox.client.data.repository.AccountRepository
import pl.homebox.client.data.repository.AdminLock
import pl.homebox.client.domain.model.InviteCode
import pl.homebox.client.data.repository.AdminRepository
import pl.homebox.client.domain.model.normalizedForSearch
import javax.inject.Inject

data class CollectionData(
    val group: GroupDto,
    val groups: List<GroupDto>,
    val stats: GroupStatisticsDto,
    val members: List<MemberDto>,
    val invitations: List<InvitationDto>,
    val myId: String,
)

@HiltViewModel
class CollectionViewModel @Inject constructor(
    private val repo: AdminRepository,
    private val account: AccountRepository,
    lock: AdminLock,
) : AdminViewModel(lock) {
    private val _data = MutableStateFlow<CollectionData?>(null)
    val data: StateFlow<CollectionData?> = _data.asStateFlow()

    private val _currencies = MutableStateFlow<List<CurrencyDto>>(emptyList())
    val currencies: StateFlow<List<CurrencyDto>> = _currencies.asStateFlow()

    private val _invitation = MutableStateFlow<InvitationCreatedDto?>(null)
    val invitation: StateFlow<InvitationCreatedDto?> = _invitation.asStateFlow()

    override suspend fun reload() = coroutineScope {
        val group = async { repo.group() }
        val groups = async { runCatching { repo.allGroups() }.getOrDefault(emptyList()) }
        val stats = async { repo.statistics() }
        val members = async { repo.members() }
        val invitations = async { repo.invitations() }
        val me = async { repo.self() }
        val currencies = async { runCatching { repo.currencies() }.getOrDefault(emptyList()) }
        _data.value = CollectionData(group.await(), groups.await(), stats.await(), members.await(), invitations.await(), me.await().id)
        if (_currencies.value.isEmpty()) _currencies.value = currencies.await()
    }

    fun saveGroup(name: String, currency: String) = action(str(R.string.admin_collection_saved)) { repo.updateGroup(name, currency) }
    fun removeMember(id: String) = action(str(R.string.admin_member_removed)) { repo.removeMember(id) }
    fun createInvitation(uses: Int, days: Int) = action(null) { _invitation.value = repo.createInvitation(uses, days) }
    /** Link zaproszenia (do kodu QR, który inna osoba zeskanuje skanerem w aplikacji). */
    fun invitationLink(token: String): String? = account.inviteBaseUrl()?.let { InviteCode.link(it, token) }

    fun invitationShown() {
        _invitation.value = null
    }

    fun deleteInvitation(id: String) = action(str(R.string.admin_invite_deleted)) { repo.deleteInvitation(id) }
}

@Composable
fun CollectionScreen(onBack: () -> Unit) {
    val snackbar = rememberAdminSnackbar()
    AdminScaffold(title = AdminSection.COLLECTION.title, onBack = onBack, snackbar = snackbar) { top ->
        val vm: CollectionViewModel = hiltViewModel()
        MessageEffect(vm, snackbar)
        val data by vm.data.collectAsStateWithLifecycle()
        val currencies by vm.currencies.collectAsStateWithLifecycle()
        val invitation by vm.invitation.collectAsStateWithLifecycle()
        val busy by vm.busy.collectAsStateWithLifecycle()
        var removeMember by remember { mutableStateOf<MemberDto?>(null) }
        var deleteInvite by remember { mutableStateOf<InvitationDto?>(null) }
        var newInvite by rememberSaveable { mutableStateOf(false) }

        AdminContent(vm, top) {
            data?.let { d ->
                GroupSettingsCard(d.group, currencies, busy, vm::saveGroup)

                AdminCard(str(R.string.admin_statistics)) {
                    InfoLine(str(R.string.nav_items), d.stats.totalItems.toString())
                    InfoLine(str(R.string.nav_locations), d.stats.totalLocations.toString())
                    InfoLine(str(R.string.common_tags), d.stats.totalTags.toString())
                    InfoLine(str(R.string.admin_with_warranty), d.stats.totalWithWarranty.toString())
                    if (d.stats.totalItemPrice > 0) InfoLine(str(R.string.admin_value), "%.2f %s".format(d.stats.totalItemPrice, d.group.currency))
                }

                AdminCard(str(R.string.admin_members, d.members.size), str(R.string.admin_members_sub)) {
                    d.members.forEach { m ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Outlined.Person, null, tint = MaterialTheme.colorScheme.outline)
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(m.name + if (m.id == d.myId) str(R.string.admin_you) else "", style = MaterialTheme.typography.bodyLarge)
                                Text(m.email, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            if (d.members.size > 1) {
                                // Serwer nie pozwala usunąć samego siebie („cannot remove yourself”).
                                if (m.id != d.myId) {
                                    IconButton(onClick = { removeMember = m }, enabled = !busy) { Icon(Icons.Outlined.Delete, str(R.string.admin_remove_member)) }
                                }
                            }
                        }
                    }
                }

                AdminCard(str(R.string.admin_invitations), str(R.string.admin_invitations_sub)) {
                    if (d.invitations.isEmpty()) {
                        Text(str(R.string.admin_no_invitations), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    d.invitations.forEach { inv ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Outlined.Mail, null, tint = MaterialTheme.colorScheme.outline)
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(str(R.string.admin_uses_left, inv.uses), style = MaterialTheme.typography.bodyLarge)
                                Text(str(R.string.admin_valid_until, formatServerDate(inv.expiresAt)), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            IconButton(onClick = { deleteInvite = inv }, enabled = !busy) { Icon(Icons.Outlined.Delete, str(R.string.admin_delete_invite)) }
                        }
                    }
                    OutlinedButton(onClick = { newInvite = true }, enabled = !busy) {
                        Icon(Icons.Outlined.Add, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(str(R.string.admin_new_invite))
                    }
                }

                if (d.groups.size > 1) {
                    AdminCard(str(R.string.admin_your_collections), str(R.string.admin_your_collections_sub)) {
                        d.groups.forEach { g ->
                            Text(
                                "• ${g.name} (${g.currency})" + if (g.id == d.group.id) str(R.string.admin_active_suffix) else "",
                                style = MaterialTheme.typography.bodyMedium,
                            )
                        }
                    }
                }
            }
        }

        removeMember?.let { m ->
            ConfirmDialog(
                title = str(R.string.admin_remove_member_title, m.name),
                text = str(R.string.admin_remove_member_text, m.email),
                confirmLabel = str(R.string.common_delete),
                destructive = true,
                onConfirm = {
                    removeMember = null
                    vm.removeMember(m.id)
                },
                onDismiss = { removeMember = null },
            )
        }
        deleteInvite?.let { inv ->
            ConfirmDialog(
                title = str(R.string.admin_delete_invite_title),
                text = str(R.string.admin_delete_invite_text),
                confirmLabel = str(R.string.common_delete),
                destructive = true,
                onConfirm = {
                    deleteInvite = null
                    vm.deleteInvitation(inv.id)
                },
                onDismiss = { deleteInvite = null },
            )
        }
        if (newInvite) {
            NewInvitationDialog(
                onCreate = { uses, days ->
                    newInvite = false
                    vm.createInvitation(uses, days)
                },
                onDismiss = { newInvite = false },
            )
        }
        invitation?.let { inv ->
            SecretDialog(
                title = str(R.string.admin_invite_code),
                secret = inv.token,
                note = str(R.string.admin_invite_note),
                onDismiss = vm::invitationShown,
                qrLink = remember(inv.token) { vm.invitationLink(inv.token) },
            )
        }
    }
}

@Composable
private fun GroupSettingsCard(group: GroupDto, currencies: List<CurrencyDto>, busy: Boolean, onSave: (String, String) -> Unit) {
    var name by rememberSaveable(group.id) { mutableStateOf(group.name) }
    var currency by rememberSaveable(group.id) { mutableStateOf(group.currency) }
    var pickCurrency by rememberSaveable { mutableStateOf(false) }
    val changed = name.trim() != group.name || currency != group.currency
    AdminCard(str(R.string.admin_collection_settings)) {
        OutlinedTextField(name, { name = it }, label = { Text(str(R.string.collections_name)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
        val label = currencies.firstOrNull { it.code == currency }?.let { "${it.code} – ${it.name}" } ?: currency
        Text(str(R.string.admin_currency), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        OutlinedButton(onClick = { pickCurrency = true }, enabled = currencies.isNotEmpty(), modifier = Modifier.fillMaxWidth()) {
            Text(label, modifier = Modifier.weight(1f))
            Icon(Icons.Outlined.ArrowDropDown, null)
        }
        Button(onClick = { onSave(name, currency) }, enabled = !busy && changed && name.isNotBlank()) { Text(str(R.string.common_save)) }
    }
    if (pickCurrency) {
        CurrencyPicker(
            currencies = currencies,
            onPick = {
                currency = it
                pickCurrency = false
            },
            onDismiss = { pickCurrency = false },
        )
    }
}

@Composable
private fun CurrencyPicker(currencies: List<CurrencyDto>, onPick: (String) -> Unit, onDismiss: () -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    val q = query.normalizedForSearch()
    val filtered = currencies.filter {
        q.isEmpty() || it.code.normalizedForSearch().contains(q) || it.name.normalizedForSearch().contains(q) ||
            it.local.normalizedForSearch().contains(q)
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(str(R.string.admin_currency)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    query, { query = it },
                    leadingIcon = { Icon(Icons.Outlined.Search, null) },
                    placeholder = { Text(str(R.string.admin_currency_search)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                LazyColumn(Modifier.heightIn(max = 360.dp)) {
                    items(filtered, key = { it.code }) { c ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth().clickable { onPick(c.code) }.padding(vertical = 10.dp),
                        ) {
                            Text(c.code, style = MaterialTheme.typography.titleSmall, modifier = Modifier.width(52.dp))
                            Text("${c.name} (${c.symbol})", style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(str(R.string.common_cancel)) } },
    )
}

@Composable
private fun NewInvitationDialog(onCreate: (uses: Int, days: Int) -> Unit, onDismiss: () -> Unit) {
    var uses by rememberSaveable { mutableStateOf("1") }
    val dayOptions = listOf(1, 7, 30)
    var selected by rememberSaveable { mutableIntStateOf(1) }
    val usesValue = uses.trim().toIntOrNull()?.takeIf { it in 1..100 }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(str(R.string.admin_new_invite)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    uses, { uses = it },
                    label = { Text(str(R.string.admin_invite_uses)) },
                    singleLine = true,
                    isError = usesValue == null,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(str(R.string.admin_valid_for), style = MaterialTheme.typography.labelLarge)
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    dayOptions.forEachIndexed { i, d ->
                        SegmentedButton(
                            selected = selected == i,
                            onClick = { selected = i },
                            shape = SegmentedButtonDefaults.itemShape(i, dayOptions.size),
                        ) { Text(plural(R.plurals.admin_days, d)) }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onCreate(usesValue ?: 1, dayOptions[selected]) }, enabled = usesValue != null) { Text(str(R.string.common_create)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(str(R.string.common_cancel)) } },
    )
}
