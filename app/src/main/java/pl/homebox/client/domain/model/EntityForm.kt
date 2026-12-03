// SPDX-FileCopyrightText: 2026 HomeBox Android Client contributors
// SPDX-License-Identifier: AGPL-3.0-or-later

package pl.homebox.client.domain.model

import kotlinx.serialization.Serializable

/** Typ pola dodatkowego. */
@Serializable
enum class FieldType(val apiValue: String, val label: String) {
    TEXT("text", "Tekst"),
    NUMBER("number", "Liczba"),
    BOOLEAN("boolean", "Tak/Nie");

    companion object {
        fun from(value: String?): FieldType = entries.firstOrNull { it.apiValue == value } ?: TEXT
    }
}

/** Pole dodatkowe w trakcie edycji. id = null dla nowego pola. */
@Serializable
data class FieldDraft(
    val key: Long,
    val id: String? = null,
    val name: String = "",
    val type: FieldType = FieldType.TEXT,
    val text: String = "",
    val bool: Boolean = false,
)

/**
 * Zawartość formularza dodawania/edycji. Daty jako "RRRR-MM-DD" (pusty tekst = brak),
 * liczby jako tekst wpisany przez użytkownika (przecinek lub kropka).
 *
 * Serializowalny – zmiany zrobione offline czekają w kolejce jako formularz.
 */
@Serializable
data class EntityForm(
    val name: String = "",
    val typeId: String? = null,
    val parentId: String? = null,
    val quantity: String = "1",
    val description: String = "",
    val tagIds: Set<String> = emptySet(),
    val manufacturer: String = "",
    val modelNumber: String = "",
    val serialNumber: String = "",
    val notes: String = "",
    val insured: Boolean = false,
    val purchaseDate: String = "",
    val purchaseFrom: String = "",
    val purchasePrice: String = "",
    val lifetimeWarranty: Boolean = false,
    val warrantyExpires: String = "",
    val warrantyDetails: String = "",
    val fields: List<FieldDraft> = emptyList(),
) {
    val quantityValue: Double? get() = quantity.replace(',', '.').trim().toDoubleOrNull()
    val priceValue: Double? get() = purchasePrice.replace(',', '.').trim().ifEmpty { "0" }.toDoubleOrNull()
}

/** Formularz wypełniony danymi encji (do edycji i do łączenia zmian). */
fun EntityDetail.toForm(nextKey: () -> Long): EntityForm = EntityForm(
    name = name,
    typeId = type?.id,
    parentId = parent?.id,
    quantity = quantity.let { if (it % 1.0 == 0.0) it.toLong().toString() else it.toString() },
    description = description.orEmpty(),
    tagIds = tags.map { it.id }.toSet(),
    manufacturer = manufacturer.orEmpty(),
    modelNumber = modelNumber.orEmpty(),
    serialNumber = serialNumber.orEmpty(),
    notes = notes.orEmpty(),
    insured = insured,
    purchaseDate = purchaseDate?.take(10).orEmpty(),
    purchaseFrom = purchaseFrom.orEmpty(),
    purchasePrice = if (purchasePrice > 0) purchasePrice.toString() else "",
    lifetimeWarranty = lifetimeWarranty,
    warrantyExpires = warrantyExpires?.take(10).orEmpty(),
    warrantyDetails = warrantyDetails.orEmpty(),
    fields = fields.map { f ->
        FieldDraft(
            key = nextKey(),
            id = f.id,
            name = f.name,
            type = FieldType.from(f.type),
            text = when (val v = f.value) {
                is CustomFieldValue.Text -> v.value
                is CustomFieldValue.Number -> v.value.toString()
                is CustomFieldValue.Bool -> ""
            },
            bool = (f.value as? CustomFieldValue.Bool)?.value ?: false,
        )
    },
)

/**
 * Łączy zmiany użytkownika z aktualnym stanem na serwerze („scalanie trójstronne”).
 *
 * [base] = jak wyglądał formularz po otwarciu, `this` = po edycji, [current] = co jest
 * teraz na serwerze. Bierzemy z formularza tylko pola, które użytkownik faktycznie
 * zmienił – resztę z serwera. Dzięki temu zmiana zrobiona offline (np. w piwnicy) nie
 * nadpisze tego, co ktoś inny zmienił w międzyczasie w innych polach.
 */
fun EntityForm.mergedWith(base: EntityForm, current: EntityForm): EntityForm {
    fun <T> pick(mine: T, original: T, server: T): T = if (mine != original) mine else server
    fun List<FieldDraft>.comparable() = map { listOf(it.id, it.name, it.type, it.text, it.bool) }
    return EntityForm(
        name = pick(name, base.name, current.name),
        typeId = pick(typeId, base.typeId, current.typeId),
        parentId = pick(parentId, base.parentId, current.parentId),
        quantity = if (quantityValue != base.quantityValue) quantity else current.quantity,
        description = pick(description, base.description, current.description),
        tagIds = pick(tagIds, base.tagIds, current.tagIds),
        manufacturer = pick(manufacturer, base.manufacturer, current.manufacturer),
        modelNumber = pick(modelNumber, base.modelNumber, current.modelNumber),
        serialNumber = pick(serialNumber, base.serialNumber, current.serialNumber),
        notes = pick(notes, base.notes, current.notes),
        insured = pick(insured, base.insured, current.insured),
        purchaseDate = pick(purchaseDate, base.purchaseDate, current.purchaseDate),
        purchaseFrom = pick(purchaseFrom, base.purchaseFrom, current.purchaseFrom),
        purchasePrice = if (priceValue != base.priceValue) purchasePrice else current.purchasePrice,
        lifetimeWarranty = pick(lifetimeWarranty, base.lifetimeWarranty, current.lifetimeWarranty),
        warrantyExpires = pick(warrantyExpires, base.warrantyExpires, current.warrantyExpires),
        warrantyDetails = pick(warrantyDetails, base.warrantyDetails, current.warrantyDetails),
        fields = if (fields.comparable() != base.fields.comparable()) fields else current.fields,
    )
}
