// SPDX-FileCopyrightText: 2026 HomeBox Android Client contributors
// SPDX-License-Identifier: AGPL-3.0-or-later

package pl.homebox.client.data.labels

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.common.BitMatrix
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import pl.homebox.client.domain.model.LabelData
import pl.homebox.client.domain.model.LabelFormat
import pl.homebox.client.domain.model.LabelSize
import pl.homebox.client.domain.model.packLabels
import pl.homebox.client.domain.model.RectMm
import pl.homebox.client.domain.model.paginateLabels
import java.io.File
import kotlin.math.max
import kotlin.math.min

/** Jedna etykieta do wydruku: ile kopii i (na zwykłej kartce) w jakim rozmiarze. */
data class LabelPrint(val data: LabelData, val copies: Int = 1, val size: LabelSize = LabelSize.MEDIUM)

/** Ustawienia wydruku etykiet. */
data class LabelOptions(
    val format: LabelFormat = LabelFormat.A4_3X8,
    /** Pominięte pola na początku pierwszego arkusza. */
    val skip: Int = 0,
    /** Cienkie ramki – przy druku na zwykłym papierze do wycięcia nożyczkami. */
    val frames: Boolean = false,
)

/**
 * Tworzy plik PDF z etykietami: kod QR po lewej, nazwa, numer zasobu i miejsce po prawej.
 * Wszystko jest rysowane wektorowo (także kod QR), więc wydruk jest ostry w każdej skali.
 */
object LabelPdfWriter {

    private const val PT_PER_MM = 72f / 25.4f

