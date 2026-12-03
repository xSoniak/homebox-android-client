// SPDX-FileCopyrightText: 2026 HomeBox Android Client contributors
// SPDX-License-Identifier: AGPL-3.0-or-later

package pl.homebox.client.ui.labels

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.os.Bundle
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import android.widget.Toast
import pl.homebox.client.R
import pl.homebox.client.domain.model.LabelFormat
import pl.homebox.client.ui.components.fileUri
import pl.homebox.client.util.str
import java.io.File
import java.io.FileOutputStream

/**
 * Otwiera systemowe okno drukowania (wybór drukarki albo „Zapisz jako PDF”).
 * Rozmiar papieru jest podpowiadany zgodnie z formatem etykiet.
 */
fun printLabels(context: Context, file: File, pages: Int, format: LabelFormat) {
    val activity = context.findActivity()
    val manager = activity?.getSystemService(Context.PRINT_SERVICE) as? PrintManager
    if (manager == null) {
        Toast.makeText(context, str(R.string.labels_print_unavailable), Toast.LENGTH_LONG).show()
        return
    }
    val media = if (format.isSheet) {
        PrintAttributes.MediaSize.ISO_A4
    } else {
        PrintAttributes.MediaSize(
            "homebox_${format.name.lowercase()}",
            format.title,
            mils(format.pageWidthMm),
            mils(format.pageHeightMm),
        )
    }
    val attributes = PrintAttributes.Builder()
        .setMediaSize(media)
        .setMinMargins(PrintAttributes.Margins.NO_MARGINS)
        .build()
    manager.print(file.nameWithoutExtension, PdfFilePrintAdapter(file, pages), attributes)
}

/** Udostępnia PDF (e-mail, komunikator, zapis na dysku, aplikacja drukarki etykiet…). */
fun shareLabels(context: Context, file: File) {
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "application/pdf"
        putExtra(Intent.EXTRA_STREAM, fileUri(context, file))
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    try {
        context.startActivity(Intent.createChooser(intent, str(R.string.labels_share)))
    } catch (_: ActivityNotFoundException) {
        Toast.makeText(context, str(R.string.detail_no_app), Toast.LENGTH_LONG).show()
    }
}

private fun mils(mm: Float): Int = (mm / 25.4f * 1000f).toInt()

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

/** Przekazuje gotowy plik PDF do usługi drukowania. */
private class PdfFilePrintAdapter(private val file: File, private val pages: Int) : PrintDocumentAdapter() {

    override fun onLayout(
        oldAttributes: PrintAttributes?,
        newAttributes: PrintAttributes,
        cancellationSignal: CancellationSignal,
        callback: LayoutResultCallback,
        extras: Bundle?,
    ) {
        if (cancellationSignal.isCanceled) {
            callback.onLayoutCancelled()
            return
        }
        val info = PrintDocumentInfo.Builder(file.name)
            .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
            .setPageCount(pages)
            .build()
        callback.onLayoutFinished(info, oldAttributes != newAttributes)
    }

    override fun onWrite(
        pageRanges: Array<out PageRange>,
        destination: ParcelFileDescriptor,
        cancellationSignal: CancellationSignal,
        callback: WriteResultCallback,
    ) {
        try {
            file.inputStream().use { input ->
                FileOutputStream(destination.fileDescriptor).use { output -> input.copyTo(output) }
            }
            if (cancellationSignal.isCanceled) callback.onWriteCancelled()
            else callback.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
        } catch (e: Exception) {
            callback.onWriteFailed(e.message)
        }
    }
}
