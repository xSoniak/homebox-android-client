// SPDX-FileCopyrightText: 2026 HomeBox Android Client contributors
// SPDX-License-Identifier: AGPL-3.0-or-later

package pl.homebox.client.domain.model

import androidx.annotation.StringRes
import pl.homebox.client.R
import pl.homebox.client.util.str

/**
 * Format etykiet do druku. Wymiary w milimetrach.
 *
 * Arkusze A4 pasują do popularnych arkuszy samoprzylepnych (np. 70 × 37 mm – 24 na arkusz),
 * formaty „rolka” to jedna etykieta na stronę dla drukarek etykiet (np. 62 × 29 mm).
 */
enum class LabelFormat(
    @StringRes private val titleRes: Int,
    val pageWidthMm: Float,
    val pageHeightMm: Float,
    val columns: Int,
    val rows: Int,
    val labelWidthMm: Float,
    val labelHeightMm: Float,
    /** Zwykła kartka: każda etykieta ma własny rozmiar ([LabelSize]), układane jedna przy drugiej. */
    val plain: Boolean = false,
) {
    PLAIN_A4(R.string.label_format_plain_a4, 210f, 297f, 1, 1, 0f, 0f, plain = true),
    A4_4X10(R.string.label_format_a4_4x10, 210f, 297f, 4, 10, 52.5f, 29.7f),
    A4_3X8(R.string.label_format_a4_3x8, 210f, 297f, 3, 8, 70f, 37f),
    A4_2X4(R.string.label_format_a4_2x4, 210f, 297f, 2, 4, 105f, 74f),
    ROLL_62X29(R.string.label_format_roll_62x29, 62f, 29f, 1, 1, 62f, 29f),
    ROLL_50X30(R.string.label_format_roll_50x30, 50f, 30f, 1, 1, 50f, 30f);

    val title: String get() = str(titleRes)

    val perPage: Int get() = columns * rows

    /** Arkusz naklejek z wieloma polami (można pominąć pola już zużyte). */
    val isSheet: Boolean get() = !plain && perPage > 1

    /** Strona A4 (arkusz albo zwykła kartka) – w przeciwieństwie do rolki drukarki etykiet. */
    val isA4: Boolean get() = plain || isSheet

    /**
     * Położenie pola [slot] (0 = lewe górne, kolejne wierszami) na stronie.
     * Siatka jest wyśrodkowana na stronie – arkusze mają zwykle równe marginesy.
     */
    fun slotRect(slot: Int): RectMm {
        require(slot in 0 until perPage) { "slot $slot poza arkuszem" }
        val marginX = (pageWidthMm - columns * labelWidthMm) / 2f
        val marginY = (pageHeightMm - rows * labelHeightMm) / 2f
        val col = slot % columns
        val row = slot / columns
        val left = marginX + col * labelWidthMm
        val top = marginY + row * labelHeightMm
        return RectMm(left, top, left + labelWidthMm, top + labelHeightMm)
    }

    companion object {
        fun fromName(name: String?): LabelFormat = entries.firstOrNull { it.name == name } ?: A4_3X8

        /** Margines zwykłej kartki (większość drukarek nie drukuje przy samej krawędzi). */
        const val PLAIN_MARGIN_MM = 8f
    }
}

/** Rozmiar etykiety na zwykłej kartce – np. mała na pudełeczko, duża na karton. */
enum class LabelSize(@StringRes private val titleRes: Int, val widthMm: Float, val heightMm: Float) {
    SMALL(R.string.label_size_small, 50f, 25f),
    MEDIUM(R.string.label_size_medium, 70f, 37f),
    LARGE(R.string.label_size_large, 105f, 74f),
    XLARGE(R.string.label_size_xlarge, 148f, 105f);

    val title: String get() = str(titleRes)

    companion object {
        fun fromName(name: String?): LabelSize = entries.firstOrNull { it.name == name } ?: MEDIUM
    }
}

