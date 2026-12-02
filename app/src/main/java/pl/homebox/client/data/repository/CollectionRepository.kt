package pl.homebox.client.data.repository

import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import pl.homebox.client.R
import pl.homebox.client.data.offline.NetworkStatus
import pl.homebox.client.data.offline.OfflineStore
import pl.homebox.client.data.remote.ActiveCollection
import pl.homebox.client.data.remote.AdminApi
import pl.homebox.client.data.remote.dto.EntityTypeSaveDto
import pl.homebox.client.data.remote.dto.GroupCreateDto
import pl.homebox.client.data.remote.dto.GroupUpdateDto
import pl.homebox.client.util.polishOrderBy
import pl.homebox.client.util.str
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

/** Kolekcja HomeBox (np. „Dom”, „Działka”) – osobne lokalizacje, przedmioty, tagi i typy. */
data class CollectionInfo(
    val id: String,
    val name: String,
    val currency: String,
    val isActive: Boolean,
    val isDefault: Boolean,
    /** Liczba przedmiotów (null = nie udało się pobrać). */
    val itemCount: Int?,
)

/** W kolejce offline czekają zmiany – należą do obecnej kolekcji, więc najpierw trzeba je wysłać. */
class PendingChangesException : IOException(str(R.string.collections_error_pending))

/**
 * Przełączanie kolekcji i zakładanie nowych. Wybrana kolekcja trafia do każdego
 * zapytania jako nagłówek X-Tenant ([ActiveCollection]).
 *
 * Kopia offline przechowuje jedną kolekcję – po przełączeniu pobiera się od nowa.
 */
