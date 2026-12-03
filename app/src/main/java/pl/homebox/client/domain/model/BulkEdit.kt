// SPDX-FileCopyrightText: 2026 HomeBox Android Client contributors
// SPDX-License-Identifier: AGPL-3.0-or-later

package pl.homebox.client.domain.model

/** Stan tagu w oknie masowej edycji: mają go wszystkie zaznaczone, żaden albo tylko część. */
enum class TagState { ALL, NONE, SOME }

/** Stan każdego tagu na podstawie tagów zaznaczonych obiektów ([current]: ID obiektu → ID tagów). */
fun tagStates(current: Map<String, Set<String>>, tagIds: Collection<String>): Map<String, TagState> {
    val total = current.size
    return tagIds.associateWith { tagId ->
        val count = current.values.count { tagId in it }
        when {
            total > 0 && count == total -> TagState.ALL
            count == 0 -> TagState.NONE
            else -> TagState.SOME
        }
    }
}

/**
 * Zmiana tagów wielu obiektów naraz: [add] dopisać, [remove] zdjąć,
 * pozostałe tagi każdego obiektu zostają bez zmian.
 */
data class TagChange(val add: Set<String>, val remove: Set<String>) {
    val isEmpty: Boolean get() = add.isEmpty() && remove.isEmpty()

    fun applyTo(tags: Collection<String>): List<String> = (tags.toSet() - remove + add).toList()

    companion object {
        /** Różnica między stanem początkowym a wybranym przez użytkownika (SOME = bez zmian). */
        fun between(before: Map<String, TagState>, after: Map<String, TagState>): TagChange = TagChange(
            add = after.filter { (id, s) -> s == TagState.ALL && before[id] != TagState.ALL }.keys,
            remove = after.filter { (id, s) -> s == TagState.NONE && before[id] != TagState.NONE }.keys,
        )
    }
}
