// SPDX-FileCopyrightText: 2026 HomeBox Android Client contributors
// SPDX-License-Identifier: AGPL-3.0-or-later

package pl.homebox.client.ui.labels

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.TextButton
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import pl.homebox.client.domain.model.LabelSize
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.ui.draw.shadow
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.CloudUpload
import androidx.compose.material.icons.outlined.Print
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import pl.homebox.client.R
import pl.homebox.client.domain.model.LabelFormat

/**
 * Panel „Etykiety do druku” dla obiektów [ids]: wybór formatu, podgląd pierwszej strony,
 * drukowanie (systemowe okno druku, także „Zapisz jako PDF”) albo udostępnienie pliku PDF.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LabelSheet(
    ids: List<String>,
    onDismiss: () -> Unit,
    vm: LabelsViewModel = hiltViewModel(),
) {
    val state by vm.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    LaunchedEffect(ids) { vm.open(ids) }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            Modifier
                .fillMaxWidth()
                // Stała wysokość od pierwszego pomiaru pozwala otworzyć półpanel już podczas ładowania.
                .fillMaxHeight()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column {
                Text(stringResource(R.string.labels_title), style = MaterialTheme.typography.titleLarge)
                if (!state.loading) {
                    val summary = buildList {
                        add(pluralStringResource(R.plurals.labels_count, state.count, state.count))
                        if (state.pages > 0) add(pluralStringResource(R.plurals.labels_pages, state.pages, state.pages))
                    }
                    Text(
                        summary.joinToString(" · "),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            if (state.skippedLocal > 0) {
                Surface(
                    color = MaterialTheme.colorScheme.tertiaryContainer,
                    contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                    shape = MaterialTheme.shapes.medium,
                ) {
                    Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Outlined.CloudUpload, null, Modifier.size(20.dp))
                        Spacer(Modifier.width(10.dp))
                        Text(
                            pluralStringResource(R.plurals.labels_skipped_local, state.skippedLocal, state.skippedLocal),
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
            }
            state.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }

            if (state.loading) {
                Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                return@Column
            }
            if (state.count == 0) {
                Text(stringResource(R.string.labels_nothing), style = MaterialTheme.typography.bodyMedium)
                Spacer(Modifier.size(16.dp))
                return@Column
            }

            Text(stringResource(R.string.labels_format), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
            Column {
                LabelFormat.entries.forEach { format ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth().clickable { vm.setFormat(format) }.padding(vertical = 2.dp),
                    ) {
                        RadioButton(selected = format == state.format, onClick = null)
                        Spacer(Modifier.width(10.dp))
                        Text(format.title, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }

            if (state.format.plain) {
                Text(stringResource(R.string.labels_size), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    LabelSize.entries.forEach { size ->
                        FilterChip(
                            selected = state.items.all { it.size == size },
                            onClick = { vm.setSize(size) },
                            label = { Text(size.title) },
                        )
                    }
                }
            }

            Stepper(
                title = stringResource(if (state.items.size > 1) R.string.labels_copies_each else R.string.labels_copies),
                subtitle = null,
                value = state.copies,
                min = 1,
                onChange = vm::setCopies,
            )

            // Kilka różnych obiektów: kopie (i rozmiar) można ustawić osobno dla każdego.
            if (state.items.size > 1) {
                var perItem by rememberSaveable { mutableStateOf(false) }
                TextButton(onClick = { perItem = !perItem }) {
                    Icon(if (perItem) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.labels_per_item, state.items.size))
                }
                if (perItem) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        state.items.forEach { item ->
                            ItemRow(
                                item = item,
                                showSize = state.format.plain,
                                onCopies = { vm.setItemCopies(item.id, it) },
                                onSize = { vm.setItemSize(item.id, it) },
                            )
                        }
                    }
                }
            }

            if (state.format.isSheet) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(R.string.labels_skip), style = MaterialTheme.typography.bodyMedium)
                        Text(
                            stringResource(R.string.labels_skip_hint),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    FilledTonalIconButton(onClick = { vm.setSkip(state.skip - 1) }, enabled = state.skip > 0, modifier = Modifier.size(36.dp)) {
                        Icon(Icons.Outlined.Remove, stringResource(R.string.detail_qty_decrease), Modifier.size(18.dp))
                    }
                    Text(state.skip.toString(), style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(horizontal = 12.dp))
                    FilledTonalIconButton(
                        onClick = { vm.setSkip(state.skip + 1) },
                        enabled = state.skip < state.format.perPage - 1,
                        modifier = Modifier.size(36.dp),
                    ) {
                        Icon(Icons.Outlined.Add, stringResource(R.string.detail_qty_increase), Modifier.size(18.dp))
                    }
                }
            }

            SwitchRow(
                title = stringResource(R.string.labels_frames),
                subtitle = stringResource(R.string.labels_frames_hint),
                checked = state.frames,
                onChange = vm::setFrames,
            )
            SwitchRow(
                title = stringResource(R.string.labels_full_url),
                subtitle = if (state.fullUrl && state.baseUrl != null) {
                    stringResource(R.string.labels_full_url_on, state.baseUrl!!)
                } else {
                    stringResource(R.string.labels_full_url_off)
                },
                checked = state.fullUrl && state.baseUrl != null,
                enabled = state.baseUrl != null,
                onChange = vm::setFullUrl,
            )

            Text(stringResource(R.string.labels_preview), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
            // Szare tło i biała kartka – widać, gdzie na stronie leżą etykiety.
            Surface(
                shape = MaterialTheme.shapes.small,
                color = MaterialTheme.colorScheme.surfaceContainerHighest,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Box(Modifier.heightIn(min = 120.dp).padding(12.dp), contentAlignment = Alignment.Center) {
                    state.preview?.let { bitmap ->
                        Image(
                            bitmap,
                            contentDescription = stringResource(R.string.labels_preview),
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .heightIn(max = 340.dp)
                                .aspectRatio(bitmap.width.toFloat() / bitmap.height)
                                .shadow(2.dp)
                                .background(Color.White),
                        )
                    }
                    if (state.generating) CircularProgressIndicator(Modifier.size(32.dp))
                }
            }

            val file = state.file
            val ready = file != null && !state.generating
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp)) {
                OutlinedButton(onClick = { file?.let { shareLabels(context, it) } }, enabled = ready, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Outlined.Share, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.labels_share))
                }
                Button(onClick = { file?.let { printLabels(context, it, state.pages, state.format) } }, enabled = ready, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Outlined.Print, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.labels_print))
                }
            }
        }
    }
}

@Composable
private fun SwitchRow(title: String, subtitle: String, checked: Boolean, onChange: (Boolean) -> Unit, enabled: Boolean = true) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().clickable(enabled = enabled) { onChange(!checked) },
    ) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.bodyMedium)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = onChange, enabled = enabled)
    }
}

/** Wiersz „− N +” z opisem. */
@Composable
private fun Stepper(title: String, subtitle: String?, value: Int, min: Int, onChange: (Int) -> Unit, max: Int = 99) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyMedium)
            subtitle?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
        CountButtons(value, min, max, onChange)
    }
}

