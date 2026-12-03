package pl.homebox.client.ui.scanner

import android.content.Context
import android.util.Size
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.view.LifecycleCameraController
import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.LuminanceSource
import com.google.zxing.MultiFormatReader
import com.google.zxing.NotFoundException
import com.google.zxing.PlanarYUVLuminanceSource
import com.google.zxing.ReaderException
import com.google.zxing.common.HybridBinarizer
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executor
import java.util.concurrent.Executors

/** Wariant `homebox.scanner=zxing` (domyślny): ZXing – w pełni otwarte oprogramowanie (Apache-2.0). */
@Suppress("UNUSED_PARAMETER")
fun createBarcodeEngine(context: Context): BarcodeEngine = ZxingBarcodeEngine()

private class ZxingBarcodeEngine : BarcodeEngine {
    /** Rozpoznawanie trwa kilka–kilkanaście ms, więc nie na głównym wątku. */
    private val worker: ExecutorService = Executors.newSingleThreadExecutor()
    private val decoder = ZxingFrameDecoder()

    override fun attach(controller: LifecycleCameraController, mainExecutor: Executor, onCodes: (List<String>) -> Unit) {
        // Wyższa rozdzielczość niż domyślne 640×480 – ZXing czyta wtedy mniejsze i dalsze etykiety.
        controller.imageAnalysisResolutionSelector = ResolutionSelector.Builder()
            .setResolutionStrategy(
                ResolutionStrategy(Size(1280, 720), ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER),
            )
            .build()
        controller.imageAnalysisBackpressureStrategy = ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST
        controller.setImageAnalysisAnalyzer(worker) { image ->
            val codes = image.use { decoder.decode(it) }
            mainExecutor.execute { onCodes(codes) }
        }
    }

    override fun close() = worker.shutdown()
}

/**
 * Odczyt kodów z jednej klatki (jasność z płaszczyzny Y obrazu YUV).
 *
 * Kody QR i Data Matrix czytają się w każdym położeniu. Kody kreskowe (EAN, Code 128) ZXing czyta
 * tylko poziomo, a obraz z aparatu jest zwykle obrócony o 90° względem telefonu trzymanego pionowo –
 * dlatego przy braku wyniku próbujemy jeszcze klatki obróconej.
 */
internal class ZxingFrameDecoder {
    private val reader = MultiFormatReader().apply {
        setHints(
            mapOf(
                DecodeHintType.POSSIBLE_FORMATS to listOf(
                    BarcodeFormat.QR_CODE,
                    BarcodeFormat.DATA_MATRIX,
                    BarcodeFormat.CODE_128,
                    BarcodeFormat.EAN_13,
                    BarcodeFormat.EAN_8,
                    BarcodeFormat.UPC_A,
                ),
                // Etykiety drukowane jasnym kodem na ciemnym tle też się zdarzają.
                DecodeHintType.ALSO_INVERTED to true,
                DecodeHintType.CHARACTER_SET to "UTF-8",
            ),
        )
    }

    private var buffer = ByteArray(0)
    private var rotated = ByteArray(0)

    fun decode(image: ImageProxy): List<String> = decodeLuma(lumaOf(image, image.width, image.height), image.width, image.height)

    /** Odczyt z jasności [luma] (width × height, wiersz po wierszu). */
    fun decodeLuma(luma: ByteArray, width: Int, height: Int): List<String> {
        val source = PlanarYUVLuminanceSource(luma, width, height, 0, 0, width, height, false)
        decode(source)?.let { return listOf(it) }
        if (rotated.size < width * height) rotated = ByteArray(width * height)
        rotate90(luma, rotated, width, height)
        val turned = PlanarYUVLuminanceSource(rotated, height, width, 0, 0, height, width, false)
        return listOfNotNull(decode(turned))
    }

    private fun decode(source: LuminanceSource): String? = try {
        reader.decodeWithState(BinaryBitmap(HybridBinarizer(source))).text?.takeIf { it.isNotBlank() }
    } catch (_: NotFoundException) {
        null
    } catch (_: ReaderException) {
        null
    } finally {
        reader.reset()
    }

    /** Płaszczyzna Y bez dopełnienia wierszy (rowStride bywa większy niż szerokość). */
    private fun lumaOf(image: ImageProxy, width: Int, height: Int): ByteArray {
        val plane = image.planes[0]
        val data = plane.buffer.duplicate().apply { rewind() }
        val rowStride = plane.rowStride
        val pixelStride = plane.pixelStride
        if (buffer.size < width * height) buffer = ByteArray(width * height)
        if (pixelStride == 1 && rowStride == width) {
            data.get(buffer, 0, width * height)
        } else if (pixelStride == 1) {
            for (y in 0 until height) {
                data.position(y * rowStride)
                data.get(buffer, y * width, width)
            }
        } else {
            for (y in 0 until height) {
                val row = y * rowStride
                for (x in 0 until width) buffer[y * width + x] = data.get(row + x * pixelStride)
            }
        }
        return buffer
    }
}

/** Obrót obrazu w odcieniach szarości o 90° zgodnie z ruchem wskazówek zegara (wynik: height × width). */
internal fun rotate90(src: ByteArray, dst: ByteArray, width: Int, height: Int) {
    var i = 0
    for (x in 0 until width) {
        for (y in height - 1 downTo 0) {
            dst[i++] = src[y * width + x]
        }
    }
}
