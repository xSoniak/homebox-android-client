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
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.util.lerp
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt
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
internal fun Modifier.glass(hazeState: HazeState): Modifier {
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
        LiquidTabs(
            items = items,
            selectedIndex = selectedIndex,
            onSelect = onSelect,
            hazeState = hazeState,
            vertical = false,
            modifier = Modifier.weight(1f).height(FloatingBarSize),
        )
        SearchCircle(onSearch = onSearch, hazeState = hazeState)
    }
}

/**
 * Kapsuła z zakładkami, w której zaznaczenie („pastylkę”) można przeciągać palcem –
 * w poziomie (pasek na dole) albo w pionie ([vertical], pasek z boku przy obróconym telefonie).
 *
 * - Stuknięcie w zakładkę działa jak dotąd.
 * - Przeciągnięcie wzdłuż kapsuły (od dowolnego jej miejsca) przesuwa pastylkę za palcem; w trakcie
 *   ma rozmiar samej ikony. Przy wjeździe na kolejną zakładkę telefon lekko „tyka”.
 * - Po puszczeniu pastylka wskakuje na zakładkę pod palcem (sprężynką) i ta zakładka się otwiera.
 *
 * Układ zakładek podczas przeciągania się nie zmienia (nic nie ucieka spod palca) –
 * poszerzenie z podpisem przesuwa się dopiero po puszczeniu.
 */
