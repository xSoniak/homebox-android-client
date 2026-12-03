// SPDX-FileCopyrightText: 2026 HomeBox Android Client contributors
// SPDX-License-Identifier: AGPL-3.0-or-later

package pl.homebox.client.domain.model

/** Encja w uproszczeniu – tyle, ile trzeba do policzenia wartości. */
data class ValueEntity(
    val id: String,
    val name: String,
    val parentId: String?,
    val isLocation: Boolean,
    val archived: Boolean,
    val quantity: Double,
    /** Cena zakupu za sztukę. */
    val price: Double,
)

data class LocationValue(val id: String, val name: String, val total: Double)

/**
 * Podsumowanie wartości inwentarza.
 * [total] liczony jak na serwerze HomeBox: cena × ilość wszystkich przedmiotów poza archiwum.
 */
data class ValueSummary(
    val total: Double,
    /** Przedmioty (nie lokalizacje) poza archiwum. */
    val items: Int,
    /** Ile z nich ma wpisaną cenę. */
    val priced: Int,
    /** Najcenniejsze miejsca (z zawartością pudełek na wszystkich poziomach), od największej wartości. */
    val topLocations: List<LocationValue>,
)

/**
 * Liczy wartość całości i poszczególnych miejsc. Miejsca to lokalizacje najwyższego poziomu;
 * gdy jest tylko jedna (np. „Dom”), schodzimy poziom niżej (pokoje), żeby podział coś mówił.
 */
fun computeValueSummary(entities: List<ValueEntity>, top: Int = 5): ValueSummary {
    val active = entities.filter { !it.archived }
    val byId = active.associateBy { it.id }
    val children = active.groupBy { it.parentId }
    val items = active.filter { !it.isLocation }
    fun value(e: ValueEntity) = if (e.isLocation) 0.0 else e.price * e.quantity
    val memo = HashMap<String, Double>()
    fun subtree(id: String, depth: Int = 0): Double = memo.getOrPut(id) {
        if (depth > 64) return@getOrPut 0.0
        val self = byId[id]?.let(::value) ?: 0.0
        self + children[id].orEmpty().sumOf { subtree(it.id, depth + 1) }
    }
    // Korzenie: lokalizacje bez rodzica (albo z rodzicem spoza listy, np. zarchiwizowanym).
    var level = active.filter { it.isLocation && (it.parentId == null || it.parentId !in byId) }
    var guard = 0
    while (level.size == 1 && guard++ < 8) {
        val sub = children[level[0].id].orEmpty().filter { it.isLocation }
        if (sub.isEmpty()) break
        level = sub
    }
    return ValueSummary(
        total = items.sumOf(::value),
        items = items.size,
        priced = items.count { it.price > 0 },
        topLocations = level.map { LocationValue(it.id, it.name, subtree(it.id)) }
            .filter { it.total > 0 }
            .sortedByDescending { it.total }
            .take(top),
    )
}
