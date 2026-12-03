// SPDX-FileCopyrightText: 2026 HomeBox Android Client contributors
// SPDX-License-Identifier: AGPL-3.0-or-later

package pl.homebox.client.data.remote.dto

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/*
 * Modele JSON zgodne z API HomeBox v0.27.x.
 * Zweryfikowane na żywej instancji (Swagger /swagger/doc.json + prawdziwe odpowiedzi).
 *
 * W v0.27 przedmioty, pudełka i lokalizacje to jeden rodzaj obiektu: "entity".
 * O tym, czy encja jest lokalizacją, decyduje jej typ (EntityTypeDto.isLocation).
 * Etykiety nazywają się "tags".
 *
 * Wszystkie pola mają wartości domyślne, bo serwer pomija niektóre pola
 * lub zwraca null – dzięki temu parser się nie wywraca.
 */

@Serializable
data class StatusDto(
    val health: Boolean = false,
    val title: String? = null,
    val message: String? = null,
    val build: BuildDto? = null,
    val allowRegistration: Boolean = false,
)

@Serializable
data class BuildDto(
    val version: String? = null,
    val commit: String? = null,
)

@Serializable
data class LoginRequestDto(
    val username: String,
    val password: String,
    val stayLoggedIn: Boolean = true,
)

/** Odpowiedź z POST /users/login. Pole token zawiera już przedrostek "Bearer ". */
@Serializable
data class RegisterRequestDto(
    val name: String,
    val email: String,
    val password: String,
    /** Kod zaproszenia; pusty = nowe konto dostaje własną kolekcję. */
    val token: String = "",
)

@Serializable
data class TokenResponseDto(
    val token: String,
    val expiresAt: String? = null,
    val attachmentToken: String? = null,
)

/**
 * Odpowiedź z GET /users/refresh. UWAGA: pole nazywa się "raw" i NIE zawiera
 * przedrostka "Bearer ". Stary token przestaje działać po odświeżeniu.
 */
@Serializable
data class RefreshResponseDto(
    val raw: String,
    val expiresAt: String? = null,
    val attachmentToken: String? = null,
)

@Serializable
data class ErrorResponseDto(
    val error: String? = null,
    val fields: String? = null,
)

@Serializable
data class EntityListDto(
    val items: List<EntitySummaryDto> = emptyList(),
    val page: Int = 1,
    val pageSize: Int = 0,
    val total: Int = 0,
)

@Serializable
data class EntityTypeDto(
    val id: String,
    val name: String = "",
    val description: String? = null,
    val isLocation: Boolean = false,
    val icon: String? = null,
)

@Serializable
data class TagDto(
    val id: String,
    val name: String = "",
    val parentId: String? = null,
    val description: String? = null,
    val color: String? = null,
    val icon: String? = null,
)

@Serializable
data class EntitySummaryDto(
    val id: String,
    val name: String = "",
    val assetId: String? = null,
    val description: String? = null,
    val quantity: Double = 0.0,
    val insured: Boolean = false,
    val archived: Boolean = false,
    val createdAt: String? = null,
    val updatedAt: String? = null,
    val purchasePrice: Double = 0.0,
    val parent: EntitySummaryDto? = null,
    val entityType: EntityTypeDto? = null,
    val tags: List<TagDto> = emptyList(),
    val imageId: String? = null,
    val thumbnailId: String? = null,
    val itemCount: Double? = null,
)

@Serializable
data class EntityDto(
    val id: String,
    val name: String = "",
    val assetId: String? = null,
    val description: String? = null,
    val quantity: Double = 0.0,
    val insured: Boolean = false,
    val archived: Boolean = false,
    val createdAt: String? = null,
    val updatedAt: String? = null,
    val parent: EntitySummaryDto? = null,
    val location: EntitySummaryDto? = null,
    val locationId: String? = null,
    val entityType: EntityTypeDto? = null,
    val tags: List<TagDto> = emptyList(),
    val children: List<EntitySummaryDto> = emptyList(),
    val attachments: List<AttachmentDto> = emptyList(),
    val fields: List<CustomFieldDto> = emptyList(),
    val imageId: String? = null,
    val thumbnailId: String? = null,
    val serialNumber: String? = null,
    val modelNumber: String? = null,
    val manufacturer: String? = null,
    val lifetimeWarranty: Boolean = false,
    val warrantyExpires: String? = null,
    val warrantyDetails: String? = null,
    val purchaseDate: String? = null,
    val purchaseFrom: String? = null,
    val purchasePrice: Double = 0.0,
    val soldDate: String? = null,
    val soldTo: String? = null,
    val soldPrice: Double = 0.0,
    val soldNotes: String? = null,
    val notes: String? = null,
    val syncChildEntityLocations: Boolean = false,
    val itemCount: Double? = null,
)