    /** Zapisuje PDF do [file]. Zwraca liczbę stron. */
    fun write(file: File, items: List<LabelPrint>, options: LabelOptions): Int {
        val format = options.format
        // Każda kopia to osobna etykieta – kopie tego samego obiektu leżą obok siebie.
        val instances = items.flatMap { item -> List(item.copies.coerceAtLeast(0)) { item } }
        val pageWidth = pt(format.pageWidthMm).toInt()
        val pageHeight = pt(format.pageHeightMm).toInt()
        // Dla każdej strony: lista (etykieta, miejsce na stronie).
        val pages: List<List<Pair<LabelPrint, RectMm>>> = if (format.plain) {
            packLabels(
                instances.map { it.size.widthMm to it.size.heightMm },
                format.pageWidthMm,
                format.pageHeightMm,
                LabelFormat.PLAIN_MARGIN_MM,
            ).map { page -> page.map { instances[it.index] to it.rect } }
        } else {
            paginateLabels(instances.size, format.perPage, if (format.isSheet) options.skip else 0).map { slots ->
                slots.mapIndexedNotNull { slot, index -> index?.let { instances[it] to format.slotRect(slot) } }
            }
        }
        val document = PdfDocument()
        try {
            pages.forEachIndexed { pageIndex, labels ->
                val page = document.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageIndex + 1).create())
                val canvas = page.canvas
                labels.forEach { (label, rectMm) ->
                    val rect = rectMm.toPoints()
                    canvas.save()
                    canvas.clipRect(RectF(0f, 0f, pageWidth.toFloat(), pageHeight.toFloat()))
                    drawLabel(canvas, rect, label.data)
                    if (options.frames) drawFrame(canvas, rect)
                    canvas.restore()
                }
                document.finishPage(page)
            }
            file.parentFile?.mkdirs()
            file.outputStream().use { document.writeTo(it) }
        } finally {
            document.close()
        }
        return pages.size
    }

    /** Podgląd pierwszej strony PDF jako obrazek o szerokości [widthPx]. */
    fun renderPreview(file: File, widthPx: Int): Bitmap? = runCatching {
        ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { fd ->
            PdfRenderer(fd).use { renderer ->
                if (renderer.pageCount == 0) return@use null
                renderer.openPage(0).use { page ->
                    val height = (widthPx.toFloat() * page.height / page.width).toInt().coerceAtLeast(1)
                    val bitmap = Bitmap.createBitmap(widthPx, height, Bitmap.Config.ARGB_8888)
                    bitmap.eraseColor(Color.WHITE)
                    page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    bitmap
                }
            }
        }
    }.getOrNull()

    // ------------------------------------------------------------------ rysowanie

    private fun drawLabel(canvas: Canvas, rect: RectF, label: LabelData) {
        val shortSide = min(rect.width(), rect.height())
        val pad = max(pt(2f), shortSide * 0.08f)
        val inner = RectF(rect.left + pad, rect.top + pad, rect.right - pad, rect.bottom - pad)

        // Kod QR: kwadrat po lewej, najwyżej 45% szerokości etykiety.
        val qrSize = min(inner.height(), inner.width() * 0.45f)
        val qrTop = inner.top + (inner.height() - qrSize) / 2f
        drawQr(canvas, label.qrContent, RectF(inner.left, qrTop, inner.left + qrSize, qrTop + qrSize))

        val textLeft = inner.left + qrSize + pad
        val textWidth = (inner.right - textLeft).toInt()
        if (textWidth <= 0) return
        drawTexts(canvas, label, textLeft, inner.top, textWidth, inner.height())
    }

    /**
     * Nazwa (pogrubiona, do 3 linii), numer zasobu i miejsce. Rozmiar czcionki jest
     * zmniejszany, aż wszystko zmieści się w polu etykiety.
     */
    private fun drawTexts(canvas: Canvas, label: LabelData, left: Float, top: Float, width: Int, height: Float) {
        var titleSize = min(height * 0.26f, pt(10f))
        val minSize = 5f
        // Najpierw zmniejszamy czcionkę, a dopiero na końcu nazwa jest ucinana „…”.
        val minUntruncated = min(titleSize, 7f)
        var blocks: List<StaticLayout>
        while (true) {
            blocks = buildBlocks(label, width, titleSize)
            val total = blocks.sumOf { it.height } + gap(titleSize) * (blocks.size - 1)
            val title = blocks.first()
            val truncated = title.getEllipsisCount(title.lineCount - 1) > 0
            // Słowo dłuższe niż linia zostałoby przecięte w środku („Item” / „1”).
            val wordSplit = longestWordWidth(label.title, titlePaint(titleSize)) > width
            val fits = total <= height && (!(truncated || wordSplit) || titleSize <= minUntruncated)
            if (fits || titleSize <= minSize) break
            titleSize = max(minSize, titleSize * 0.9f)
        }
        val total = blocks.sumOf { it.height } + gap(titleSize) * (blocks.size - 1)
        var y = top + max(0f, (height - total) / 2f)
        canvas.save()
        canvas.clipRect(left, top, left + width, top + height)
        for (block in blocks) {
            canvas.save()
            canvas.translate(left, y)
            block.draw(canvas)
            canvas.restore()
            y += block.height + gap(titleSize)
        }
        canvas.restore()
    }

    private fun longestWordWidth(text: String, paint: TextPaint): Float =
        text.split(Regex("\\s+")).maxOfOrNull { paint.measureText(it) } ?: 0f

    private fun gap(titleSize: Float) = titleSize * 0.25f

    private fun buildBlocks(label: LabelData, width: Int, titleSize: Float): List<StaticLayout> = buildList {
        add(layout(label.title, width, titlePaint(titleSize), maxLines = 3))
        label.assetId?.let { add(layout("#$it", width, assetPaint(titleSize * 0.85f), maxLines = 1)) }
        label.caption?.let { add(layout(it, width, smallPaint(titleSize * 0.7f), maxLines = 1)) }
        label.path?.let { add(layout(it, width, smallPaint(titleSize * 0.7f), maxLines = 2)) }
    }

    private fun layout(text: String, width: Int, paint: TextPaint, maxLines: Int): StaticLayout =
        StaticLayout.Builder.obtain(text, 0, text.length, paint, width)
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setIncludePad(false)
            .setMaxLines(maxLines)
            .setEllipsize(TextUtils.TruncateAt.END)
            .build()

    private fun titlePaint(size: Float) = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.BLACK
        textSize = size
        typeface = Typeface.DEFAULT_BOLD
    }

    private fun assetPaint(size: Float) = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.BLACK
        textSize = size
        typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
    }

    private fun smallPaint(size: Float) = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(0x44, 0x44, 0x44)
        textSize = size
    }

    /** Kod QR z prostokątów (wektorowo) – łączy sąsiednie moduły w poziome paski. */
    private fun drawQr(canvas: Canvas, content: String, rect: RectF) {
        val matrix = encode(content)
        val module = rect.width() / matrix.width
        val paint = Paint().apply {
            color = Color.BLACK
            style = Paint.Style.FILL
            isAntiAlias = false
        }
        for (y in 0 until matrix.height) {
            var x = 0
            while (x < matrix.width) {
                if (!matrix[x, y]) {
                    x++
                    continue
                }
                val start = x
                while (x < matrix.width && matrix[x, y]) x++
                canvas.drawRect(
                    rect.left + start * module,
                    rect.top + y * module,
                    rect.left + x * module,
                    rect.top + (y + 1) * module,
                    paint,
                )
            }
        }
    }

    private fun encode(content: String): BitMatrix = QRCodeWriter().encode(
        content,
        BarcodeFormat.QR_CODE,
        0,
        0,
        mapOf(
            EncodeHintType.MARGIN to 0, // biały margines zapewnia odstęp od krawędzi etykiety
            EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.M,
            EncodeHintType.CHARACTER_SET to "UTF-8",
        ),
    )

    private fun drawFrame(canvas: Canvas, rect: RectF) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(0xBB, 0xBB, 0xBB)
            style = Paint.Style.STROKE
            strokeWidth = 0.5f
        }
        canvas.drawRect(rect, paint)
    }

    private fun pt(mm: Float) = mm * PT_PER_MM

    private fun RectMm.toPoints() = RectF(pt(left), pt(top), pt(right), pt(bottom))
}
