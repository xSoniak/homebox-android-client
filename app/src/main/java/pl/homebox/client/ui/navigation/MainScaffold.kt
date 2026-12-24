// SPDX-FileCopyrightText: 2026 HomeBox Android Client contributors
// SPDX-License-Identifier: AGPL-3.0-or-later

package pl.homebox.client.ui.navigation

import androidx.compose.material3.TextButton
import androidx.compose.material3.Text
import androidx.compose.material3.AlertDialog
import androidx.compose.runtime.SideEffect
import pl.homebox.client.ui.lab.*
import androidx.compose.runtime.mutableIntStateOf
import androidx.navigation.compose.currentBackStackEntryAsState
import pl.homebox.client.util.str
import pl.homebox.client.R
import androidx.compose.foundation.layout.Box
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.runtime.remember
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import pl.homebox.client.ui.offline.OfflinePill
import pl.homebox.client.ui.components.AskLocalNetworkOnStart
import pl.homebox.client.ui.maintenance.MaintenanceScreen
import pl.homebox.client.ui.move.LocalMoveMode
import pl.homebox.client.ui.move.MoveBanner
import pl.homebox.client.ui.move.MoveMode
import pl.homebox.client.ui.offline.OfflineViewModel
import pl.homebox.client.ui.offline.PendingChangesSheet
import pl.homebox.client.ui.offline.pillState
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.Place
import androidx.compose.material.icons.outlined.QrCodeScanner
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.dp
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState
import androidx.navigation.toRoute
import pl.homebox.client.ui.admin.AccountScreen
import pl.homebox.client.ui.admin.AdminHomeScreen
import pl.homebox.client.ui.admin.AdminSection
import pl.homebox.client.ui.admin.CollectionScreen
import pl.homebox.client.ui.admin.NotifiersScreen
import pl.homebox.client.ui.admin.TagsScreen
import pl.homebox.client.ui.admin.ToolsScreen
import pl.homebox.client.ui.admin.TypesScreen
import pl.homebox.client.ui.detail.EntityDetailScreen
import pl.homebox.client.ui.edit.EntityEditScreen
import pl.homebox.client.ui.items.ItemsScreen
import pl.homebox.client.ui.items.LocationFilterRequest
import pl.homebox.client.ui.locations.LocationsScreen
import pl.homebox.client.ui.scanner.ScannerScreen
import pl.homebox.client.ui.settings.SettingsScreen
import kotlin.reflect.KClass

private data class TopLevelDestination(
    val route: Any,
    val routeClass: KClass<*>,
    val item: NavBarItem,
)

private val topLevelDestinations = listOf(
    TopLevelDestination(ItemsRoute, ItemsRoute::class, NavBarItem(R.string.nav_items, Icons.Outlined.Inventory2, Icons.Filled.Inventory2)),
    TopLevelDestination(LocationsRoute, LocationsRoute::class, NavBarItem(R.string.nav_locations, Icons.Outlined.Place, Icons.Filled.Place)),
    TopLevelDestination(ScannerRoute, ScannerRoute::class, NavBarItem(R.string.nav_scanner, Icons.Outlined.QrCodeScanner, Icons.Filled.QrCodeScanner)),
    TopLevelDestination(SettingsRoute, SettingsRoute::class, NavBarItem(R.string.nav_settings, Icons.Outlined.Settings, Icons.Filled.Settings)),
)

/**
 * Główny układ po zalogowaniu.
 *
 * Telefon w pionie: pływająca „szklana” kapsuła na dole, pod którą przewija się
 * zawartość (więcej miejsca na ekranie), plus okrągły przycisk wyszukiwania.
 * Poziomo / szeroki ekran: ta sama kapsuła pionowo przy lewej krawędzi.
 */
