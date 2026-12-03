// SPDX-FileCopyrightText: 2026 HomeBox Android Client contributors
// SPDX-License-Identifier: AGPL-3.0-or-later

package pl.homebox.client.data.remote

import pl.homebox.client.data.remote.dto.AttachmentDto
import pl.homebox.client.data.remote.dto.CustomFieldDto
import pl.homebox.client.data.remote.dto.EntityDto
import pl.homebox.client.data.remote.dto.EntitySummaryDto
import pl.homebox.client.data.remote.dto.EntityTypeDto
import pl.homebox.client.data.remote.dto.PathItemDto
import pl.homebox.client.data.remote.dto.TagDto
import pl.homebox.client.domain.model.Attachment
import pl.homebox.client.domain.model.AttachmentType
import pl.homebox.client.domain.model.CustomField
import pl.homebox.client.domain.model.CustomFieldValue
import pl.homebox.client.domain.model.EntityDetail
import pl.homebox.client.domain.model.EntitySummary
import pl.homebox.client.domain.model.EntityType
import pl.homebox.client.domain.model.PathItem
import pl.homebox.client.domain.model.Tag

/** Serwer używa "zerowego" UUID jako „brak rodzica”. */
private const val EMPTY_UUID = "00000000-0000-0000-0000-000000000000"

private fun String?.nullIfBlankOrEmptyId(): String? = this?.takeIf { it.isNotBlank() && it != EMPTY_UUID }

fun EntityTypeDto.toDomain() = EntityType(id = id, name = name, isLocation = isLocation)

fun TagDto.toDomain() = Tag(
    id = id,
    name = name,
    color = color.nullIfBlankOrEmptyId(),
    parentId = parentId.nullIfBlankOrEmptyId(),
)

fun EntitySummaryDto.toDomain() = EntitySummary(
    id = id,
    name = name,
    assetId = assetId.nullIfBlankOrEmptyId(),
    description = description?.takeIf { it.isNotBlank() },
    quantity = quantity,
    parentId = parent?.id,
    parentName = parent?.name,
    type = entityType?.toDomain(),
    tags = tags.map { it.toDomain() },
    thumbnailAttachmentId = thumbnailId.nullIfBlankOrEmptyId() ?: imageId.nullIfBlankOrEmptyId(),
    updatedAt = updatedAt,
)

fun AttachmentDto.toDomain() = Attachment(
    id = id,
    type = AttachmentType.from(type),
    primary = primary,
    title = title.orEmpty(),
    mimeType = mimeType,
    thumbnailId = thumbnail?.id,
)

fun CustomFieldDto.toDomain() = CustomField(
    id = id,
    name = name,
    type = type,
    value = when (type) {
        "number" -> CustomFieldValue.Number(numberValue ?: 0)
        "boolean" -> CustomFieldValue.Bool(booleanValue ?: false)
        else -> CustomFieldValue.Text(textValue.orEmpty())
    },
)

fun PathItemDto.toDomain() = PathItem(id = id, name = name)

fun EntityDto.toDomain() = EntityDetail(
    id = id,
    name = name,
    assetId = assetId.nullIfBlankOrEmptyId(),
    description = description?.takeIf { it.isNotBlank() },
    quantity = quantity,
    type = entityType?.toDomain(),
    parent = parent?.toDomain(),
    location = location?.toDomain(),
    tags = tags.map { it.toDomain() },
    children = children.map { it.toDomain() },
    attachments = attachments.map { it.toDomain() },
    fields = fields.map { it.toDomain() },
    manufacturer = manufacturer?.takeIf { it.isNotBlank() },
    modelNumber = modelNumber?.takeIf { it.isNotBlank() },
    serialNumber = serialNumber?.takeIf { it.isNotBlank() },
    notes = notes?.takeIf { it.isNotBlank() },
    purchaseDate = purchaseDate?.takeIf { it.isNotBlank() && !it.startsWith("0001") },
    purchaseFrom = purchaseFrom?.takeIf { it.isNotBlank() },
    purchasePrice = purchasePrice,
    warrantyExpires = warrantyExpires?.takeIf { it.isNotBlank() && !it.startsWith("0001") },
    warrantyDetails = warrantyDetails?.takeIf { it.isNotBlank() },
    lifetimeWarranty = lifetimeWarranty,
    insured = insured,
    archived = archived,
    createdAt = createdAt,
    updatedAt = updatedAt,
)
