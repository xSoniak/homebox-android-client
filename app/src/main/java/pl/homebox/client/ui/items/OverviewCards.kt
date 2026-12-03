// SPDX-FileCopyrightText: 2026 HomeBox Android Client contributors
// SPDX-License-Identifier: AGPL-3.0-or-later

package pl.homebox.client.ui.items

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Payments
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import pl.homebox.client.R
import pl.homebox.client.data.repository.ValueOverview
import pl.homebox.client.domain.model.MaintenanceDue
import pl.homebox.client.util.formatMoney
import pl.homebox.client.util.plural
import pl.homebox.client.util.str

/** Karty nad listą przedmiotów (każdą można wyłączyć w Ustawieniach). */
@Composable
fun OverviewCards(
    state: OverviewState,
    onOpenMaintenance: () -> Unit,
    onShowLocation: (id: String, name: String) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier.padding(horizontal = 4.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        state.due?.let { MaintenanceDueCard(it, onOpenMaintenance) }
        state.values?.let { ValueCard(it, onShowLocation) }
    }
}

@Composable
private fun MaintenanceDueCard(due: MaintenanceDue, onClick: () -> Unit) {
    val urgent = due.overdue > 0
    Card(
        onClick = onClick,
        colors = if (urgent) {
            CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.errorContainer,
                contentColor = MaterialTheme.colorScheme.onErrorContainer,
            )
        } else {
            CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer, contentColor = MaterialTheme.colorScheme.onTertiaryContainer)
        },
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Outlined.Build, null, Modifier.size(20.dp))
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(str(R.string.maintenance_title), style = MaterialTheme.typography.labelLarge)
                val parts = buildList {
                    if (due.overdue > 0) add(plural(R.plurals.maintenance_overdue, due.overdue, due.overdue))
                    if (due.soon > 0) add(plural(R.plurals.maintenance_soon, due.soon, due.soon))
                }
                Text(parts.joinToString(" · "), style = MaterialTheme.typography.bodyMedium)
            }
            Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, null)
        }
    }
}

@Composable
private fun ValueCard(overview: ValueOverview, onShowLocation: (String, String) -> Unit) {
    val summary = overview.summary
    var expanded by rememberSaveable { mutableStateOf(false) }
    val canExpand = summary.topLocations.isNotEmpty()
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
        modifier = Modifier.fillMaxWidth().animateContentSize(),
    ) {
        Column {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(enabled = canExpand) { expanded = !expanded }
                    .padding(horizontal = 16.dp, vertical = 12.dp),
            ) {
                Icon(Icons.Outlined.Payments, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(str(R.string.value_title), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(formatMoney(summary.total, overview.currency), style = MaterialTheme.typography.titleLarge)
                    Text(
                        plural(R.plurals.value_items, summary.items, summary.items) + " · " +
                            plural(R.plurals.value_priced, summary.priced, summary.priced),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (canExpand) {
                    Icon(
                        if (expanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                        str(if (expanded) R.string.value_collapse else R.string.value_expand),
                    )
                }
            }
            if (expanded && canExpand) {
                val max = summary.topLocations.maxOf { it.total }.coerceAtLeast(0.01)
                Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(str(R.string.value_top_locations), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    summary.topLocations.forEach { loc ->
                        Column(
                            Modifier
                                .fillMaxWidth()
                                .clickable { onShowLocation(loc.id, loc.name) }
                                .padding(vertical = 4.dp),
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(loc.name, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                                Text(formatMoney(loc.total, overview.currency), style = MaterialTheme.typography.bodyMedium)
                            }
                            LinearProgressIndicator(
                                progress = { (loc.total / max).toFloat() },
                                drawStopIndicator = {},
                                modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}