@Composable
fun MainScaffold() {
    val navController = rememberNavController()
    val labPreferences = androidx.compose.ui.platform.LocalContext.current.labPrefs()
    var addMenu by rememberSaveable { mutableStateOf(false) }
    var addParent by rememberSaveable { mutableStateOf<String?>(null) }
    fun addItem(parentId: String?) {
        if (labPreferences.getBoolean("enabled", false)) {
            addParent = parentId
            addMenu = true
        } else navController.navigate(EntityEditRoute(parentId = parentId))
    }
    if (addMenu) AddMenu({ addMenu = false }, { batch ->
        addMenu = false
        if (batch) navController.navigate(LabRoute(addParent)) else navController.navigate(EntityEditRoute(parentId = addParent))
    })
    val currentEntry by navController.currentBackStackEntryAsState()
    val hazeState = rememberHazeState()

    // Kliknięcie „Szukaj”: ekran listy ustawi kursor w polu wyszukiwania i „zużyje” prośbę,
    // dzięki czemu np. obrót ekranu nie otworzy ponownie klawiatury.
    var searchFocusPending by rememberSaveable { mutableStateOf(false) }

    // „Pokaż wszystkie przedmioty tutaj” – lista przedmiotów przejmuje filtr lokalizacji.
    var pendingFilterId by rememberSaveable { mutableStateOf<String?>(null) }
    var pendingFilterName by rememberSaveable { mutableStateOf<String?>(null) }
    val showItemsIn: (String, String) -> Unit = { id, name ->
        pendingFilterId = id
        pendingFilterName = name
        navController.navigateToTopLevel(ItemsRoute)
    }
    val openEntity: (String) -> Unit = { navController.navigate(EntityDetailRoute(it)) }

    // Przenoszenie zaznaczonych: wybór miejsca w zakładce Lokalizacje, potem „Przenieś tutaj”.
    val moveMode = rememberSaveable(saver = MoveMode.Saver) { MoveMode() }
    val startMove: (List<String>) -> Unit = { ids ->
        moveMode.start(ids)
        navController.navigateToTopLevel(LocationsRoute)
    }

    // Kod spoza HomeBox ze skanera → wyszukiwanie wśród przedmiotów.
    var pendingSearch by rememberSaveable { mutableStateOf<String?>(null) }

    // Zaznaczona zakładka = najwyższy ekran główny na stosie
    // (szczegóły otwarte z listy przedmiotów zostawiają zaznaczone „Przedmioty”).
    // Formularz edycji zajmuje cały ekran – bez pływającego paska (i tak zasłoniłaby go klawiatura).
    // (Wcześniej liczone z całego stosu `navController.currentBackStack` – to API wewnętrzne biblioteki,
    // które może zniknąć przy aktualizacji. Teraz pamiętamy ostatni ekran główny.)
    val currentDestination = currentEntry?.destination
    val showBar = currentDestination?.hasRoute(LabRoute::class) != true && currentDestination?.hasRoute(EntityEditRoute::class) != true

    var lastTopIndex by rememberSaveable { mutableIntStateOf(0) }
    val topIndex = currentDestination?.let { d -> topLevelDestinations.indexOfFirst { d.hasRoute(it.routeClass) } } ?: -1
    val selectedIndex = if (topIndex >= 0) topIndex else lastTopIndex
    SideEffect { lastTopIndex = selectedIndex }

    val windowInfo = LocalWindowInfo.current
    val density = LocalDensity.current
    val systemBottom = with(density) { WindowInsets.navigationBars.getBottom(this).toDp() }
    val sideLayout = with(density) {
        val width = windowInfo.containerSize.width.toDp()
        val height = windowInfo.containerSize.height.toDp()
        width >= 600.dp || width > height
    }

    val items = topLevelDestinations.map { it.item }
    val onSelect: (Int) -> Unit = { navController.navigateToTopLevel(topLevelDestinations[it].route) }
    val onSearch: () -> Unit = {
        navController.navigateToTopLevel(ItemsRoute)
        searchFocusPending = true
    }

    val navHost: @Composable (Modifier) -> Unit = { modifier ->
        NavHost(navController = navController, startDestination = ItemsRoute, modifier = modifier) {
            composable<ItemsRoute> {
                ItemsScreen(
                    onOpenEntity = openEntity,
                    onAdd = {
                        addItem(null)
                    },
                    searchFocusPending = searchFocusPending,
                    onSearchFocusHandled = { searchFocusPending = false },
                    pendingLocationFilter = pendingFilterId?.let { LocationFilterRequest(it, pendingFilterName.orEmpty()) },
                    onLocationFilterHandled = {
                        pendingFilterId = null
                        pendingFilterName = null
                    },
                    pendingSearch = pendingSearch,
                    onPendingSearchHandled = { pendingSearch = null },
                    onStartMove = startMove,
                    onOpenMaintenance = { navController.navigate(MaintenanceRoute()) },
                )
            }
            composable<ScannerRoute> {
                ScannerScreen(
                    onOpenEntity = openEntity,
                    onSearch = { text ->
                        pendingSearch = text
                        navController.navigateToTopLevel(ItemsRoute)
                    },
                )
            }
            composable<LocationsRoute> {
                LocationsScreen(
                    onOpenEntity = openEntity,
                    onAddLocation = { navController.navigate(EntityEditRoute(location = true)) },
                )
            }
            composable<SettingsRoute> {
                SettingsScreen(
                    onOpenAdmin = { navController.navigate(AdminRoute) },
                    onOpenMaintenance = { navController.navigate(MaintenanceRoute()) },
                )
            }
            composable<AdminRoute> {
                AdminHomeScreen(
                    onBack = { navController.popBackStack() },
                    onOpen = { navController.navigate(AdminSectionRoute(it.name)) },
                )
            }
            composable<AdminSectionRoute> { entry ->
                val back: () -> Unit = { navController.popBackStack() }
                when (runCatching { AdminSection.valueOf(entry.toRoute<AdminSectionRoute>().section) }.getOrNull()) {
                    AdminSection.ACCOUNT -> AccountScreen(back)
                    AdminSection.COLLECTION -> CollectionScreen(back)
                    AdminSection.NOTIFIERS -> NotifiersScreen(back)
                    AdminSection.TYPES -> TypesScreen(back)
                    AdminSection.TAGS -> TagsScreen(back)
                    AdminSection.TOOLS -> ToolsScreen(back)
                    null -> back()
                }
            }
            composable<EntityDetailRoute> {
                EntityDetailScreen(
                    onBack = { navController.popBackStack() },
                    onOpenEntity = openEntity,
                    onShowItemsIn = showItemsIn,
                    onEdit = { id -> navController.navigate(EntityEditRoute(id = id)) },
                    onAddInside = { parentId, location ->
                        if (location) navController.navigate(EntityEditRoute(parentId = parentId, location = true))
                        else addItem(parentId)
                    },
                    onStartMove = startMove,
                    onOpenMaintenance = { id, name -> navController.navigate(MaintenanceRoute(entityId = id, name = name)) },
                )
            }
            composable<MaintenanceRoute> {
                MaintenanceScreen(
                    onBack = { navController.popBackStack() },
                    onOpenEntity = openEntity,
                )
            }
            composable<LabRoute> {
                LabScreen({ navController.popBackStack() }) { c, parent ->
                    navController.navigate(EntityEditRoute(parentId = parent, candidate = c.key))
                }
            }
            composable<EntityEditRoute> { entry ->
                val fromLab = entry.toRoute<EntityEditRoute>().candidate != null
                EntityEditScreen(
                    onClose = { navController.popBackStack() },
                    onCreated = { id ->
                        // Po dodaniu: od razu szczegóły nowego obiektu (formularz znika ze stosu).
                        if (fromLab) navController.popBackStack() else navController.navigate(EntityDetailRoute(id)) {
                            popUpTo<EntityEditRoute> { inclusive = true }
                        }
                    },
                )
            }
        }
    }

    // NavHost jest zawsze w tym samym miejscu drzewa UI (stan ekranów przetrwa obrót),
    // a pasek nakłada się na treść: na dole (pionowo) albo z lewej (poziomo).
    val layoutDirection = LocalLayoutDirection.current
    val safeStart = with(density) { WindowInsets.safeDrawing.getLeft(this, layoutDirection).toDp() }
    val contentStart = if (sideLayout && showBar) safeStart + FloatingBarMargin + FloatingBarSize + 4.dp else 0.dp
    val bottomPadding = if (sideLayout || !showBar) systemBottom else FloatingBarSize + FloatingBarMargin + 8.dp + systemBottom

    // Android 17+: zgoda na połączenie z serwerem w sieci domowej.
    AskLocalNetworkOnStart()

    // Tryb offline / kolejka zmian – pastylka u góry ekranu.
    val offlineVm: OfflineViewModel = hiltViewModel()
    val lostCollection by offlineVm.accessLost.collectAsStateWithLifecycle()
    var acknowledged by rememberSaveable(lostCollection) { mutableStateOf(false) }
    if (lostCollection != null && !acknowledged) {
        AlertDialog(
            onDismissRequest = { acknowledged = true },
            title = { Text(str(R.string.collection_access_lost)) },
            text = { Text(str(R.string.collection_access_help)) },
            confirmButton = {
                TextButton(onClick = { acknowledged = true }) {
                    Text(str(R.string.common_close))
                }
            },
        )
    }
    val online by offlineVm.online.collectAsStateWithLifecycle()
    val queue by offlineVm.queue.collectAsStateWithLifecycle()
    val progress by offlineVm.progress.collectAsStateWithLifecycle()
    val pill = pillState(online, queue, progress)
    var showQueue by rememberSaveable { mutableStateOf(false) }

    // Coś nad ekranami (pastylka offline / pasek przenoszenia) zajmuje miejsce paska stanu.
    val topOverlay = pill != null || moveMode.isActive

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            AnimatedVisibility(visible = pill != null, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
                // Ostatni znany stan zostaje na czas animacji znikania.
                var lastPill by remember { mutableStateOf(pill) }
                if (pill != null) lastPill = pill
                Box(
                    Modifier.fillMaxWidth().statusBarsPadding().padding(top = 4.dp, bottom = 2.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    lastPill?.let { OfflinePill(it, onClick = { showQueue = true }) }
                }
            }
            AnimatedVisibility(visible = moveMode.isActive, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
                var lastCount by remember { mutableIntStateOf(moveMode.ids.size) }
                if (moveMode.isActive) lastCount = moveMode.ids.size
                MoveBanner(
                    count = lastCount,
                    onCancel = moveMode::finish,
                    modifier = if (pill == null) Modifier.statusBarsPadding() else Modifier,
                )
            }
            CompositionLocalProvider(LocalFloatingBarPadding provides bottomPadding, LocalMoveMode provides moveMode) {
                navHost(
                    Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        // Pastylka zajęła już miejsce paska stanu – ekrany nie dodają go drugi raz.
                        .then(if (topOverlay) Modifier.consumeWindowInsets(WindowInsets.statusBars) else Modifier)
                        .padding(start = contentStart)
                        .hazeSource(hazeState)
                )
            }
        }
        if (!showBar) {
            // brak paska
        } else if (sideLayout) {
            FloatingSideBar(
                items = items,
                selectedIndex = selectedIndex,
                onSelect = onSelect,
                onSearch = onSearch,
                hazeState = hazeState,
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Start + WindowInsetsSides.Vertical))
                    .padding(start = FloatingBarMargin),
            )
        } else {
            FloatingBottomBar(
                items = items,
                selectedIndex = selectedIndex,
                onSelect = onSelect,
                onSearch = onSearch,
                hazeState = hazeState,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp)
                    .padding(bottom = FloatingBarMargin),
            )
        }
    }

    if (showQueue) {
        PendingChangesSheet(
            online = online,
            queue = queue,
            syncing = progress != null,
            onSyncNow = offlineVm::syncNow,
            onRetryFailed = offlineVm::retryFailed,
            onDiscard = { offlineVm.discard(it.id) },
            onDismiss = { showQueue = false },
        )
    }
}

/**
 * Przejście do zakładki: zawsze do jej ekranu głównego. Wszystko nad ekranem
 * startowym (lista przedmiotów) jest zdejmowane, więc stos pozostaje płytki,
 * a „Wstecz” z innej zakładki wraca do listy przedmiotów.
 */
private fun NavHostController.navigateToTopLevel(route: Any) {
    navigate(route) {
        popUpTo(graph.findStartDestination().id) { inclusive = false }
        launchSingleTop = true
    }
}