/** Załącznik encji. Typy: "photo", "manual", "warranty", "receipt", "attachment". */
@Serializable
data class AttachmentDto(
    val id: String,
    val type: String = "attachment",
    val primary: Boolean = false,
    val title: String? = null,
    val mimeType: String? = null,
    val createdAt: String? = null,
    val thumbnail: ThumbnailDto? = null,
)

/** Miniatura – UWAGA: serwer zwraca ją w snake_case (mime_type), inaczej niż resztę. */
@Serializable
data class ThumbnailDto(
    val id: String,
    val type: String? = null,
    val title: String? = null,
    @SerialName("mime_type") val mimeType: String? = null,
)

/** Pole dodatkowe. type: "text", "number", "boolean", "time". */
@Serializable
data class CustomFieldDto(
    val id: String? = null,
    val name: String = "",
    val type: String = "text",
    val textValue: String? = null,
    val numberValue: Long? = null,
    val booleanValue: Boolean? = null,
)

/** Element ścieżki z GET /entities/{id}/path – od korzenia do samej encji. */
@Serializable
data class PathItemDto(
    val id: String,
    val name: String = "",
    val type: String? = null,
)

/** Węzeł drzewa z GET /entities/tree. type: "location" albo "item". */
@Serializable
data class TreeItemDto(
    val id: String,
    val name: String = "",
    val type: String = "item",
    val children: List<TreeItemDto> = emptyList(),
)

// ---------------------------------------------------------------------------
// Zapis. Sprawdzone na serwerze 0.27.1:
//  - PUT /entities/{id} to PEŁNA podmiana: pominięte parentId = zdjęcie z pudełka,
//    więc zawsze wysyłamy aktualne miejsce; parentId = "" daje błąd 500 (brak rodzica = null).
//  - daty w formacie "RRRR-MM-DD" lub "" (brak),
//  - pola dodatkowe z istniejącym id są aktualizowane, bez id – tworzone.
//  - DELETE pudełka NIE usuwa zawartości – zostaje bez miejsca.
// ---------------------------------------------------------------------------

@Serializable
data class EntityCreateDto(
    val name: String,
    val entityTypeId: String?,
    val parentId: String?,
    val description: String?,
    val quantity: Double?,
    val tagIds: List<String>,
    val manufacturer: String?,
    val modelNumber: String?,
)

@Serializable
data class EntityUpdateDto(
    val id: String,
    val name: String,
    val entityTypeId: String?,
    val parentId: String?,
    val description: String,
    val quantity: Double,
    val tagIds: List<String>,
    val insured: Boolean,
    val archived: Boolean,
    val assetId: String?,
    val serialNumber: String,
    val modelNumber: String,
    val manufacturer: String,
    val lifetimeWarranty: Boolean,
    val warrantyExpires: String,
    val warrantyDetails: String,
    val purchaseDate: String,
    val purchaseFrom: String,
    val purchasePrice: Double,
    val soldDate: String,
    val soldTo: String,
    val soldPrice: Double,
    val soldNotes: String,
    val notes: String,
    val syncChildEntityLocations: Boolean,
    val fields: List<CustomFieldDto>,
)

/**
 * Częściowa zmiana (PATCH) – np. sama ilość, przeniesienie do innego pudełka albo tagi.
 * Pole null = bez zmian; [tagIds] = dokładnie ta lista tagów (pusta usuwa wszystkie).
 */
@Serializable
data class EntityPatchDto(
    val id: String,
    val quantity: Double? = null,
    val parentId: String? = null,
    val tagIds: List<String>? = null,
)

@Serializable
data class TagCreateDto(
    val name: String,
    val color: String? = null,
)

/** PUT załącznika: zmiana tytułu, typu lub ustawienie jako zdjęcie główne. */
@Serializable
data class AttachmentUpdateDto(
    val title: String,
    val type: String,
    val primary: Boolean,
)

/**
 * Wpis konserwacji. Daty w formacie RRRR-MM-DD, pusty tekst = brak daty.
 * Koszt serwer wysyła i przyjmuje jako tekst (pole Go „cost,string”).
 */
@Serializable
data class MaintenanceEntryDto(
    val id: String,
    val name: String = "",
    val description: String = "",
    val completedDate: String = "",
    val scheduledDate: String = "",
    val cost: String = "0",
    /** Tylko w liście dla całej kolekcji. */
    val itemName: String? = null,
    @SerialName("itemID")
    val itemId: String? = null,
)

/** Treść POST/PUT wpisu konserwacji (musi mieć datę wykonania albo planowaną). */
@Serializable
data class MaintenanceWriteDto(
    val name: String,
    val description: String,
    val completedDate: String,
    val scheduledDate: String,
    val cost: String,
)

/** Wartość przedmiotów w lokalizacji (GET /groups/statistics/locations). */
@Serializable
data class LocationValueDto(
    val id: String,
    val name: String = "",
    val total: Double = 0.0,
)
