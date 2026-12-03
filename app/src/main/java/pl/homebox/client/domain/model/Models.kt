// SPDX-FileCopyrightText: 2026 HomeBox Android Client contributors
// SPDX-License-Identifier: AGPL-3.0-or-later

package pl.homebox.client.domain.model

import androidx.annotation.StringRes
import pl.homebox.client.R
import pl.homebox.client.util.str

/*
 * Modele używane przez ekrany – niezależne od formatu JSON serwera.
 */

data class EntityType(
    val id: String,
    val name: String,
    val isLocation: Boolean,
)

data class Tag(
    val id: String,
    val name: String,
    val color: String?,
    val parentId: String?,
)

data class EntitySummary(
    val id: String,
    val name: String,
    val assetId: String?,
    val description: String?,
    val quantity: Double,
    val parentId: String?,
    val parentName: String?,
    val type: EntityType?,
    val tags: List<Tag>,
    /** ID załącznika do miniatury (lub zdjęcia, gdy brak miniatury). */
    val thumbnailAttachmentId: String?,
    val updatedAt: String?,
    /** Dodany lub zmieniony offline – czeka na wysłanie na serwer. */
    val pendingSync: Boolean = false,
) {
    val isLocation: Boolean get() = type?.isLocation == true
}

enum class AttachmentType(val apiValue: String, @StringRes private val labelRes: Int) {
    PHOTO("photo", R.string.attachment_photo),
    MANUAL("manual", R.string.attachment_manual),
    WARRANTY("warranty", R.string.attachment_warranty),
    RECEIPT("receipt", R.string.attachment_receipt),
    ATTACHMENT("attachment", R.string.attachment_other);

    val label: String get() = str(labelRes)

    companion object {
        fun from(value: String?): AttachmentType = entries.firstOrNull { it.apiValue == value } ?: ATTACHMENT
    }
}

data class Attachment(
    val id: String,
    val type: AttachmentType,
    val primary: Boolean,
    val title: String,
    val mimeType: String?,
    val thumbnailId: String?,
) {
    val isImage: Boolean get() = type == AttachmentType.PHOTO || mimeType?.startsWith("image/") == true
}

sealed interface CustomFieldValue {
    data class Text(val value: String) : CustomFieldValue
    data class Number(val value: Long) : CustomFieldValue
    data class Bool(val value: Boolean) : CustomFieldValue
}

data class CustomField(
    val id: String?,
    val name: String,
    val type: String,
    val value: CustomFieldValue,
)

data class PathItem(val id: String, val name: String)

data class EntityDetail(
    val id: String,
    val name: String,
    val assetId: String?,
    val description: String?,
    val quantity: Double,
    val type: EntityType?,
    val parent: EntitySummary?,
    val location: EntitySummary?,
    val tags: List<Tag>,
    val children: List<EntitySummary>,
    val attachments: List<Attachment>,
    val fields: List<CustomField>,
    val manufacturer: String?,
    val modelNumber: String?,
    val serialNumber: String?,
    val notes: String?,
    val purchaseDate: String?,
    val purchaseFrom: String?,
    val purchasePrice: Double,
    val warrantyExpires: String?,
    val warrantyDetails: String?,
    val lifetimeWarranty: Boolean,
    val insured: Boolean,
    val archived: Boolean,
    val createdAt: String?,
    val updatedAt: String?,
) {
    val isLocation: Boolean get() = type?.isLocation == true
    val photos: List<Attachment> get() = attachments.filter { it.isImage }.sortedByDescending { it.primary }
    val documents: List<Attachment> get() = attachments.filterNot { it.isImage }
}

enum class SortOrder(val apiField: String, val direction: String, @StringRes private val labelRes: Int) {
    NAME_ASC("name", "asc", R.string.sort_name_asc),
    NAME_DESC("name", "desc", R.string.sort_name_desc),
    UPDATED_DESC("updatedAt", "desc", R.string.sort_updated),
    CREATED_DESC("createdAt", "desc", R.string.sort_created),
    ASSET_ID_ASC("assetId", "asc", R.string.sort_asset_id);

    val label: String get() = str(labelRes)
}

/** Kryteria listy przedmiotów. */
data class ItemQuery(
    val text: String = "",
    val sort: SortOrder = SortOrder.NAME_ASC,
    val parentIds: List<String> = emptyList(),
    val tagIds: List<String> = emptyList(),
    val matchAllTags: Boolean = false,
)

data class ServerInfo(
    val title: String,
    val version: String?,
    /** Serwer pozwala zakładać konta bez zaproszenia. */
    val allowRegistration: Boolean = false,
)