@Singleton
class CollectionRepository @Inject constructor(
    private val api: AdminApi,
    private val active: ActiveCollection,
    private val store: OfflineStore,
    private val entities: EntityRepository,
    private val network: NetworkStatus,
) {
    private val mutex = Mutex()

    private val _current = MutableStateFlow<CollectionInfo?>(null)
    /** Obecnie wybrana kolekcja (do nagłówka w zakładce Lokalizacje). */
    val current: StateFlow<CollectionInfo?> = _current.asStateFlow()

    private suspend fun requireOnline() {
        if (!network.isOnline && !network.probe()) throw RequiresConnectionException()
    }

    /** Wszystkie kolekcje konta z liczbą przedmiotów. */
    suspend fun list(): List<CollectionInfo> = coroutineScope {
        requireOnline()
        val all = async { api.allGroups() }
        val me = async { api.self().item }
        val groups = all.await()
        val defaultId = me.await().defaultGroupId
        // Zapamiętana kolekcja mogła zostać usunięta lub odebrano dostęp – wróć do domyślnej.
        val chosen = active.current()
        if (chosen != null && groups.none { it.id == chosen }) {
            active.set(null)
            store.clearAll()
            entities.onCollectionChanged()
        }
        val activeId = active.current() ?: defaultId ?: groups.firstOrNull()?.id
        val counts = groups.map { g -> async { runCatching { api.statisticsOf(g.id).totalItems }.getOrNull() } }.awaitAll()
        groups.mapIndexed { i, g ->
            CollectionInfo(
                id = g.id,
                name = g.name,
                currency = g.currency,
                isActive = g.id == activeId,
                isDefault = g.id == defaultId,
                itemCount = counts[i],
            )
        }.sortedWith(compareByDescending<CollectionInfo> { it.isDefault }.then(polishOrderBy { it.name }))
            .also { list -> _current.value = list.firstOrNull { it.isActive } }
    }

    /** Odświeża tylko nazwę obecnej kolekcji (bez liczenia przedmiotów). */
    suspend fun refreshCurrent() {
        runCatching {
            val g = api.group()
            _current.value = CollectionInfo(g.id, g.name, g.currency, isActive = true, isDefault = false, itemCount = null)
        }
    }

    /** Przełącza aplikację na inną kolekcję. */
    suspend fun switchTo(target: CollectionInfo) = mutex.withLock {
        requireOnline()
        if (store.hasAnyOps()) throw PendingChangesException()
        active.set(if (target.isDefault) null else target.id)
        store.clearAll()
        _current.value = target.copy(isActive = true)
        entities.onCollectionChanged()
    }

    /** Zakłada nową kolekcję (np. „Działka”), przełącza na nią i tworzy podstawowe typy obiektów. */
    suspend fun create(name: String): CollectionInfo = mutex.withLock {
        requireOnline()
        if (store.hasAnyOps()) throw PendingChangesException()
        // Nowa kolekcja dostaje walutę obecnej (serwer domyślnie ustawia USD).
        val currency = runCatching { api.group().currency }.getOrNull()
        val group = api.createGroup(GroupCreateDto(name.trim()))
        active.set(group.id)
        store.clearAll()
        val finalCurrency = currency?.takeIf { it.isNotBlank() && it != group.currency }?.let { c ->
            runCatching { api.updateGroup(GroupUpdateDto(group.name, c)).currency }.getOrNull()
        } ?: group.currency
        runCatching { prepareNewCollectionTypes() }
        val info = CollectionInfo(group.id, group.name, finalCurrency, isActive = true, isDefault = false, itemCount = 0)
        _current.value = info
        entities.onCollectionChanged()
        info
    }

    /**
     * Usuwa kolekcję z serwera (nieodwracalnie – z lokalizacjami, przedmiotami i zdjęciami).
     * Gdy to była otwarta kolekcja, aplikacja przechodzi na domyślną.
     */
    suspend fun delete(target: CollectionInfo) = mutex.withLock {
        requireOnline()
        val wasActive = target.isActive || active.current() == target.id
        // Niewysłane zmiany należą do otwartej kolekcji – nie wolno ich zgubić po cichu.
        if (wasActive && store.hasAnyOps()) throw PendingChangesException()
        val response = api.deleteGroup(target.id)
        if (!response.isSuccessful) throw retrofit2.HttpException(response)
        if (wasActive) {
            // Serwer przypisał już nową kolekcję domyślną – przechodzimy na nią.
            active.set(null)
            store.clearAll()
            _current.value = null
            entities.onCollectionChanged()
            refreshCurrent()
        }
    }

    /** Czy w obecnej kolekcji są typy obiektów (bez nich nie da się nic dodać). */
    suspend fun hasEntityTypes(): Boolean = runCatching { api.entityTypes().isNotEmpty() }.getOrDefault(true)

    /**
     * Serwer zakłada w nowej kolekcji typy „Item” i „Location” (po angielsku).
     * Nadajemy im nazwy w języku aplikacji i dodajemy typ pudełka.
     */
    private suspend fun prepareNewCollectionTypes() {
        val types = api.entityTypes()
        if (types.isEmpty()) {
            createDefaultTypes()
            return
        }
        types.forEach { t ->
            val localized = when {
                t.isLocation && t.name == "Location" -> str(R.string.type_default_location)
                !t.isLocation && t.name == "Item" -> str(R.string.type_default_item)
                else -> null
            }
            if (localized != null && localized != t.name) {
                api.updateEntityType(
                    t.id,
                    EntityTypeSaveDto(id = t.id, name = localized, isLocation = t.isLocation, icon = t.icon, defaultTemplateId = t.defaultTemplateId),
                )
            }
        }
        val boxNames = setOf("box", "pudełko", str(R.string.type_default_box).lowercase())
        if (types.none { !it.isLocation && it.name.lowercase() in boxNames }) {
            api.createEntityType(EntityTypeSaveDto(name = str(R.string.type_default_box), isLocation = false))
        }
    }

    /** Podstawowe typy: lokalizacja, przedmiot, pudełko (nazwy w języku aplikacji). */
    suspend fun createDefaultTypes() {
        requireOnline()
        val existing = api.entityTypes()
        if (existing.isNotEmpty()) return
        api.createEntityType(EntityTypeSaveDto(name = str(R.string.type_default_location), isLocation = true))
        api.createEntityType(EntityTypeSaveDto(name = str(R.string.type_default_item), isLocation = false))
        api.createEntityType(EntityTypeSaveDto(name = str(R.string.type_default_box), isLocation = false))
        entities.onCollectionChanged()
    }
}
