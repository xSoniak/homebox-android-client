// SPDX-FileCopyrightText: 2026 HomeBox Android Client contributors
// SPDX-License-Identifier: AGPL-3.0-or-later

package pl.homebox.client.ui.components

import androidx.core.graphics.set
import androidx.core.graphics.createBitmap
import android.graphics.Bitmap
import android.graphics.Color
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel

/** Kod QR z tekstu [content] (czarny na białym, z marginesem – czytelny także w ciemnym motywie). */
@Composable
fun QrImage(content: String, contentDescription: String?, modifier: Modifier = Modifier, size: Dp = 200.dp) {
    val bitmap = remember(content) { qrBitmap(content) }
    Image(
        bitmap = bitmap.asImageBitmap(),
        contentDescription = contentDescription,
        filterQuality = FilterQuality.None, // ostre krawędzie modułów
        modifier = modifier.background(androidx.compose.ui.graphics.Color.White).padding(8.dp).size(size),
    )
}

private fun qrBitmap(content: String): Bitmap {
    val matrix = QRCodeWriter().encode(
        content,
        BarcodeFormat.QR_CODE,
        0,
        0,
        mapOf(
            EncodeHintType.MARGIN to 1,
            EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.M,
            EncodeHintType.CHARACTER_SET to "UTF-8",
        ),
    )
    val bitmap = createBitmap(matrix.width, matrix.height)
    for (y in 0 until matrix.height) {
        for (x in 0 until matrix.width) {
            bitmap[x, y] = if (matrix[x, y]) Color.BLACK else Color.WHITE
        }
    }
    return bitmap
}
