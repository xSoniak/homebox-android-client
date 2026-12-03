// SPDX-FileCopyrightText: 2026 HomeBox Android Client contributors
// SPDX-License-Identifier: AGPL-3.0-or-later

package pl.homebox.client.domain.model

/**
 * Co zawiera zeskanowany kod.
 *
 * Etykiety drukowane przez HomeBox (sprawdzone na serwerze 0.27.1, GET /labelmaker/...):
 *  - przedmiot:    "/item/<uuid>"
 *  - lokalizacja:  "/location/<uuid>"
 *  - numer zasobu: "/a/000-123"
 * Gdy na serwerze ustawiony jest adres bazowy etykiet, przed ścieżką jest pełny adres
 * (np. "https://box.example.pl/item/<uuid>") – domena jest ignorowana.
 */
sealed interface ScanTarget {
    data class Entity(val id: String) : ScanTarget
    data class Asset(val assetId: String) : ScanTarget
    /** Link z zaproszeniem do kolekcji („…/?token=KOD”). */
    data class Invite(val token: String) : ScanTarget
    data class Unknown(val raw: String) : ScanTarget
}

object ScanParser {

    private val UUID = Regex("[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}")
    /** Numer zasobu HomeBox: "000-123" (cyfry-cyfry), opcjonalnie z "#" na początku. */
    private val ASSET = Regex("#?(\\d{1,6}-\\d{1,6})")
    private val ENTITY_SEGMENTS = setOf("item", "items", "location", "locations", "entity", "entities")
    private val ASSET_SEGMENTS = setOf("a", "asset", "assets")

    fun parse(raw: String): ScanTarget {
        val text = raw.trim()
        if (text.isEmpty()) return ScanTarget.Unknown(raw)

        // Link z zaproszeniem do kolekcji (np. z kodu QR w oknie „Zaproś”).
        if (InviteCode.isInviteLink(text)) InviteCode.extract(text)?.let { return ScanTarget.Invite(it) }

        // Sam numer zasobu albo samo UUID.
        ASSET.matchEntire(text)?.let { return ScanTarget.Asset(it.groupValues[1]) }
        if (UUID.matches(text)) return ScanTarget.Entity(text.lowercase())

        // Ścieżka lub pełny adres: weź część po domenie, bez parametrów i fragmentu (#/…).
        val path = text
            .substringAfter("://", text)
            .let { if (text.contains("://")) "/" + it.substringAfter('/', "") else it }
            .substringBefore('?')
            .replace("#/", "/")
            .substringBefore('#')
        val segments = path.split('/').filter { it.isNotBlank() }
        segments.forEachIndexed { i, seg ->
            val next = segments.getOrNull(i + 1) ?: return@forEachIndexed
            val key = seg.lowercase()
            if (key in ENTITY_SEGMENTS && UUID.matches(next)) return ScanTarget.Entity(next.lowercase())
            if (key in ASSET_SEGMENTS) {
                if (UUID.matches(next)) return ScanTarget.Entity(next.lowercase())
                ASSET.matchEntire(next)?.let { return ScanTarget.Asset(it.groupValues[1]) }
            }
        }
        return ScanTarget.Unknown(text)
    }
}
