// SPDX-FileCopyrightText: 2026 HomeBox Android Client contributors
// SPDX-License-Identifier: AGPL-3.0-or-later

package pl.homebox.client.ui.navigation

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.unit.Dp
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource

@Composable
internal fun Modifier.headerFade(): Modifier {
    val surface = MaterialTheme.colorScheme.surface
    return background(
        Brush.verticalGradient(
            0f to surface,
            0.28f to surface.copy(alpha = 0.98f),
            0.42f to surface.copy(alpha = 0.90f),
            0.68f to surface.copy(alpha = 0.38f),
            1f to surface.copy(alpha = 0f),
        )
    )
}

@Composable
internal fun FloatingHeader(
    title: String,
    haze: HazeState,
    subtitle: String? = null,
    leading: @Composable () -> Unit = {},
    trailing: @Composable () -> Unit = {},
) {
    Row(
        Modifier.fillMaxWidth().headerFade()
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
            .padding(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        leading()
        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
            if (title.isNotEmpty()) Column(
                Modifier.glass(haze).heightIn(min = 48.dp)
                    .padding(horizontal = 18.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.Center,
            ) {
                Text(title, style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                subtitle?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
        trailing()
    }
}

// Tylko górny odstęp przewija się z treścią. Dolny pasek zachowuje miejsce na przyciski zapisu.
@Composable
internal fun Modifier.scrollUnderHeader(padding: PaddingValues, scroll: ScrollState, haze: HazeState): Modifier {
    val direction = LocalLayoutDirection.current
    return padding(
        start = padding.calculateStartPadding(direction),
        end = padding.calculateEndPadding(direction),
        bottom = padding.calculateBottomPadding(),
    ).hazeSource(haze).verticalScroll(scroll).padding(top = padding.calculateTopPadding())
}

// Lista przewija się pod nagłówkiem. Wskaźnik odświeżania i puste widoki pozostają poniżej.
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun HeaderRefreshBox(
    padding: PaddingValues,
    hasContent: Boolean,
    refreshing: Boolean,
    onRefresh: () -> Unit,
    content: @Composable (Dp) -> Unit,
) {
    val pull = rememberPullToRefreshState()
    val top = padding.calculateTopPadding()
    val direction = LocalLayoutDirection.current
    PullToRefreshBox(
        state = pull,
        isRefreshing = refreshing,
        onRefresh = onRefresh,
        indicator = {
            Box(Modifier.align(Alignment.TopCenter).padding(top = if (hasContent) top else 0.dp)) {
                PullToRefreshDefaults.Indicator(isRefreshing = refreshing, state = pull)
            }
        },
        modifier = Modifier.fillMaxSize().padding(
            start = padding.calculateStartPadding(direction),
            end = padding.calculateEndPadding(direction),
            top = if (hasContent) 0.dp else top,
        ),
    ) { content(top) }
}
