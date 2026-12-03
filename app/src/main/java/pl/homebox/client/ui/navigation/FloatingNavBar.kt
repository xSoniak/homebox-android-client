// SPDX-FileCopyrightText: 2026 HomeBox Android Client contributors
// SPDX-License-Identifier: AGPL-3.0-or-later

package pl.homebox.client.ui.navigation

import pl.homebox.client.util.str
import pl.homebox.client.R
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.annotation.StringRes
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeStyle
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeEffect

/** Wysokość (lub szerokość w poziomie) pływającej kapsuły. */
val FloatingBarSize: Dp = 64.dp

/** Odstęp kapsuły od krawędzi ekranu. */
val FloatingBarMargin: Dp = 12.dp

/**
 * Dolny odstęp, który ekrany doliczają na końcu przewijanej treści, żeby ostatni
 * element nie chował się pod pływającym paskiem ani pod paskiem gestów systemu.
 * Ekrany NIE dodają same dolnego insetu systemowego – treść ma sięgać krawędzi
 * ekranu i przewijać się pod szklaną kapsułą.
 */
val LocalFloatingBarPadding = staticCompositionLocalOf { 0.dp }

data class NavBarItem(
    @StringRes val labelRes: Int,
    val icon: ImageVector,
    val selectedIcon: ImageVector,
) {
    /** Odczytywane przy rysowaniu – po zmianie języka od razu w nowym. */
    val label: String get() = str(labelRes)
}

/** Styl „szkła”: rozmycie tła (Android 12+) z półprzezroczystym zabarwieniem. */
@Composable
private fun glassStyle(): HazeStyle {
    val colors = MaterialTheme.colorScheme
    return HazeStyle(
        backgroundColor = colors.surface,
        tints = listOf(HazeTint(colors.surfaceContainer.copy(alpha = 0.55f))),
        blurRadius = 24.dp,
        noiseFactor = 0.04f,
        // Na Androidzie < 12 (brak rozmycia) – mocniejsze, prawie kryjące tło.
        fallbackTint = HazeTint(colors.surfaceContainer.copy(alpha = 0.96f)),
    )
}

@Composable
private fun Modifier.glass(hazeState: HazeState): Modifier {
    val outline = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
    val style = glassStyle()
    return this
        .shadow(elevation = 10.dp, shape = CircleShape, ambientColor = Color.Black.copy(alpha = 0.25f), spotColor = Color.Black.copy(alpha = 0.25f))
        .clip(CircleShape)
        .hazeEffect(state = hazeState, style = style)
        .border(1.dp, outline, CircleShape)
}

/**
 * Pływający pasek nawigacji (pionowy układ telefonu): kapsuła z zakładkami
 * oraz osobny okrągły przycisk wyszukiwania po prawej.
 */
@Composable
fun FloatingBottomBar(
    items: List<NavBarItem>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    onSearch: () -> Unit,
    hazeState: HazeState,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            modifier = Modifier
                .weight(1f)
                .height(FloatingBarSize)
                .glass(hazeState)
                .padding(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            items.forEachIndexed { index, item ->
                val selected = index == selectedIndex
                val weight by animateFloatAsState(
                    targetValue = if (selected) 2.4f else 1f,
                    animationSpec = spring(dampingRatio = Spring.DampingRatioLowBouncy, stiffness = Spring.StiffnessMediumLow),
                    label = "tabWeight",
                )
                BarTab(
                    item = item,
                    selected = selected,
                    showLabel = true,
                    onClick = { onSelect(index) },
                    modifier = Modifier.weight(weight).fillMaxHeight(),
                )
            }
        }
        SearchCircle(onSearch = onSearch, hazeState = hazeState)
    }
}

/** Ta sama kapsuła w pionie – przy lewej krawędzi, gdy telefon jest obrócony poziomo. */
@Composable
fun FloatingSideBar(
    items: List<NavBarItem>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    onSearch: () -> Unit,
    hazeState: HazeState,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Column(
            modifier = Modifier
                .width(FloatingBarSize)
                .glass(hazeState)
                .padding(6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            items.forEachIndexed { index, item ->
                BarTab(
                    item = item,
                    selected = index == selectedIndex,
                    showLabel = false,
                    onClick = { onSelect(index) },
                    modifier = Modifier.fillMaxWidth().height(52.dp),
                )
            }
        }
        SearchCircle(onSearch = onSearch, hazeState = hazeState)
    }
}

@Composable
private fun BarTab(
    item: NavBarItem,
    selected: Boolean,
    showLabel: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val pillColor by animateColorAsState(
        if (selected) colors.onSurface.copy(alpha = 0.12f) else Color.Transparent,
        label = "pill",
    )
    val contentColor by animateColorAsState(
        if (selected) colors.onSurface else colors.onSurfaceVariant,
        label = "tabContent",
    )
    Box(
        modifier = modifier
            .clip(CircleShape)
            .background(pillColor)
            .clickable(role = Role.Tab, onClick = onClick)
            .semantics {
                this.selected = selected
                contentDescription = item.label
            },
        contentAlignment = Alignment.Center,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = if (selected) item.selectedIcon else item.icon,
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.size(26.dp),
            )
            AnimatedVisibility(
                visible = showLabel && selected,
                enter = fadeIn() + expandHorizontally(),
                exit = fadeOut() + shrinkHorizontally(),
            ) {
                Row {
                    Spacer(Modifier.width(8.dp))
                    Text(
                        item.label,
                        color = contentColor,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        softWrap = false,
                    )
                }
            }
        }
    }
}

@Composable
private fun SearchCircle(onSearch: () -> Unit, hazeState: HazeState) {
    Box(
        modifier = Modifier
            .size(FloatingBarSize)
            .glass(hazeState)
            .clickable(role = Role.Button, onClick = onSearch)
            .semantics { contentDescription = str(R.string.nav_search) },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            Icons.Outlined.Search,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.size(28.dp),
        )
    }
}
