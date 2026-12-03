// SPDX-FileCopyrightText: 2026 HomeBox Android Client contributors
// SPDX-License-Identifier: AGPL-3.0-or-later

package pl.homebox.client.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LabelsTest {

    @Test
    fun sheetGridIsCenteredOnA4() {
        val f = LabelFormat.A4_3X8
        assertEquals(24, f.perPage)
        val first = f.slotRect(0)
        val last = f.slotRect(f.perPage - 1)
        assertEquals(0f, first.left, 0.01f)
        assertEquals(0.5f, first.top, 0.01f) // 8 × 37 = 296 mm → 0,5 mm marginesu u góry i dołu
        assertEquals(210f, last.right, 0.01f)
        assertEquals(296.5f, last.bottom, 0.01f)
        assertEquals(70f, f.slotRect(1).left, 0.01f)
        assertEquals(37.5f, f.slotRect(3).top, 0.01f) // drugi wiersz
    }

    @Test
    fun rollFormatIsOneLabelPerPage() {
        val f = LabelFormat.ROLL_62X29
        assertEquals(1, f.perPage)
        val r = f.slotRect(0)
        assertEquals(62f, r.width, 0.01f)
        assertEquals(29f, r.height, 0.01f)
        assertEquals(3, paginateLabels(3, f.perPage).size)
    }

    @Test
    fun skipLeavesFirstFieldsEmpty() {
        val pages = paginateLabels(count = 5, perPage = 4, skip = 2)
        assertEquals(listOf(listOf(null, null, 0, 1), listOf(2, 3, 4, null)), pages)
    }

    @Test
    fun skipIsLimitedToOneSheet() {
        // Pominięcie całego arkusza nie ma sensu – zostaje co najmniej jedno pole.
        val pages = paginateLabels(count = 1, perPage = 4, skip = 10)
        assertEquals(listOf(listOf(null, null, null, 0)), pages)
        assertTrue(paginateLabels(count = 0, perPage = 4).isEmpty())
    }

    @Test
    fun qrContentMatchesHomeBoxLabels() {
        val id = "0b8f3d1e-2c4a-4f6b-9d7e-1a2b3c4d5e6f"
        assertEquals("/item/$id", labelQrContent(id, isLocation = false, baseUrl = null))
        assertEquals("/location/$id", labelQrContent(id, isLocation = true, baseUrl = " "))
        assertEquals("https://box.example.com/item/$id", labelQrContent(id, false, "https://box.example.com/"))
        // Skaner aplikacji musi rozpoznać oba warianty.
        assertEquals(ScanTarget.Entity(id), ScanParser.parse(labelQrContent(id, false, null)))
        assertEquals(ScanTarget.Entity(id), ScanParser.parse(labelQrContent(id, true, "http://192.168.1.10:3100")))
    }

    @Test
    fun pathKeepsLastLevels() {
        assertNull(shortLabelPath(emptyList()))
        assertEquals("Garaż", shortLabelPath(listOf("Garaż")))
        assertEquals("Regał › Pudełko z kablami", shortLabelPath(listOf("Regał", "Pudełko z kablami")))
        assertEquals("… › Regał › Półka 2", shortLabelPath(listOf("Garaż", "Regał", "Półka 2")))
    }

    @Test
    fun mixedSizesArePackedRowByRow() {
        val m = LabelFormat.PLAIN_MARGIN_MM
        // Szerokość użytkowa 194 mm: dwie średnie (70) + mała (50) mieszczą się w jednym wierszu, duża już nie.
        val sizes = listOf(70f to 37f, 70f to 37f, 50f to 25f, 105f to 74f)
        val pages = packLabels(sizes, 210f, 297f, m)
        assertEquals(1, pages.size)
        val p = pages[0]
        assertEquals(RectMm(m, m, m + 70f, m + 37f), p[0].rect)
        assertEquals(m + 140f, p[2].rect.left, 0.01f)
        assertEquals(m, p[3].rect.left, 0.01f) // nowy wiersz
        assertEquals(m + 37f, p[3].rect.top, 0.01f) // pod najwyższą etykietą wiersza
    }

    @Test
    fun overflowGoesToNextPage() {
        val xl = LabelSize.XLARGE
        // Na A4 mieszczą się 2 etykiety XL (148 × 105) jedna pod drugą; trzecia idzie na następną stronę.
        val pages = packLabels(List(3) { xl.widthMm to xl.heightMm }, 210f, 297f, LabelFormat.PLAIN_MARGIN_MM)
        assertEquals(listOf(2, 1), pages.map { it.size })
        assertEquals(listOf(2), pages[1].map { it.index })
    }
}