@Composable
private fun LiquidTabs(
    items: List<NavBarItem>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    hazeState: HazeState,
    vertical: Boolean,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val density = LocalDensity.current
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val currentSelected by rememberUpdatedState(selectedIndex)
    val currentOnSelect by rememberUpdatedState(onSelect)

    // Położenie zakładek wzdłuż kapsuły (px): początek i długość.
    val tabStart = remember { mutableStateMapOf<Int, Float>() }
    val tabSize = remember { mutableStateMapOf<Int, Float>() }

    var dragging by remember { mutableStateOf(false) }
    var finger by remember { mutableFloatStateOf(0f) }
    var hoverIndex by remember { mutableIntStateOf(selectedIndex) }
    // Długość pastylki w trakcie przeciągania (jak zakładka z samą ikoną).
    var dragSize by remember { mutableFloatStateOf(0f) }
    // 0 = pastylka leży na zaznaczonej zakładce, 1 = jedzie za palcem.
    val lift = remember { Animatable(0f) }

    fun indexAt(pos: Float): Int {
        if (tabStart.isEmpty()) return currentSelected
        items.indices.forEach { i ->
            val a = tabStart[i] ?: return@forEach
            val l = tabSize[i] ?: return@forEach
            if (pos >= a && pos < a + l) return i
        }
        return items.indices.minBy { i -> abs((tabStart[i] ?: 0f) + (tabSize[i] ?: 0f) / 2 - pos) }
    }

    fun begin(pos: Float) {
        dragging = true
        finger = pos
        hoverIndex = indexAt(pos)
        dragSize = items.indices.firstOrNull { it != currentSelected }
            ?.let { tabSize[it] } ?: (tabSize[currentSelected] ?: 0f)
        haptics.performHapticFeedback(HapticFeedbackType.GestureThresholdActivate)
        scope.launch { lift.animateTo(1f, spring(dampingRatio = 0.9f, stiffness = Spring.StiffnessMedium)) }
    }

    fun move(delta: Float) {
        finger += delta
        val i = indexAt(finger)
        if (i != hoverIndex) {
            hoverIndex = i
            haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
        }
    }

    fun release() {
        if (!dragging) return
        dragging = false
        val target = hoverIndex
        if (target != currentSelected) {
            haptics.performHapticFeedback(HapticFeedbackType.Confirm)
            currentOnSelect(target)
        }
        scope.launch { lift.animateTo(0f, spring(dampingRatio = 0.8f, stiffness = Spring.StiffnessMediumLow)) }
    }

    val gesture = Modifier.pointerInput(items.size, vertical) {
        if (vertical) {
            detectVerticalDragGestures(
                onDragStart = { begin(it.y) },
                onVerticalDrag = { change, d -> change.consume(); move(d) },
                onDragEnd = { release() },
                onDragCancel = { release() },
            )
        } else {
            detectHorizontalDragGestures(
                onDragStart = { begin(it.x) },
                onHorizontalDrag = { change, d -> change.consume(); move(d) },
                onDragEnd = { release() },
                onDragCancel = { release() },
            )
        }
    }

    Box(modifier) {
        Box(Modifier.matchParentSize().glass(hazeState))

        Box(Modifier.then(if (vertical) Modifier.fillMaxWidth() else Modifier.fillMaxSize()).padding(6.dp)) {
            // --- Pastylka ---
            val restStart = tabStart[selectedIndex]
            val restSize = tabSize[selectedIndex]
            if (restStart != null && restSize != null) {
                val t = lift.value
                val total = (tabStart[items.lastIndex] ?: 0f) + (tabSize[items.lastIndex] ?: 0f)
                val dragS = dragSize.takeIf { it > 0f } ?: restSize
                val dragCenter = finger.coerceIn(dragS / 2, (total - dragS / 2).coerceAtLeast(dragS / 2))
                val size = lerp(restSize, dragS, t)
                val startPx = (lerp(restStart + restSize / 2, dragCenter, t) - size / 2).roundToInt()
                val sizeDp = with(density) { size.toDp() }
                Box(
                    Modifier
                        .then(
                            if (vertical) Modifier.offset { IntOffset(0, startPx) }.height(sizeDp).fillMaxWidth()
                            else Modifier.offset { IntOffset(startPx, 0) }.width(sizeDp).fillMaxHeight(),
                        )
                        .clip(CircleShape)
                        .background(colors.onSurface.copy(alpha = 0.12f)),
                )
            }

            // --- Zakładki ---
            if (vertical) {
                Column(
                    modifier = Modifier.fillMaxWidth().then(gesture),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    items.forEachIndexed { index, item ->
                        LiquidTab(
                            item = item,
                            selected = index == selectedIndex,
                            highlighted = if (dragging) index == hoverIndex else index == selectedIndex,
                            showLabel = false,
                            onClick = { onSelect(index) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp)
                                .onPlaced { c ->
                                    tabStart[index] = c.positionInParent().y
                                    tabSize[index] = c.size.height.toFloat()
                                },
                        )
                    }
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxSize().then(gesture),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    items.forEachIndexed { index, item ->
                        val expanded = index == selectedIndex
                        val weight by animateFloatAsState(
                            targetValue = if (expanded) 2.4f else 1f,
                            animationSpec = spring(dampingRatio = Spring.DampingRatioLowBouncy, stiffness = Spring.StiffnessMediumLow),
                            label = "tabWeight",
                        )
                        LiquidTab(
                            item = item,
                            selected = expanded,
                            highlighted = if (dragging) index == hoverIndex else expanded,
                            showLabel = true,
                            onClick = { onSelect(index) },
                            modifier = Modifier
                                .weight(weight)
                                .fillMaxHeight()
                                .onPlaced { c ->
                                    tabStart[index] = c.positionInParent().x
                                    tabSize[index] = c.size.width.toFloat()
                                },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun LiquidTab(
    item: NavBarItem,
    selected: Boolean,
    highlighted: Boolean,
    showLabel: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val contentColor by animateColorAsState(
        if (highlighted) colors.onSurface else colors.onSurfaceVariant,
        label = "tabContent",
    )
    Box(
        modifier = modifier
            .clip(CircleShape)
            .clickable(role = Role.Tab, onClick = onClick)
            .semantics {
                this.selected = selected
                contentDescription = item.label
            },
        contentAlignment = Alignment.Center,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = if (highlighted) item.selectedIcon else item.icon,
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
        LiquidTabs(
            items = items,
            selectedIndex = selectedIndex,
            onSelect = onSelect,
            hazeState = hazeState,
            vertical = true,
            modifier = Modifier.width(FloatingBarSize),
        )
        SearchCircle(onSearch = onSearch, hazeState = hazeState)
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
