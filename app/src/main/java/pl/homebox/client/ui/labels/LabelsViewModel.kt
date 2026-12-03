// SPDX-FileCopyrightText: 2026 HomeBox Android Client contributors
// SPDX-License-Identifier: AGPL-3.0-or-later

package pl.homebox.client.ui.labels

import android.content.Context
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import pl.homebox.client.R
import pl.homebox.client.data.labels.LabelOptions
import pl.homebox.client.data.labels.LabelPdfWriter
import pl.homebox.client.data.labels.LabelPrint
import pl.homebox.client.domain.model.LabelSize
import pl.homebox.client.data.local.LabelSettings
import pl.homebox.client.data.local.SettingsRepository
import pl.homebox.client.data.offline.LabelSource
import pl.homebox.client.data.remote.ServerManager
import pl.homebox.client.data.repository.EntityRepository
import pl.homebox.client.domain.model.LabelData
import pl.homebox.client.domain.model.LabelFormat
import pl.homebox.client.domain.model.labelQrContent
import pl.homebox.client.domain.model.shortLabelPath
import pl.homebox.client.util.str
import pl.homebox.client.util.toUserMessage
import java.io.File
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import javax.inject.Inject
import kotlin.coroutines.cancellation.CancellationException

/** Ustawienia jednej etykiety (gdy drukujemy kilka różnych obiektów). */
data class LabelItemUi(val id: String, val name: String, val copies: Int, val size: LabelSize)

data class LabelsUiState(
    val loading: Boolean = true,
    val error: String? = null,
    /** Liczba etykiet w pliku (z kopiami). */
    val count: Int = 0,
    /** Kopie każdej etykiety (ustawienie dla wszystkich). */
    val copies: Int = 1,
    /** Rozmiar na zwykłej kartce (ustawienie dla wszystkich). */
    val size: LabelSize = LabelSize.MEDIUM,
    /** Etykiety osobno – można zmienić liczbę kopii i rozmiar każdej z nich. */
    val items: List<LabelItemUi> = emptyList(),
    /** Obiekty dodane offline – bez ID z serwera nie da się dla nich zrobić kodu QR. */
    val skippedLocal: Int = 0,
    val format: LabelFormat = LabelFormat.A4_3X8,
    val skip: Int = 0,
    val frames: Boolean = false,
    val fullUrl: Boolean = true,
    /** Adres serwera wpisywany do kodów QR (gdy [fullUrl]). */
    val baseUrl: String? = null,
    val generating: Boolean = false,
    val file: File? = null,
    val pages: Int = 0,
    val preview: ImageBitmap? = null,
)

/**
 * Etykiety z kodami QR do druku – dla jednego obiektu albo wielu zaznaczonych.
 * Dane pochodzą z kopii w telefonie, więc etykiety można przygotować także offline.
 */
