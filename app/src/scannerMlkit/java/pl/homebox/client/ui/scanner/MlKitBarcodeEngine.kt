// SPDX-FileCopyrightText: 2026 HomeBox Android Client contributors
// SPDX-License-Identifier: AGPL-3.0-or-later

package pl.homebox.client.ui.scanner

import android.content.Context
import androidx.camera.core.ImageAnalysis
import androidx.camera.mlkit.vision.MlKitAnalyzer
import androidx.camera.view.LifecycleCameraController
import com.google.mlkit.vision.barcode.BarcodeScannerOptions
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import java.util.concurrent.Executor

/** Wariant `homebox.scanner=mlkit`: Google ML Kit z wbudowanym modelem (działa bez Usług Google Play). */
@Suppress("UNUSED_PARAMETER")
fun createBarcodeEngine(context: Context): BarcodeEngine = MlKitBarcodeEngine()

private class MlKitBarcodeEngine : BarcodeEngine {
    private val scanner = BarcodeScanning.getClient(
        BarcodeScannerOptions.Builder()
            .setBarcodeFormats(
                Barcode.FORMAT_QR_CODE,
                Barcode.FORMAT_DATA_MATRIX,
                Barcode.FORMAT_CODE_128,
                Barcode.FORMAT_EAN_13,
                Barcode.FORMAT_EAN_8,
                Barcode.FORMAT_UPC_A,
            )
            .build()
    )

    override fun attach(controller: LifecycleCameraController, mainExecutor: Executor, onCodes: (List<String>) -> Unit) {
        controller.setImageAnalysisAnalyzer(
            mainExecutor,
            MlKitAnalyzer(listOf(scanner), ImageAnalysis.COORDINATE_SYSTEM_ORIGINAL, mainExecutor) { result ->
                // Najpierw kody QR (etykiety HomeBox), potem pozostałe; pusta lista też się liczy.
                val codes = result.getValue(scanner).orEmpty()
                    .filter { !it.rawValue.isNullOrBlank() }
                    .sortedByDescending { it.format == Barcode.FORMAT_QR_CODE }
                    .mapNotNull { it.rawValue }
                onCodes(codes)
            },
        )
    }

    override fun close() = scanner.close()
}
