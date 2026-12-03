// SPDX-FileCopyrightText: 2026 HomeBox Android Client contributors
// SPDX-License-Identifier: AGPL-3.0-or-later

package pl.homebox.client.data.remote.dto

import kotlinx.serialization.Serializable

/*
 * Modele JSON dla administracji (odpowiedniki stron Profil / Kolekcja / Narzędzia w HomeBox 0.27).
 * Sprawdzone na żywym serwerze i w /swagger/doc.json.
 */

@Serializable
data class UserSelfWrapperDto(val item: UserSelfDto)

@Serializable
data class UserSelfDto(
    val id: String,
    val name: String = "",
    val email: String = "",
    val isSuperuser: Boolean = false,
    val defaultGroupId: String? = null,
    val groupIds: List<String> = emptyList(),
    val oidcIssuer: String? = null,
)

@Serializable
data class UserUpdateDto(val name: String, val email: String)

@Serializable
data class ChangePasswordDto(val current: String, val new: String)

@Serializable
data class ApiKeyDto(
    val id: String,
    val name: String = "",
    val createdAt: String? = null,
    val expiresAt: String? = null,
    val lastUsedAt: String? = null,
)

@Serializable
data class ApiKeyCreateDto(val name: String, val expiresAt: String? = null)

/** Odpowiedź po utworzeniu klucza – token widać tylko ten jeden raz. */
@Serializable
data class ApiKeyCreatedDto(
    val id: String,
    val name: String = "",
    val token: String = "",
    val expiresAt: String? = null,
)

@Serializable
data class GroupDto(
    val id: String,
    val name: String = "",
    val currency: String = "",
    val createdAt: String? = null,
)

@Serializable
data class GroupUpdateDto(val name: String, val currency: String)

@Serializable
data class CurrencyDto(
    val code: String,
    val name: String = "",
    val local: String = "",
    val symbol: String = "",
)

@Serializable
data class GroupStatisticsDto(
    val totalUsers: Int = 0,
    val totalItems: Int = 0,
    val totalLocations: Int = 0,
    val totalTags: Int = 0,
    val totalItemPrice: Double = 0.0,
    val totalWithWarranty: Int = 0,
)

@Serializable
data class MemberDto(val id: String, val name: String = "", val email: String = "")

@Serializable
data class InvitationDto(
    val id: String,
    val expiresAt: String? = null,
    val uses: Int = 0,
)

@Serializable
data class InvitationCreateDto(val uses: Int, val expiresAt: String)

/** Odpowiedź po dołączeniu do kolekcji kodem zaproszenia. */
@Serializable
data class InvitationAcceptedDto(val id: String, val name: String = "")

/** Nowe zaproszenie – token (kod do dołączenia) widać tylko raz. */
@Serializable
data class InvitationCreatedDto(
    val id: String,
    val token: String = "",
    val expiresAt: String? = null,
    val uses: Int = 0,
)

@Serializable
data class NotifierDto(
    val id: String,
    val name: String = "",
    val url: String = "",
    val isActive: Boolean = true,
    val createdAt: String? = null,
)

@Serializable
data class NotifierSaveDto(val name: String, val url: String, val isActive: Boolean)

@Serializable
data class EntityTypeSaveDto(
    val id: String? = null,
    val name: String,
    val isLocation: Boolean,
    val icon: String? = null,
    val defaultTemplateId: String? = null,
)

@Serializable
data class EntityTypeFullDto(
    val id: String,
    val name: String = "",
    val isLocation: Boolean = false,
    val icon: String? = null,
    val defaultTemplateId: String? = null,
)

@Serializable
data class TagSaveDto(
    val id: String? = null,
    val name: String,
    val color: String? = null,
    val description: String? = null,
    val icon: String? = null,
    val parentId: String? = null,
)

@Serializable
data class TagFullDto(
    val id: String,
    val name: String = "",
    val color: String? = null,
    val description: String? = null,
    val icon: String? = null,
    val parentId: String? = null,
)

@Serializable
data class ActionResultDto(val completed: Int = 0)

@Serializable
data class WipeInventoryDto(
    val wipeLocations: Boolean,
    val wipeTags: Boolean,
    val wipeMaintenance: Boolean,
)

@Serializable
data class ExportListDto(val items: List<ExportDto> = emptyList())

/** Kopia zapasowa kolekcji (archiwum ZIP budowane na serwerze). status: pending / running / completed / failed. */
@Serializable
data class ExportDto(
    val id: String,
    val kind: String = "export",
    val status: String = "",
    val progress: Int = 0,
    val sizeBytes: Long = 0,
    val createdAt: String? = null,
    val error: String? = null,
)

@Serializable
data class GroupCreateDto(val name: String)

@Serializable
data class NotifierTestDto(val url: String)
