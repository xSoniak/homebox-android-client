// SPDX-FileCopyrightText: 2026 HomeBox Android Client contributors
// SPDX-License-Identifier: AGPL-3.0-or-later

package pl.homebox.client.domain.model

import pl.homebox.client.util.polishOrderBy

/** Encja w płaskiej postaci (z listy serwera albo z kopii offline) – materiał na drzewo. */
data class FlatEntity(
    val id: String,
    val name: String,
    val parentId: String?,
    val isLocation: Boolean,
    val archived: Boolean,
    val typeId: String?,
)

/**
 * Buduje drzewo lokalizacji z płaskiej listy wszystkich encji.
 *
 * Daje to samo co GET /entities/tree (sprawdzone na serwerze: identyczne powiązania),
 * ale działa też offline i od razu uwzględnia rzeczy dodane w telefonie.
 *  - Zarchiwizowane są pomijane, a ich zawartość trafia poziom wyżej (lista przedmiotów
 *    ją pokazuje, więc musi być policzona w drzewie).
 *  - Liczba przedmiotów obejmuje też zawartość pudełek w środku.
 *  - Typ „pojemnikowy” (np. Pudełko): typ, którego encje w większości mają zawartość –
 *    dzięki temu nowe, jeszcze puste pudełko też jest widoczne w drzewie.
 */
fun buildTree(entities: List<FlatEntity>): List<TreeNode> {
    val byId = entities.associateBy { it.id }

    fun effectiveParent(e: FlatEntity): String? {
        var parentId = e.parentId
        var guard = 0
        while (parentId != null && guard++ < MAX_DEPTH) {
            val parent = byId[parentId] ?: return null
            if (!parent.archived) return parentId
            parentId = parent.parentId
        }
        return null
    }

    val visible = entities.filterNot { it.archived }
    val childrenOf: Map<String?, List<FlatEntity>> = visible.groupBy { effectiveParent(it) }

    val boxTypes: Set<String> = run {
        val total = mutableMapOf<String, Int>()
        val withChildren = mutableMapOf<String, Int>()
        visible.filterNot { it.isLocation }.forEach { e ->
            val t = e.typeId ?: return@forEach
            total[t] = (total[t] ?: 0) + 1
            if (!childrenOf[e.id].isNullOrEmpty()) withChildren[t] = (withChildren[t] ?: 0) + 1
        }
        total.filter { (t, count) -> (withChildren[t] ?: 0).let { it > 0 && it * 2 >= count } }.keys
    }

    fun node(e: FlatEntity, depth: Int): TreeNode {
        val kids = if (depth > MAX_DEPTH) emptyList()
        else childrenOf[e.id].orEmpty().map { node(it, depth + 1) }.sortedForTree()
        return TreeNode(
            id = e.id,
            name = e.name,
            isLocation = e.isLocation,
            children = kids,
            itemCount = kids.sumOf { child -> (if (child.isLocation) 0 else 1) + child.itemCount },
            isBoxType = !e.isLocation && e.typeId in boxTypes,
        )
    }

    return childrenOf[null].orEmpty().map { node(it, 0) }.sortedForTree()
}

/** Najpierw lokalizacje (alfabetycznie), potem pudełka, potem pozostałe przedmioty. */
fun List<TreeNode>.sortedForTree(): List<TreeNode> = sortedWith(
    compareByDescending<TreeNode> { it.isLocation }
        .thenByDescending { !it.isLocation && it.isContainer }
        .then(polishOrderBy { it.name })
)

private const val MAX_DEPTH = 64
