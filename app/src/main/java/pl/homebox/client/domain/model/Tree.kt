// SPDX-FileCopyrightText: 2026 HomeBox Android Client contributors
// SPDX-License-Identifier: AGPL-3.0-or-later

package pl.homebox.client.domain.model

import java.text.Normalizer

/**
 * Węzeł drzewa lokalizacji (z GET /entities/tree?withItems=true).
 *
 * @param isLocation true dla lokalizacji (pokój), false dla przedmiotu/pudełka
 * @param itemCount liczba wszystkich przedmiotów w poddrzewie (także w pudełkach w środku);
 *                  serwer jej nie podaje, liczymy sami
 */
data class TreeNode(
    val id: String,
    val name: String,
    val isLocation: Boolean,
    val children: List<TreeNode>,
    val itemCount: Int,
    /** Typ „pojemnikowy” (np. Pudełko) – widoczny w drzewie także, gdy jest pusty. */
    val isBoxType: Boolean = false,
) {
    /** Pojemnik = lokalizacja, pudełko (nawet puste) albo przedmiot, w którym coś leży. */
    val isContainer: Boolean get() = isLocation || isBoxType || children.isNotEmpty()

    /** Dzieci, które same są pojemnikami – tylko one tworzą drzewo na ekranie. */
    val containerChildren: List<TreeNode> get() = children.filter { it.isContainer }
}

/** Wiersz drzewa gotowy do wyświetlenia na liście. */
data class TreeRow(
    val node: TreeNode,
    val depth: Int,
    val expandable: Boolean,
    val expanded: Boolean,
    /** Ścieżka przodków, np. "Garaż › Pudełko z kablami" (dla wyników wyszukiwania). */
    val pathText: String? = null,
)

/** Spłaszcza drzewo do listy wierszy, pokazując dzieci tylko rozwiniętych węzłów. */
fun List<TreeNode>.visibleRows(expanded: Set<String>, depth: Int = 0): List<TreeRow> = flatMap { node ->
    val kids = node.containerChildren
    val isOpen = node.id in expanded
    val row = TreeRow(node, depth, expandable = kids.isNotEmpty(), expanded = isOpen)
    if (isOpen && kids.isNotEmpty()) listOf(row) + kids.visibleRows(expanded, depth + 1) else listOf(row)
}

/** Wszystkie pojemniki w kolejności drzewa (do wyboru lokalizacji w filtrze). */
fun List<TreeNode>.allContainerRows(depth: Int = 0): List<TreeRow> = filter { it.isContainer }.flatMap { node ->
    val kids = node.containerChildren
    listOf(TreeRow(node, depth, expandable = kids.isNotEmpty(), expanded = true)) + kids.allContainerRows(depth + 1)
}

/**
 * Wyszukuje pojemniki po nazwie (bez względu na wielkość liter i polskie znaki:
 * "pudelko" znajdzie "Pudełko"). Wynik zawiera ścieżkę do każdego trafienia.
 */
fun List<TreeNode>.searchContainers(query: String): List<TreeRow> {
    val q = query.normalizedForSearch()
    if (q.isBlank()) return emptyList()
    val result = mutableListOf<TreeRow>()
    fun visit(nodes: List<TreeNode>, path: List<String>) {
        for (node in nodes) {
            if (!node.isContainer) continue
            if (node.name.normalizedForSearch().contains(q)) {
                result += TreeRow(
                    node = node,
                    depth = 0,
                    expandable = false,
                    expanded = false,
                    pathText = path.joinToString(" › ").ifEmpty { null },
                )
            }
            visit(node.children, path + node.name)
        }
    }
    visit(this, emptyList())
    return result
}

fun List<TreeNode>.findNode(id: String): TreeNode? {
    for (node in this) {
        if (node.id == id) return node
        node.children.findNode(id)?.let { return it }
    }
    return null
}

/** ID węzła i wszystkich pojemników pod nim – do filtra „wszystko w tej lokalizacji”. */
fun TreeNode.containerIdsInSubtree(): List<String> = buildList {
    fun visit(node: TreeNode) {
        add(node.id)
        node.children.filter { it.isContainer }.forEach(::visit)
    }
    visit(this@containerIdsInSubtree)
}

/** Małe litery, bez akcentów; "ł" → "l" (Normalizer go nie rozkłada). */
fun String.normalizedForSearch(): String =
    Normalizer.normalize(lowercase().replace('ł', 'l'), Normalizer.Form.NFD)
        .replace(Regex("\\p{Mn}+"), "")
        .trim()

/** Ścieżka od korzenia do węzła (włącznie) albo null, gdy węzła nie ma w drzewie. */
fun List<TreeNode>.pathTo(id: String): List<TreeNode>? {
    for (node in this) {
        if (node.id == id) return listOf(node)
        node.children.pathTo(id)?.let { return listOf(node) + it }
    }
    return null
}

/** In batch mode even an empty item can be the destination for its first child. */
fun List<TreeNode>.destinationRows(query: String): List<TreeRow> {
    val term = query.normalizedForSearch()
    val result = mutableListOf<TreeRow>()
    fun visit(nodes: List<TreeNode>, path: List<String>) {
        for (node in nodes) {
            if (term.isEmpty()) {
                result += TreeRow(node, path.size, node.children.isNotEmpty(), true)
            } else if (term in node.name.normalizedForSearch()) {
                result += TreeRow(node, 0, false, false, path.joinToString(" › ").ifEmpty { null })
            }
            if (node.children.isNotEmpty()) visit(node.children, path + node.name)
        }
    }
    visit(this, emptyList())
    return result
}
