// SPDX-FileCopyrightText: 2026 HomeBox Android Client contributors
// SPDX-License-Identifier: AGPL-3.0-or-later

package pl.homebox.client.ui.scanner

import androidx.camera.view.LifecycleCameraController
import java.util.concurrent.Executor

/**
 * Silnik rozpoznawania kodów w podglądzie z aparatu.
 *
 * Implementacja jest wybierana przy budowaniu (`homebox.scanner` w gradle.properties):
 * - `zxing` (domyślnie) – zxing-cpp, w pełni otwarte oprogramowanie (Apache-2.0), katalog `src/scannerZxing`;
 * - `mlkit` – Google ML Kit (zamknięta biblioteka, model wbudowany), katalog `src/scannerMlkit`.
 *
 * Każdy z tych katalogów zawiera funkcję `createBarcodeEngine(context)`. Oba rozpoznają
 * QR, Data Matrix, Code 128, EAN-13, EAN-8 i UPC-A.
 */
interface BarcodeEngine {
    /**
     * Podpina analizę obrazu do [controller]. [onCodes] jest wołane na [mainExecutor] dla każdej
     * przeanalizowanej klatki – z odczytanymi kodami (najpierw QR) albo z pustą listą.
     */
    fun attach(controller: LifecycleCameraController, mainExecutor: Executor, onCodes: (List<String>) -> Unit)

    /** Zwalnia zasoby (po zamknięciu ekranu skanera). */
    fun close()
}
