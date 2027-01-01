// SPDX-FileCopyrightText: 2027 HomeBox Android Client contributors
// SPDX-License-Identifier: AGPL-3.0-or-later

package pl.homebox.client.ui.settings

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import pl.homebox.client.R
import pl.homebox.client.util.AppLanguage
import pl.homebox.client.util.str

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun LanguagePicker(onSelect: (AppLanguage) -> Unit) {
    var open by remember { mutableStateOf(false) }
    var selected by remember(LocalConfiguration.current) { mutableStateOf(AppLanguage.current()) }
    val system = str(R.string.settings_language_system)
    fun label(value: AppLanguage) = if (value == AppLanguage.SYSTEM) system else value.name
    OutlinedButton(onClick = { open = true }, modifier = Modifier.fillMaxWidth()) {
        Text(str(R.string.settings_language), Modifier.weight(1f))
        Text(label(selected), Modifier.weight(1f, fill = false))
        Text("  ›")
    }
    if (!open) return
    ModalBottomSheet(onDismissRequest = { open = false }) {
        var query by remember { mutableStateOf("") }
        Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp).imePadding()) {
            Text(str(R.string.settings_language), style = MaterialTheme.typography.titleLarge)
            if (AppLanguage.available.size > 8) {
                OutlinedTextField(
                    value = query, onValueChange = { query = it }, singleLine = true,
                    modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp), shape = CircleShape,
                    label = { Text(str(R.string.settings_language_search)) },
                )
            }
            val choices = listOf(AppLanguage.SYSTEM) + AppLanguage.available.filter {
                label(it).contains(query.trim(), ignoreCase = true) ||
                    it.tag.orEmpty().startsWith(query.trim(), ignoreCase = true)
            }
            LazyColumn(Modifier.selectableGroup()) {
                items(choices, key = { it.tag ?: "system" }) { option ->
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 52.dp)
                            .selectable(selected == option, role = Role.RadioButton) {
                                open = false
                                if (option != selected) {
                                    selected = option
                                    onSelect(option)
                                }
                            },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected == option, onClick = null)
                        Text(label(option), Modifier.padding(start = 16.dp))
                    }
                }
            }
        }
    }
}
