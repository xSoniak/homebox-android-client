// SPDX-FileCopyrightText: 2026 HomeBox Android Client contributors
// SPDX-License-Identifier: AGPL-3.0-or-later

package pl.homebox.client.data.repository

import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withTimeoutOrNull
import pl.homebox.client.data.remote.dto.ExportDto
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import okhttp3.MultipartBody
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
import pl.homebox.client.data.remote.dto.TagSaveDto
import pl.homebox.client.domain.model.toForm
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

/** Serwer nie odtworzył kopii (np. plik nie jest kopią HomeBox albo jest uszkodzony). */
class BackupRestoreException(val serverError: String?) : IOException(serverError)

private const val RESTORE_POLL_MS = 1_500L
private const val RESTORE_MAX_POLL_FAILURES = 10
private const val RESTORE_TIMEOUT_MS = 30 * 60_000L

internal class RestoreUnconfirmedException : Exception()

internal suspend fun awaitImport(
    started: ExportDto,
    onProcessing: (Int) -> Unit,
    poll: suspend () -> ExportDto?,
) {
    var job = started
    var failures = 0
    while (job.status != "completed") {
        if (job.status == "failed") throw BackupRestoreException(job.error)
        onProcessing(job.progress)
        val next = try {
            poll()
        } catch (e: CancellationException) {
            throw e
        } catch (_: IOException) {
            null
        } catch (_: retrofit2.HttpException) {
            null
        }
        if (next == null) {
            if (++failures >= RESTORE_MAX_POLL_FAILURES) throw RestoreUnconfirmedException()
        } else {
            job = next
            failures = 0
        }
    }
}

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
        // Samo otwarcie listy nie może przełączyć kolekcji ani skasować kolejki.
        val chosen = active.current()
        if (chosen != null && groups.none { it.id == chosen }) active.onAccessLost(chosen)
        val activeId = chosen ?: defaultId ?: groups.firstOrNull()?.id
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

    private suspend fun activate(id: String?) = withContext(NonCancellable) {
        active.set(id)
        store.clearAll(clearLab = false)
    }

    /** Przełącza aplikację na inną kolekcję. */
    suspend fun switchTo(target: CollectionInfo) = mutex.withLock {
        store.access.switch {
            requireOnline()
            if (store.hasAnyOps()) throw PendingChangesException()
            activate(if (target.isDefault) null else target.id)
            _current.value = target.copy(isActive = true)
            entities.onCollectionChanged()
        }
    }

    /** Zakłada nową kolekcję (np. „Działka”), przełącza na nią i tworzy podstawowe typy obiektów. */
    suspend fun create(name: String): CollectionInfo = mutex.withLock {
        store.access.switch {
            requireOnline()
            if (store.hasAnyOps()) throw PendingChangesException()
            // Nowa kolekcja dostaje walutę obecnej (serwer domyślnie ustawia USD).
            val currency = runCatching { api.group().currency }.getOrNull()
            val group = api.createGroup(GroupCreateDto(name.trim()))
            activate(group.id)
            val finalCurrency = currency?.takeIf { it.isNotBlank() && it != group.currency }?.let { c ->
                runCatching { api.updateGroup(GroupUpdateDto(group.name, c)).currency }.getOrNull()
            } ?: group.currency
            runCatching { prepareNewCollectionTypes() }
            val info = CollectionInfo(group.id, group.name, finalCurrency, isActive = true, isDefault = false, itemCount = 0)
            _current.value = info
            entities.onCollectionChanged()
            info
        }
    }

    /**
     * Usuwa kolekcję z serwera (nieodwracalnie – z lokalizacjami, przedmiotami i zdjęciami).
     * Gdy to była otwarta kolekcja, aplikacja przechodzi na domyślną.
     */
    suspend fun delete(target: CollectionInfo) = mutex.withLock {
        store.access.switch {
            requireOnline()
            val wasActive = target.isActive || active.current() == target.id
            // Niewysłane zmiany należą do otwartej kolekcji – nie wolno ich zgubić po cichu.
            if (wasActive && store.hasAnyOps()) throw PendingChangesException()
            val response = api.deleteGroup(target.id)
            if (!response.isSuccessful) throw retrofit2.HttpException(response)
            if (wasActive) {
                // Serwer przypisał już nową kolekcję domyślną – przechodzimy na nią.
                activate(null)
                _current.value = null
                entities.onCollectionChanged()
                refreshCurrent()
            }
        }
    }

    /**
     * Nowe konto (bez zaproszenia) dostaje od serwera kolekcję „<imię>'s Home” z angielskimi typami
     * i walutą USD. Nadajemy nazwę w języku aplikacji, walutę z ustawień telefonu i polskie/angielskie typy.
     */
    suspend fun setUpNewAccount(userName: String) = mutex.withLock {
        val group = api.group()
        val serverDefault = "${userName.trim()}'s Home"
        val name = if (group.name == serverDefault) str(R.string.collection_default_name, userName.trim()) else group.name
        // Waluta z regionu ustawionego w systemie (np. Polska → PLN), niezależnie od języka aplikacji.
        val localCurrency = runCatching {
            val region = android.content.res.Resources.getSystem().configuration.locales.get(0)
            java.util.Currency.getInstance(region).currencyCode
        }.getOrNull()
        val currency = if (group.currency.equals("USD", true) && localCurrency != null) localCurrency else group.currency
        if (name != group.name || currency != group.currency) {
            runCatching { api.updateGroup(GroupUpdateDto(name, currency)) }
        }
        runCatching { prepareNewCollectionTypes() }
        localizeServerDefaults()
        refreshCurrent()
        entities.onCollectionChanged()
    }

    /**
     * Serwer zakłada nowemu kontu przykładowe pomieszczenia i tagi po angielsku
     * („Garage”, „Kitchen”, „Electronics”…). Tłumaczymy je na język aplikacji –
     * tylko te, które mają dokładnie domyślną nazwę (zmienionych przez użytkownika nie ruszamy).
     */
    private suspend fun localizeServerDefaults() {
        runCatching {
            api.tags().forEach { t ->
                val local = DEFAULT_TAGS[t.name]?.let { str(it) } ?: return@forEach
                if (local != t.name) {
                    api.updateTag(t.id, TagSaveDto(id = t.id, name = local, color = t.color, description = t.description, icon = t.icon, parentId = t.parentId))
                }
            }
        }
        runCatching {
            entities.getTree(forceRefresh = true).filter { it.isLocation }.forEach { node ->
                val local = DEFAULT_LOCATIONS[node.name]?.let { str(it) } ?: return@forEach
                if (local == node.name) return@forEach
                val source = entities.getEntityForEdit(node.id)
                var key = 0L
                val form = source.entity.toForm { key++ }
                entities.updateEntity(node.id, form, form.copy(name = local))
            }
        }
    }

    private companion object {
        /** Domyślne nazwy z HomeBox 0.27 (service_user_defaults.go) → tekst w języku aplikacji. */
        val DEFAULT_LOCATIONS = mapOf(
            "Living Room" to R.string.default_location_living_room,
            "Garage" to R.string.default_location_garage,
            "Kitchen" to R.string.default_location_kitchen,
            "Bedroom" to R.string.default_location_bedroom,
            "Bathroom" to R.string.default_location_bathroom,
            "Office" to R.string.default_location_office,
            "Attic" to R.string.default_location_attic,
            "Basement" to R.string.default_location_basement,
        )
        val DEFAULT_TAGS = mapOf(
            "Appliances" to R.string.default_tag_appliances,
            "Electronics" to R.string.default_tag_electronics,
            "General" to R.string.default_tag_general,
            "Important" to R.string.default_tag_important,
            "Servers" to R.string.default_tag_servers,
        )
    }

    /**
     * Przywraca kopię zapasową (plik ZIP z „Kopii zapasowych”) do NOWEJ kolekcji [name].
     * Serwer przyjmuje kopię tylko do pustej kolekcji, więc obecne dane się nie zmieniają.
     * [onProcessing] dostaje postęp odtwarzania na serwerze (0–100). Po sukcesie aplikacja
     * przechodzi na nową kolekcję; kolekcję usuwamy tylko po potwierdzeniu błędu importu.
     */
    suspend fun restoreBackup(name: String, file: MultipartBody.Part, onProcessing: (Int) -> Unit): CollectionInfo = mutex.withLock {
        requireOnline()
        if (store.hasAnyOps()) throw PendingChangesException()
        val currency = runCatching { api.group().currency }.getOrNull()
        // Bez przygotowania typów: serwer odrzuca import do kolekcji z własnymi typami.
        val group = api.createGroup(GroupCreateDto(name.trim()))
        try {
            val started = api.importCollection(group.id, file)
            withTimeoutOrNull(RESTORE_TIMEOUT_MS) {
                awaitImport(started, onProcessing) {
                    delay(RESTORE_POLL_MS)
                    api.exportsOf(group.id).items.firstOrNull { it.id == started.id }
                }
            } ?: throw RestoreUnconfirmedException()
        } catch (e: BackupRestoreException) {
            // Brak odpowiedzi nie oznacza, że import się nie udał.
            withContext(NonCancellable) { runCatching { api.deleteGroup(group.id) } }
            throw e
        }
        // Kopia nie zawiera waluty – nowa kolekcja dostaje walutę obecnej (serwer ustawia USD).
        val finalCurrency = currency?.takeIf { it.isNotBlank() && it != group.currency }?.let { c ->
            runCatching { api.updateGroupOf(group.id, GroupUpdateDto(group.name, c)).currency }.getOrNull()
        } ?: group.currency
        // Podczas długiego importu mogły dojść zmiany w dotychczasowej kolekcji.
        val restored = CollectionInfo(group.id, group.name, finalCurrency, isActive = false, isDefault = false, itemCount = null)
        try {
            store.access.switch {
                if (store.hasAnyOps()) return@switch restored
                activate(group.id)
                val info = restored.copy(isActive = true)
                _current.value = info
                entities.onCollectionChanged()
                info
            }
        } catch (_: pl.homebox.client.data.offline.CollectionBusyException) {
            restored
        }
    }

    /** Po dołączeniu do kolekcji kodem: przełącz na nią (jeśli nie ma niewysłanych zmian). */
    suspend fun switchToJoined(groupId: String): Boolean {
        val target = list().firstOrNull { it.id == groupId } ?: return false
        if (target.isActive) return true
        if (store.hasAnyOps()) return false
        switchTo(target)
        return true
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
