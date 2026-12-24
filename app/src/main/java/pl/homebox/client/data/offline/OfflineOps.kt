// SPDX-FileCopyrightText: 2026 HomeBox Android Client contributors
// SPDX-License-Identifier: AGPL-3.0-or-later

package pl.homebox.client.data.offline

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import pl.homebox.client.domain.model.EntityForm
import java.util.UUID

/**
 * Zmiana zrobiona bez połączenia z serwerem, zapisana w kolejce.
 *
 * Obiekty dodane offline dostają tymczasowe ID „local-…”. Gdy serwer nada im prawdziwe
 * ID, kolejka podmienia je we wszystkich kolejnych zmianach ([remap]) – dzięki temu można
 * offline dodać nowe pudełko i od razu wkładać do niego przedmioty.
 */
@Serializable
sealed interface OfflineOp {
    /** ID obiektów, od których zależy ta zmiana (muszą najpierw powstać na serwerze). */
    fun referencedIds(): Set<String>

    /** Podmienia ID (tymczasowe → prawdziwe albo usunięte pudełko → nowe miejsce). */
    fun remap(from: String, to: String?): OfflineOp

    @Serializable
    @SerialName("create")
    data class Create(val localId: String, val form: EntityForm, val receipt: String? = null) : OfflineOp {
        override fun referencedIds() = setOfNotNull(form.parentId) + form.tagIds
        override fun remap(from: String, to: String?) = copy(form = form.remapIds(from, to))
    }

    @Serializable
    @SerialName("update")
    data class Update(val id: String, val base: EntityForm, val form: EntityForm) : OfflineOp {
        override fun referencedIds() = setOf(id) + setOfNotNull(form.parentId) + form.tagIds
        override fun remap(from: String, to: String?) = copy(
            id = if (id == from) to ?: id else id,
            base = base.remapIds(from, to),
            form = form.remapIds(from, to),
        )
    }

    @Serializable
    @SerialName("quantity")
    data class Quantity(val id: String, val quantity: Double) : OfflineOp {
        override fun referencedIds() = setOf(id)
        override fun remap(from: String, to: String?) = if (id == from && to != null) copy(id = to) else this
    }

    @Serializable
    @SerialName("delete")
    data class Delete(val id: String, val moveChildrenTo: String?, val moveChildren: Boolean) : OfflineOp {
        override fun referencedIds() = setOf(id) + setOfNotNull(moveChildrenTo)
        override fun remap(from: String, to: String?) = copy(
            id = if (id == from && to != null) to else id,
            moveChildrenTo = if (moveChildrenTo == from) to else moveChildrenTo,
        )
    }

    @Serializable
    @SerialName("photos")
    data class Photos(val id: String, val photos: List<PendingPhoto>, val firstIsPrimary: Boolean, val receipt: String? = null) : OfflineOp {
        override fun referencedIds() = setOf(id)
        override fun remap(from: String, to: String?) = if (id == from && to != null) copy(id = to) else this
    }

    /**
     * Przeniesienie kilku obiektów do jednego miejsca (PATCH parentId każdego z nich).
     * Po każdym przeniesionym obiekcie kolejka zapisuje postęp, więc przerwanie
     * nie powtarza już wykonanej pracy.
     */
    @Serializable
    @SerialName("move")
    data class Move(val ids: List<String>, val parentId: String) : OfflineOp {
        override fun referencedIds() = ids.toSet() + parentId
        override fun remap(from: String, to: String?) = copy(
            ids = ids.mapNotNull { if (it == from) to else it },
            parentId = if (parentId == from && to != null) to else parentId,
        )
    }

    /** Przeniesienie do archiwum (archived = true) albo przywrócenie z archiwum. */
    @Serializable
    @SerialName("archive")
    data class Archive(val id: String, val archived: Boolean) : OfflineOp {
        override fun referencedIds() = setOf(id)
        override fun remap(from: String, to: String?) = if (id == from && to != null) copy(id = to) else this
    }

    /** Dopisanie/zdjęcie tagów kilku obiektom (każdy zachowuje pozostałe tagi). */
    @Serializable
    @SerialName("tags")
    data class Tags(val ids: List<String>, val add: Set<String>, val remove: Set<String>) : OfflineOp {
        override fun referencedIds() = ids.toSet() + add
        override fun remap(from: String, to: String?) = copy(
            ids = ids.mapNotNull { if (it == from) to else it },
            add = if (from in add) (add - from) + setOfNotNull(to) else add,
            remove = if (from in remove) (remove - from) + setOfNotNull(to) else remove,
        )
    }

    /** Ta sama ilość dla kilku obiektów. */
    @Serializable
    @SerialName("quantity-many")
    data class QuantityMany(val ids: List<String>, val quantity: Double) : OfflineOp {
        override fun referencedIds() = ids.toSet()
        override fun remap(from: String, to: String?) = copy(ids = ids.mapNotNull { if (it == from) to else it })
    }

    /** Archiwizacja (albo przywrócenie) kilku obiektów. */
    @Serializable
    @SerialName("archive-many")
    data class ArchiveMany(val ids: List<String>, val archived: Boolean) : OfflineOp {
        override fun referencedIds() = ids.toSet()
        override fun remap(from: String, to: String?) = copy(ids = ids.mapNotNull { if (it == from) to else it })
    }

    @Serializable
    @SerialName("tag")
    data class CreateTag(val localId: String, val name: String) : OfflineOp {
        override fun referencedIds() = emptySet<String>()
        override fun remap(from: String, to: String?) = this
    }
}

/** Zdjęcie przygotowane do wysłania, zapisane w pamięci telefonu. */
@Serializable
data class PendingPhoto(val path: String, val fileName: String, val mimeType: String)

private fun EntityForm.remapIds(from: String, to: String?): EntityForm = copy(
    parentId = if (parentId == from) to else parentId,
    tagIds = if (from in tagIds) (tagIds - from) + listOfNotNull(to) else tagIds,
)

object LocalIds {
    private const val PREFIX = "local-"
    fun new(): String = PREFIX + UUID.randomUUID()
    fun isLocal(id: String?): Boolean = id?.startsWith(PREFIX) == true
}

internal fun OfflineOp.supersedes(previous: OfflineOp?): Boolean =
    this is OfflineOp.Quantity && previous is OfflineOp.Quantity && id == previous.id

/** Po utracie odpowiedzi ponowny POST może utworzyć duplikat. */
internal fun OfflineOp.needsConfirmation(): Boolean =
    this is OfflineOp.Create || this is OfflineOp.CreateTag || this is OfflineOp.Photos