@HiltViewModel
class LabelsViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val repository: EntityRepository,
    private val settings: SettingsRepository,
    private val servers: ServerManager,
) : ViewModel() {

    private val _state = MutableStateFlow(LabelsUiState())
    val state: StateFlow<LabelsUiState> = _state.asStateFlow()

    private var sources: List<LabelSource> = emptyList()
    private var loadJob: Job? = null
    private var renderJob: Job? = null

    /** Przygotowuje etykiety dla podanych obiektów (w kolejności zaznaczenia). */
    fun open(ids: List<String>) {
        loadJob?.cancel()
        renderJob?.cancel()
        _state.value = LabelsUiState(loading = true, baseUrl = labelBaseUrl())
        loadJob = viewModelScope.launch {
            try {
                val saved = settings.labelSettings.first()
                val all = repository.labelSources(ids)
                sources = all.filterNot { it.localOnly }
                val size = LabelSize.fromName(saved.size)
                _state.update {
                    it.copy(
                        loading = false,
                        count = sources.size,
                        size = size,
                        items = sources.map { src -> LabelItemUi(src.id, src.name, 1, size) },
                        skippedLocal = all.size - sources.size + (ids.size - all.size).coerceAtLeast(0),
                        format = LabelFormat.fromName(saved.format),
                        frames = saved.frames,
                        fullUrl = saved.fullUrl,
                    )
                }
                render(immediately = true)
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                _state.update { it.copy(loading = false, error = e.toUserMessage()) }
            }
        }
    }

    fun setFormat(format: LabelFormat) = change {
        // Zwykłą kartkę trzeba pociąć – ramki włączamy od razu.
        it.copy(format = format, skip = 0, frames = if (format.plain && !it.format.plain) true else it.frames)
    }

    /** Liczba kopii dla wszystkich etykiet naraz. */
    fun setCopies(copies: Int) = change { s ->
        val c = copies.coerceIn(1, MAX_COPIES)
        s.copy(copies = c, items = s.items.map { it.copy(copies = c) })
    }

    /** Rozmiar (zwykła kartka) dla wszystkich etykiet naraz. */
    fun setSize(size: LabelSize) = change { s -> s.copy(size = size, items = s.items.map { it.copy(size = size) }) }

    fun setItemCopies(id: String, copies: Int) = change { s ->
        s.copy(items = s.items.map { if (it.id == id) it.copy(copies = copies.coerceIn(0, MAX_COPIES)) else it })
    }

    fun setItemSize(id: String, size: LabelSize) = change { s ->
        s.copy(items = s.items.map { if (it.id == id) it.copy(size = size) else it })
    }
    fun setSkip(skip: Int) = change { it.copy(skip = skip.coerceIn(0, (it.format.perPage - 1).coerceAtLeast(0))) }
    fun setFrames(frames: Boolean) = change { it.copy(frames = frames) }
    fun setFullUrl(fullUrl: Boolean) = change { it.copy(fullUrl = fullUrl) }

    private fun change(block: (LabelsUiState) -> LabelsUiState) {
        val before = _state.value
        val after = block(before)
        if (after == before) return
        _state.value = after.copy(count = after.items.sumOf { it.copies })
        viewModelScope.launch {
            settings.setLabelSettings(LabelSettings(after.format.name, after.frames, after.fullUrl, after.size.name))
        }
        render()
    }

    /** Tworzy PDF i podgląd. Szybkie klikanie w opcje = jedno generowanie. */
    private fun render(immediately: Boolean = false) {
        renderJob?.cancel()
        if (sources.isEmpty()) return
        renderJob = viewModelScope.launch {
            if (!immediately) delay(250)
            val s = _state.value
            _state.update { it.copy(generating = true) }
            try {
                val base = if (s.fullUrl) s.baseUrl else null
                val settingsById = s.items.associateBy { it.id }
                val labels = sources.map { src ->
                    val item = settingsById[src.id]
                    LabelPrint(src.toLabel(base), copies = item?.copies ?: s.copies, size = item?.size ?: s.size)
                }
                val result = withContext(Dispatchers.IO) {
                    val dir = File(context.cacheDir, "labels")
                    dir.listFiles()?.forEach { it.delete() } // tylko ostatni plik
                    val file = File(dir, fileName())
                    val pages = LabelPdfWriter.write(file, labels, LabelOptions(s.format, s.skip, s.frames))
                    val preview = LabelPdfWriter.renderPreview(file, PREVIEW_WIDTH)?.asImageBitmap()
                    Triple(file, pages, preview)
                }
                _state.update {
                    it.copy(generating = false, file = result.first, pages = result.second, preview = result.third, error = null)
                }
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                _state.update { it.copy(generating = false, error = e.toUserMessage()) }
            }
        }
    }

    private fun LabelSource.toLabel(base: String?) = LabelData(
        title = name,
        assetId = assetId,
        caption = if (assetId == null && isLocation) typeName ?: str(R.string.common_location) else null,
        path = shortLabelPath(path),
        qrContent = labelQrContent(id, isLocation, base),
    )

    /** Do kodów QR wolimy adres publiczny (https) – zadziała też poza domem. */
    private fun labelBaseUrl(): String? {
        val urls = servers.candidates().map { it.url }
        val chosen = urls.firstOrNull { it.isHttps } ?: urls.firstOrNull() ?: return null
        return chosen.toString().trimEnd('/')
    }

    private fun fileName(): String =
        str(R.string.labels_file_prefix) + "-" + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss")) + ".pdf"

    private companion object {
        const val PREVIEW_WIDTH = 900
        const val MAX_COPIES = 99
    }
}