@Composable
private fun CountButtons(value: Int, min: Int, max: Int, onChange: (Int) -> Unit) {
    FilledTonalIconButton(onClick = { onChange(value - 1) }, enabled = value > min, modifier = Modifier.size(36.dp)) {
        Icon(Icons.Outlined.Remove, stringResource(R.string.detail_qty_decrease), Modifier.size(18.dp))
    }
    Text(value.toString(), style = MaterialTheme.typography.titleMedium, modifier = Modifier.widthIn(min = 40.dp).padding(horizontal = 8.dp), textAlign = TextAlign.Center)
    FilledTonalIconButton(onClick = { onChange(value + 1) }, enabled = value < max, modifier = Modifier.size(36.dp)) {
        Icon(Icons.Outlined.Add, stringResource(R.string.detail_qty_increase), Modifier.size(18.dp))
    }
}

/** Jedna etykieta na liście „Każda osobno”: nazwa, rozmiar (zwykła kartka) i liczba kopii (0 = pomiń). */
@Composable
private fun ItemRow(item: LabelItemUi, showSize: Boolean, onCopies: (Int) -> Unit, onSize: (LabelSize) -> Unit) {
    var sizeMenu by remember { mutableStateOf(false) }
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Text(
            item.name,
            style = MaterialTheme.typography.bodyMedium,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            color = if (item.copies == 0) MaterialTheme.colorScheme.outline else MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f),
        )
        if (showSize) {
            Box {
                TextButton(onClick = { sizeMenu = true }) { Text(item.size.title.substringBefore(' ')) }
                DropdownMenu(expanded = sizeMenu, onDismissRequest = { sizeMenu = false }) {
                    LabelSize.entries.forEach { size ->
                        DropdownMenuItem(
                            text = { Text(size.title) },
                            leadingIcon = { RadioButton(selected = size == item.size, onClick = null) },
                            onClick = {
                                sizeMenu = false
                                onSize(size)
                            },
                        )
                    }
                }
            }
        }
        CountButtons(item.copies, 0, 99, onCopies)
    }
}
