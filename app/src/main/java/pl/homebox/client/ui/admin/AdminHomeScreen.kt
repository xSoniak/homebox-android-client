// SPDX-FileCopyrightText: 2026 HomeBox Android Client contributors
// SPDX-License-Identifier: AGPL-3.0-or-later

package pl.homebox.client.ui.admin

import pl.homebox.client.ui.navigation.glass
import androidx.compose.foundation.layout.size
import pl.homebox.client.util.str
import pl.homebox.client.R
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material.icons.outlined.Category
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Sell
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import pl.homebox.client.data.remote.dto.GroupDto
import pl.homebox.client.data.remote.dto.GroupStatisticsDto
import pl.homebox.client.data.remote.dto.UserSelfDto
import pl.homebox.client.data.repository.AdminLock
import pl.homebox.client.data.repository.AdminRepository
import javax.inject.Inject

data class AdminOverview(val user: UserSelfDto, val group: GroupDto, val stats: GroupStatisticsDto)

@HiltViewModel
class AdminHomeViewModel @Inject constructor(
    private val repo: AdminRepository,
    lock: AdminLock,
) : AdminViewModel(lock) {
    private val _overview = MutableStateFlow<AdminOverview?>(null)
    val overview: StateFlow<AdminOverview?> = _overview.asStateFlow()

    override suspend fun reload() = coroutineScope {
        val user = async { repo.self() }
        val group = async { repo.group() }
        val stats = async { repo.statistics() }
        _overview.value = AdminOverview(user.await(), group.await(), stats.await())
    }
}

/** Ekran główny administracji: podsumowanie i lista sekcji (jak zakładki na stronie). */
@Composable
fun AdminHomeScreen(
    onBack: () -> Unit,
    onOpen: (AdminSection) -> Unit,
    lockVm: AdminLockViewModel = hiltViewModel(),
) {
    AdminScaffold(
        title = str(R.string.admin_title),
        onBack = onBack,
        lockVm = lockVm,
        actions = { haze ->
            IconButton(modifier = Modifier.size(48.dp).glass(haze), onClick = {
                lockVm.lockNow()
                onBack()
            }) { Icon(Icons.Outlined.Lock, str(R.string.admin_lock)) }
        },
    ) { top ->
        val vm: AdminHomeViewModel = hiltViewModel()
        val overview by vm.overview.collectAsStateWithLifecycle()
        AdminContent(vm, top) {
            overview?.let { o ->
                AdminCard(str(R.string.admin_server_card)) {
                    InfoLine(str(R.string.admin_user), "${o.user.name} (${o.user.email})")
                    InfoLine(str(R.string.admin_collection), "${o.group.name} · ${o.group.currency}")
                    InfoLine(str(R.string.nav_items), o.stats.totalItems.toString())
                    InfoLine(str(R.string.nav_locations), o.stats.totalLocations.toString())
                    InfoLine(str(R.string.common_tags), o.stats.totalTags.toString())
                    InfoLine(str(R.string.admin_users), o.stats.totalUsers.toString())
                }
            }
            AdminCard(str(R.string.admin_server_settings)) {
                SectionRow(Icons.Outlined.Person, AdminSection.ACCOUNT, str(R.string.admin_account_sub)) { onOpen(AdminSection.ACCOUNT) }
                SectionRow(Icons.Outlined.Groups, AdminSection.COLLECTION, str(R.string.admin_collection_sub)) { onOpen(AdminSection.COLLECTION) }
                SectionRow(Icons.Outlined.NotificationsActive, AdminSection.NOTIFIERS, str(R.string.admin_notifiers_sub)) { onOpen(AdminSection.NOTIFIERS) }
                SectionRow(Icons.Outlined.Category, AdminSection.TYPES, str(R.string.admin_types_sub)) { onOpen(AdminSection.TYPES) }
                SectionRow(Icons.Outlined.Sell, AdminSection.TAGS, str(R.string.admin_tags_sub)) { onOpen(AdminSection.TAGS) }
                SectionRow(Icons.Outlined.Build, AdminSection.TOOLS, str(R.string.admin_tools_sub)) { onOpen(AdminSection.TOOLS) }
            }
        }
    }
}

@Composable
private fun SectionRow(icon: ImageVector, section: AdminSection, subtitle: String, onClick: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 10.dp),
    ) {
        Icon(icon, null, tint = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(section.title, style = MaterialTheme.typography.bodyLarge)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.outline)
    }
}
