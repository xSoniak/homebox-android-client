// SPDX-FileCopyrightText: 2026 HomeBox Android Client contributors
// SPDX-License-Identifier: AGPL-3.0-or-later

package pl.homebox.client.ui.scanner

import android.content.Context
import android.util.Size
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.view.LifecycleCameraController
import zxingcpp.BarcodeReader
import java.util.concurrent.Executor
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

/**
 * Wariant `homebox.scanner=zxing` (domyślny): [zxing-cpp](https://github.com/zxing-cpp/zxing-cpp) –
 * rozwijana wersja ZXing w C++ (Apache-2.0), w pełni otwarte oprogramowanie.
 *
 * W porównaniu z ZXing w Javie (używanym do 0.7.0) znacznie lepiej czyta kody widziane pod kątem
 * (perspektywa), rozmyte i małe, a przy tym jest szybsza. Sama obsługuje obrót obrazu z aparatu,
 * kody w dowolnym położeniu i kody odwrócone (jasne na ciemnym).
 */
@Suppress("UNUSED_PARAMETER")
fun createBarcodeEngine(context: Context): BarcodeEngine = ZxingCppBarcodeEngine()

private class ZxingCppBarcodeEngine : BarcodeEngine {
    /** Rozpoznawanie trwa kilkanaście–kilkadziesiąt ms, więc nie na głównym wątku. */
    private val worker: ExecutorService = Executors.newSingleThreadExecutor()

    private val reader = BarcodeReader(
        BarcodeReader.Options(
            formats = setOf(
                BarcodeReader.Format.QR_CODE,
                BarcodeReader.Format.DATA_MATRIX,
                BarcodeReader.Format.CODE_128,
                BarcodeReader.Format.EAN_13,
                BarcodeReader.Format.EAN_8,
                BarcodeReader.Format.UPC_A,
            ),
            tryHarder = true,
            tryRotate = true,
            tryInvert = true,
            tryDownscale = true,
            textMode = BarcodeReader.TextMode.PLAIN,
        ),
    )

    override fun attach(controller: LifecycleCameraController, mainExecutor: Executor, onCodes: (List<String>) -> Unit) {
        // Wyższa rozdzielczość: więcej pikseli na kod, więc czyta mniejsze i dalsze etykiety
        // (zxing-cpp sam próbuje też pomniejszonej klatki, gdy kod jest duży).
        controller.imageAnalysisResolutionSelector = ResolutionSelector.Builder()
            .setResolutionStrategy(
                ResolutionStrategy(Size(1920, 1080), ResolutionStrategy.FALLBACK_RULE_CLOSEST_LOWER_THEN_HIGHER),
            )
            .build()
        controller.imageAnalysisBackpressureStrategy = ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST
        controller.setImageAnalysisAnalyzer(worker) { image ->
            val codes = runCatching { image.use { reader.read(it) } }.getOrDefault(emptyList())
                .filter { !it.text.isNullOrBlank() }
                // Najpierw kody QR (etykiety HomeBox), potem pozostałe.
                .sortedByDescending { it.format == BarcodeReader.Format.QR_CODE }
                .mapNotNull { it.text }
            mainExecutor.execute { onCodes(codes) }
        }
    }

    override fun close() = worker.shutdown()
}