/** Etykieta położona na stronie: [index] – która z kolei, [rect] – gdzie. */
data class PlacedLabel(val index: Int, val rect: RectMm)

/**
 * Układa etykiety różnych rozmiarów na kartkach (wiersz po wierszu, w kolejności).
 * Etykiety stykają się krawędziami – wspólne linie cięcia oszczędzają papier.
 * Etykieta większa niż kartka trafia na osobną stronę (zostanie przycięta).
 */
fun packLabels(sizes: List<Pair<Float, Float>>, pageWidth: Float, pageHeight: Float, margin: Float): List<List<PlacedLabel>> {
    val pages = mutableListOf<MutableList<PlacedLabel>>()
    var page = mutableListOf<PlacedLabel>()
    var x = margin
    var y = margin
    var rowHeight = 0f
    val right = pageWidth - margin
    val bottom = pageHeight - margin
    val eps = 0.01f
    sizes.forEachIndexed { index, (w, h) ->
        if (x + w > right + eps && x > margin) { // nowy wiersz
            x = margin
            y += rowHeight
            rowHeight = 0f
        }
        if (y + h > bottom + eps && page.isNotEmpty()) { // nowa strona
            pages += page
            page = mutableListOf()
            x = margin
            y = margin
            rowHeight = 0f
        }
        page += PlacedLabel(index, RectMm(x, y, x + w, y + h))
        x += w
        rowHeight = maxOf(rowHeight, h)
    }
    if (page.isNotEmpty()) pages += page
    return pages
}

data class RectMm(val left: Float, val top: Float, val right: Float, val bottom: Float) {
    val width: Float get() = right - left
    val height: Float get() = bottom - top
}

/**
 * Rozkład etykiet na strony: dla każdej strony lista pól, a w polu indeks etykiety
 * albo null (puste pole). [skip] – ile pierwszych pól pierwszego arkusza pominąć
 * (np. arkusz częściowo już zużyty).
 */
fun paginateLabels(count: Int, perPage: Int, skip: Int = 0): List<List<Int?>> {
    if (count <= 0) return emptyList()
    val offset = skip.coerceIn(0, perPage - 1)
    val total = offset + count
    val pages = (total + perPage - 1) / perPage
    return List(pages) { page ->
        List(perPage) { slot ->
            val index = page * perPage + slot - offset
            index.takeIf { it in 0 until count }
        }
    }
}

/**
 * Treść kodu QR na etykiecie – w tym samym formacie co etykiety drukowane przez HomeBox:
 * „/item/<id>” dla przedmiotów i pudełek, „/location/<id>” dla lokalizacji.
 * Z adresem serwera ([baseUrl]) kod otwiera też stronę HomeBox w zwykłym aparacie telefonu;
 * skaner aplikacji rozpoznaje obie postaci.
 */
fun labelQrContent(id: String, isLocation: Boolean, baseUrl: String?): String {
    val path = (if (isLocation) "/location/" else "/item/") + id
    val base = baseUrl?.trim()?.trimEnd('/')?.takeIf { it.isNotEmpty() } ?: return path
    return base + path
}

/** Jedna etykieta gotowa do narysowania. */
data class LabelData(
    val title: String,
    /** Numer zasobu bez „#” (np. „000-123”) albo null. */
    val assetId: String?,
    /** Mała linia pod nazwą – np. typ lokalizacji, gdy brak numeru. */
    val caption: String?,
    /** Gdzie leży, np. „Garaż › Regał”. */
    val path: String?,
    val qrContent: String,
)

/** Skraca ścieżkę do ostatnich [keep] poziomów („… › Regał › Pudełko”). */
fun shortLabelPath(path: List<String>, keep: Int = 2): String? {
    if (path.isEmpty()) return null
    val tail = path.takeLast(keep)
    return (if (path.size > keep) listOf("…") + tail else tail).joinToString(" › ")
}
