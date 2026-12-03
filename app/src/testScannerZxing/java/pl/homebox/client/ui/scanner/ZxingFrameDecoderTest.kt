package pl.homebox.client.ui.scanner

import com.google.zxing.BarcodeFormat
import com.google.zxing.MultiFormatWriter
import com.google.zxing.common.BitMatrix
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Dekoder ZXing na sztucznych „klatkach z aparatu” (kod na szarym tle, w różnych położeniach). */
class ZxingFrameDecoderTest {

    private val decoder = ZxingFrameDecoder()

    /** Klatka [width]×[height] z kodem [matrix] w powiększeniu [scale], przesuniętym o ([left], [top]). */
    private fun frame(matrix: BitMatrix, width: Int, height: Int, scale: Int, left: Int, top: Int): ByteArray {
        val luma = ByteArray(width * height) { 170.toByte() }
        // Biała etykieta z marginesem 2 modułów wokół kodu (jak na wydruku).
        val m = 2 * scale
        for (y in -m until matrix.height * scale + m) for (x in -m until matrix.width * scale + m) {
            val inside = x >= 0 && y >= 0 && x < matrix.width * scale && y < matrix.height * scale
            val dark = inside && matrix[x / scale, y / scale]
            luma[(top + y) * width + left + x] = (if (dark) 20 else 235).toByte()
        }
        return luma
    }

    private fun rotated(luma: ByteArray, width: Int, height: Int) = ByteArray(width * height).also { rotate90(luma, it, width, height) }

    @Test
    fun readsInvitationQr() {
        val link = "https://box.example.com/?token=ABCDEFGHIJKLMNOPQRSTUVWXYZ"
        val qr = MultiFormatWriter().encode(link, BarcodeFormat.QR_CODE, 0, 0, mapOf(com.google.zxing.EncodeHintType.MARGIN to 2))
        val luma = frame(qr, 640, 480, 6, 120, 60)
        assertEquals(listOf(link), decoder.decodeLuma(luma, 640, 480))
    }

    @Test
    fun readsQrTurnedSideways() {
        val text = "https://box.example.com/item/0d9c8f4e-1a2b-4c3d-9e8f-123456789abc"
        val qr = MultiFormatWriter().encode(text, BarcodeFormat.QR_CODE, 0, 0, mapOf(com.google.zxing.EncodeHintType.MARGIN to 2))
        val luma = rotated(frame(qr, 640, 480, 5, 150, 40), 640, 480)
        assertEquals(listOf(text), decoder.decodeLuma(luma, 480, 640))
    }

    @Test
    fun readsVerticalBarcodeLikePortraitPhone() {
        // Kod kreskowy poziomo na etykiecie, telefon pionowo → w klatce z aparatu kreski leżą poziomo.
        val ean = "5901234123457"
        val bars = MultiFormatWriter().encode(ean, BarcodeFormat.EAN_13, 0, 60)
        val horizontal = frame(bars, 640, 480, 3, 50, 150)
        val sideways = rotated(horizontal, 640, 480)
        assertEquals(listOf(ean), decoder.decodeLuma(horizontal, 640, 480))
        assertEquals(listOf(ean), decoder.decodeLuma(sideways, 480, 640))
    }

    @Test
    fun readsDataMatrixAndCode128() {
        val dm = MultiFormatWriter().encode("000-123", BarcodeFormat.DATA_MATRIX, 0, 0)
        // ZXing szuka Data Matrix od środka klatki – w aplikacji to środek celownika.
        assertEquals(listOf("000-123"), decoder.decodeLuma(frame(dm, 640, 480, 8, 272, 192), 640, 480))
        val c128 = MultiFormatWriter().encode("000-123", BarcodeFormat.CODE_128, 0, 80)
        assertEquals(listOf("000-123"), decoder.decodeLuma(frame(c128, 640, 480, 3, 60, 150), 640, 480))
    }

    @Test
    fun emptyFrameGivesNothing() {
        assertTrue(decoder.decodeLuma(ByteArray(640 * 480) { 128.toByte() }, 640, 480).isEmpty())
    }

    @Test
    fun rotationIsClockwise() {
        // 2×3 → 3×2:  a b      e c a
        //             c d  →   f d b
        //             e f
        val src = byteArrayOf(1, 2, 3, 4, 5, 6)
        assertEquals(listOf<Byte>(5, 3, 1, 6, 4, 2), rotated(src, 2, 3).toList())
    }
}
