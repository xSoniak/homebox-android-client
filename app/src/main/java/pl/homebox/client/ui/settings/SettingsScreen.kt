// SPDX-FileCopyrightText: 2026 HomeBox Android Client contributors
// SPDX-License-Identifier: AGPL-3.0-or-later

package pl.homebox.client.ui.settings

import androidx.core.content.edit
import pl.homebox.client.ui.lab.labPrefs

import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.semantics.Role

import pl.homebox.client.util.plural
import pl.homebox.client.util.str
import pl.homebox.client.R
import pl.homebox.client.ui.components.LocalNetworkWarning
import pl.homebox.client.ui.components.rememberLocalNetworkRequester
import android.os.Build
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material.icons.outlined.AdminPanelSettings
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material.icons.outlined.CloudDownload
import androidx.compose.material.icons.outlined.Dns
import androidx.compose.material.icons.outlined.NetworkCheck
import androidx.compose.material.icons.outlined.WifiTethering
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import dev.chrisbanes.haze.rememberHazeState
import pl.homebox.client.ui.navigation.FloatingHeader
import pl.homebox.client.ui.navigation.scrollUnderHeader
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import pl.homebox.client.BuildConfig
import pl.homebox.client.data.local.ThemeMode
import pl.homebox.client.data.remote.ServerSlot
import pl.homebox.client.ui.components.WarningBanner
import pl.homebox.client.ui.login.TestResultText
import pl.homebox.client.ui.navigation.LocalFloatingBarPadding
import pl.homebox.client.util.AppLanguage
import pl.homebox.client.util.formatDateTime

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    onOpenAdmin: () -> Unit,
    onOpenMaintenance: () -> Unit = {},
    viewModel: SettingsViewModel = hiltViewModel(),
) {
    val server by viewModel.server.collectAsStateWithLifecycle()
    val localNetwork = rememberLocalNetworkRequester()
    val appearance by viewModel.appearance.collectAsStateWithLifecycle()
    val rememberPassword by viewModel.rememberPassword.collectAsStateWithLifecycle()
    val compressPhotos by viewModel.compressPhotos.collectAsStateWithLifecycle()
    val backgroundSync by viewModel.backgroundSync.collectAsStateWithLifecycle()
    val showValueSummary by viewModel.showValueSummary.collectAsStateWithLifecycle()
    val showMaintenance by viewModel.showMaintenance.collectAsStateWithLifecycle()
    val username by viewModel.username.collectAsStateWithLifecycle()
    val apiKeySession by viewModel.apiKeySession.collectAsStateWithLifecycle()
    val active by viewModel.activeServer.collectAsStateWithLifecycle()
    val serverVersion by viewModel.serverVersion.collectAsStateWithLifecycle()
    val language by viewModel.language.collectAsStateWithLifecycle()
    val offlineStats by viewModel.offlineStats.collectAsStateWithLifecycle()
    val download by viewModel.download.collectAsStateWithLifecycle()
    val downloadMessage by viewModel.downloadMessage.collectAsStateWithLifecycle()
    val pendingCount by viewModel.pendingCount.collectAsStateWithLifecycle()
    var confirmLogout by remember { mutableStateOf(false) }

    val headerHaze = rememberHazeState()
    Scaffold(
        topBar = { FloatingHeader(str(R.string.nav_settings), headerHaze) },
        contentWindowInsets = WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal),
    ) { padding ->
        Box(
            Modifier.fillMaxSize().imePadding().scrollUnderHeader(padding, rememberScrollState(), headerHaze),
            contentAlignment = Alignment.TopCenter,
        ) {
            Column(
                Modifier
                    .widthIn(max = 640.dp)
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 16.dp + LocalFloatingBarPadding.current),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                SettingsSection(str(R.string.login_server)) {
                    active?.let {
                        val which = if (it.slot == ServerSlot.PRIMARY) str(R.string.settings_using_primary) else str(R.string.settings_using_secondary)
                        Text(
                            which + (it.url?.let { u -> "\n$u" } ?: ""),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                    OutlinedTextField(
                        value = server.primary,
                        onValueChange = viewModel::onPrimaryChange,
                        label = { Text(str(R.string.server_primary)) },
                        leadingIcon = { Icon(Icons.Outlined.Dns, null) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Next),
                        supportingText = { TestResultText(server.primaryTest, str(R.string.settings_primary_hint)) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = server.secondary,
                        onValueChange = viewModel::onSecondaryChange,
                        label = { Text(str(R.string.server_secondary)) },
                        leadingIcon = { Icon(Icons.Outlined.WifiTethering, null) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Done),
                        supportingText = { TestResultText(server.secondaryTest, str(R.string.server_secondary_hint)) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    if (server.insecureWarning) {
                        WarningBanner(str(R.string.settings_insecure))
                    }
                    val serverUrls = listOf(server.primary, server.secondary)
                    LocalNetworkWarning(localNetwork, serverUrls)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { localNetwork.run(serverUrls, viewModel::testConnections) }, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Outlined.NetworkCheck, null)
                            Spacer(Modifier.size(6.dp))
                            Text(str(R.string.settings_test))
                        }
                        Button(onClick = { localNetwork.run(serverUrls, viewModel::saveServers) }, enabled = server.dirty, modifier = Modifier.weight(1f)) {
                            Text(str(R.string.common_save))
                        }
                    }
                    server.saveMessage?.let { Text(it, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.bodySmall) }
                    server.saveError?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
                }

                SettingsSection(str(R.string.settings_appearance)) {
                    Text(str(R.string.settings_language), style = MaterialTheme.typography.bodyMedium)
                    // Nazwy języków zawsze w ich własnym języku (jak w systemie).
                    val languages = listOf(
                        AppLanguage.SYSTEM to str(R.string.settings_language_system),
                        AppLanguage.POLISH to "Polski",
                        AppLanguage.ENGLISH to "English",
                    )
                    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                        languages.forEachIndexed { index, (lang, label) ->
                            SegmentedButton(
                                selected = language == lang,
                                onClick = { viewModel.setLanguage(lang) },
                                shape = SegmentedButtonDefaults.itemShape(index, languages.size),
                            ) { Text(label) }
                        }
                    }
                    Text(str(R.string.settings_theme), style = MaterialTheme.typography.bodyMedium)
                    val modes = listOf(
                        ThemeMode.SYSTEM to str(R.string.settings_language_system),
                        ThemeMode.LIGHT to str(R.string.settings_theme_light),
                        ThemeMode.DARK to str(R.string.settings_theme_dark),
                    )
                    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                        modes.forEachIndexed { index, (mode, label) ->
                            SegmentedButton(
                                selected = appearance.themeMode == mode,
                                onClick = { viewModel.setThemeMode(mode) },
                                shape = SegmentedButtonDefaults.itemShape(index, modes.size),
                            ) { Text(label) }
                        }
                    }
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        SwitchRow(
                            title = str(R.string.settings_dynamic),
                            subtitle = str(R.string.settings_dynamic_hint),
                            checked = appearance.dynamicColor,
                            onCheckedChange = viewModel::setDynamicColor,
                        )
                    }
                }

                SettingsSection(str(R.string.settings_features)) {
                    SwitchRow(
                        title = str(R.string.settings_value_summary),
                        subtitle = str(R.string.settings_value_summary_hint),
                        checked = showValueSummary,
                        onCheckedChange = viewModel::setShowValueSummary,
                    )
                    SwitchRow(
                        title = str(R.string.settings_maintenance),
                        subtitle = str(R.string.settings_maintenance_hint),
                        checked = showMaintenance,
                        onCheckedChange = viewModel::setShowMaintenance,
                    )
                    if (showMaintenance) {
                        OutlinedButton(onClick = onOpenMaintenance, modifier = Modifier.fillMaxWidth()) {
                            Icon(Icons.Outlined.Build, null)
                            Spacer(Modifier.size(6.dp))
                            Text(str(R.string.settings_maintenance_open))
                        }
                    }
                }

                SettingsSection(str(R.string.lab_title)) {
                    val prefs = androidx.compose.ui.platform.LocalContext.current.labPrefs()
                    var enabled by remember { mutableStateOf(prefs.getBoolean("enabled", false)) }
                    SwitchRow(str(R.string.lab_batch), str(R.string.lab_info), enabled) {
                        enabled = it
                        prefs.edit { putBoolean("enabled", it) }
                    }
                }
                SettingsSection(str(R.string.edit_photos)) {
                    SwitchRow(
                        title = str(R.string.settings_compress),
                        subtitle = str(R.string.settings_compress_hint),
                        checked = compressPhotos,
                        onCheckedChange = viewModel::setCompressPhotos,
                    )
                }

                SettingsSection(str(R.string.offline_mode)) {
                    Text(
                        str(R.string.settings_offline_intro),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    SwitchRow(
                        title = str(R.string.settings_background_sync),
                        subtitle = str(if (backgroundSync) R.string.settings_background_sync_on else R.string.settings_background_sync_off),
                        checked = backgroundSync,
                        onCheckedChange = viewModel::setBackgroundSync,
                    )
                    offlineStats?.let { st ->
                        Text(
                            str(R.string.settings_offline_stats, st.entities, st.details) + "\n" +
                                (st.lastSnapshot?.let { str(R.string.settings_offline_updated, formatDateTime(it)) } ?: str(R.string.settings_offline_never)),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                    val d = download
                    if (d != null) {
                        Text(
                            d.stage + if (d.total > 0) " ${d.done}/${d.total}" else "",
                            style = MaterialTheme.typography.bodySmall,
                        )
                        if (d.total > 0) {
                            LinearProgressIndicator(progress = { d.done.toFloat() / d.total }, modifier = Modifier.fillMaxWidth())
                        } else {
                            LinearProgressIndicator(Modifier.fillMaxWidth())
                        }
                    } else {
                        OutlinedButton(onClick = viewModel::downloadAll, modifier = Modifier.fillMaxWidth()) {
                            Icon(Icons.Outlined.CloudDownload, null)
                            Spacer(Modifier.size(6.dp))
                            Text(str(R.string.settings_download_all))
                        }
                        Text(
                            str(R.string.settings_download_hint),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    downloadMessage?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary) }
                }

                SettingsSection(str(R.string.settings_admin)) {
                    Text(
                        str(R.string.settings_admin_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Button(onClick = onOpenAdmin, modifier = Modifier.fillMaxWidth()) {
                        Icon(Icons.Outlined.AdminPanelSettings, null)
                        Spacer(Modifier.size(6.dp))
                        Text(str(R.string.settings_admin_open))
                    }
                }

                SettingsSection(str(R.string.login_account)) {
                    username?.let { Text(str(R.string.settings_signed_in_as, it), style = MaterialTheme.typography.bodyMedium) }
                    if (apiKeySession) {
                        Text(
                            str(R.string.settings_api_key_session),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else {
                        SwitchRow(
                            title = str(R.string.remember_password),
                            subtitle = str(R.string.settings_remember_hint),
                            checked = rememberPassword,
                            onCheckedChange = viewModel::setRememberPassword,
                        )
                    }
                    OutlinedButton(onClick = { confirmLogout = true }, modifier = Modifier.fillMaxWidth()) {
                        Icon(Icons.AutoMirrored.Outlined.Logout, null)
                        Spacer(Modifier.size(6.dp))
                        Text(str(R.string.settings_logout))
                    }
                }

                SettingsSection(str(R.string.settings_about)) {
                    Text(str(R.string.settings_app_version, BuildConfig.VERSION_NAME), style = MaterialTheme.typography.bodyMedium)
                    Text(str(R.string.settings_server_version, serverVersion ?: "—"), style = MaterialTheme.typography.bodyMedium)
                    Text(
                        str(R.string.settings_license),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }

    if (confirmLogout) {
        AlertDialog(
            onDismissRequest = { confirmLogout = false },
            title = { Text(str(R.string.settings_logout_title)) },
            text = {
                Text(
                    str(R.string.settings_logout_text) +
                        if (pendingCount > 0) "\n\n" + plural(R.plurals.settings_logout_pending, pendingCount) else ""
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    confirmLogout = false
                    viewModel.logout()
                }) { Text(str(R.string.settings_logout)) }
            },
            dismissButton = { TextButton(onClick = { confirmLogout = false }) { Text(str(R.string.common_cancel)) } },
        )
    }
}

@Composable
private fun SettingsSection(title: String, content: @Composable ColumnScope.() -> Unit) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
            content()
        }
    }
}

@Composable
private fun SwitchRow(title: String, subtitle: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    // Cały wiersz przełącza opcję (nie tylko sam przełącznik).
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .toggleable(value = checked, role = Role.Switch, onValueChange = onCheckedChange),
    ) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = null)
    }
}
