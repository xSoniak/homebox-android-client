// SPDX-FileCopyrightText: 2026 HomeBox Android Client contributors
// SPDX-License-Identifier: AGPL-3.0-or-later

package pl.homebox.client.ui.move

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.DriveFileMove
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import pl.homebox.client.R
import pl.homebox.client.util.plural
import pl.homebox.client.util.str

/**
 * Tryb „wybierz miejsce docelowe”: po wybraniu „Przenieś” zaznaczone obiekty czekają tutaj,
 * a użytkownik przechodzi po lokalizacjach do docelowego pudełka/pomieszczenia
 * i zatwierdza przyciskiem „Przenieś tutaj” u góry ekranu szczegółów.
 * Stan przetrwa obrót ekranu (rememberSaveable w MainScaffold).
 */
@Stable
class MoveMode(initial: List<String> = emptyList()) {
    var ids: List<String> by mutableStateOf(initial)
        private set

    val isActive: Boolean get() = ids.isNotEmpty()

    fun start(ids: List<String>) {
        this.ids = ids.distinct()
    }

    fun finish() {
        ids = emptyList()
    }

    companion object {
        val Saver: Saver<MoveMode, Any> = listSaver(save = { it.ids }, restore = { MoveMode(it) })
    }
}

/** Tryb przenoszenia udostępniony wszystkim ekranom (null tylko w podglądach). */
val LocalMoveMode = staticCompositionLocalOf<MoveMode?> { null }

/** Pasek u góry aplikacji: „Przenoszenie 3 obiektów – wybierz miejsce” + Anuluj. */
@Composable
fun MoveBanner(count: Int, onCancel: () -> Unit, modifier: Modifier = Modifier) {
    Surface(
        color = MaterialTheme.colorScheme.primaryContainer,
        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        modifier = modifier.fillMaxWidth(),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(start = 16.dp, end = 8.dp, top = 4.dp, bottom = 4.dp),
        ) {
            Icon(Icons.AutoMirrored.Outlined.DriveFileMove, null, Modifier.size(20.dp))
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(plural(R.plurals.move_banner_title, count), style = MaterialTheme.typography.labelLarge)
                Text(str(R.string.move_banner_hint), style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            TextButton(onClick = onCancel) { Text(str(R.string.common_cancel)) }
        }
    }
}

/**
 * Duży przycisk „Przenieś tutaj” pod tytułem ekranu szczegółów pudełka/lokalizacji.
 * Celowo u góry – żeby nie kliknąć go przypadkiem podczas przewijania.
 * [blockedReason] != null – tu nie można przenieść (np. pudełko do samego siebie).
 */
@Composable
fun MoveHereBar(targetName: String, blockedReason: String?, moving: Boolean, onMove: () -> Unit) {
    Surface(color = MaterialTheme.colorScheme.surfaceContainer, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            if (blockedReason != null) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.Block, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.error)
                    Spacer(Modifier.width(8.dp))
                    Text(blockedReason, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                }
            } else {
                Button(onClick = onMove, enabled = !moving, modifier = Modifier.fillMaxWidth()) {
                    if (moving) {
                        CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                    } else {
                        Icon(Icons.AutoMirrored.Outlined.DriveFileMove, null, Modifier.size(18.dp))
                    }
                    Spacer(Modifier.width(8.dp))
                    Text(str(R.string.move_here, targetName), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}
