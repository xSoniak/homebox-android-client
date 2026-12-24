// SPDX-FileCopyrightText: 2026 HomeBox Android Client contributors
// SPDX-License-Identifier: AGPL-3.0-or-later

package pl.homebox.client.ui.lab

import androidx.core.content.edit

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.runtime.*
import androidx.lifecycle.SavedStateHandle
import androidx.navigation.toRoute
import pl.homebox.client.ui.navigation.LabRoute
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import pl.homebox.client.data.local.SettingsRepository
import pl.homebox.client.data.media.PhotoProcessor
import pl.homebox.client.data.repository.EntityRepository
import pl.homebox.client.domain.model.TreeNode
import pl.homebox.client.ui.components.fileUri
import java.io.File
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

@Serializable
enum class Progress { DRAFT, VERIFY, SAVED, QUEUED, PHOTO_ERROR }

@Serializable
data class Candidate(
    val frame:Frame,
    val key:String=UUID.randomUUID().toString(),
    val title:String="",
    val count:Int=1,
    val progress:Progress=Progress.DRAFT,
    val receipts: List<String> = emptyList(),
    val signature:List<Int> = emptyList(),
)

@Serializable
data class Batch(
    val photo:String=UUID.randomUUID().toString(),
    val frames:List<Candidate> = emptyList(),
    val parent:String?=null,
    val ready:Boolean=false,
)

// Beta 1 and 2 stored the retired cut and sensitive flags in each batch.
internal val batchJson = Json { ignoreUnknownKeys = true }

internal fun Candidate.confirmed(hasReceipt: (String) -> Boolean): Candidate =
    if (progress == Progress.QUEUED && receipts.isNotEmpty() && receipts.all(hasReceipt))
        copy(progress = Progress.SAVED, receipts = emptyList())
    else this

fun Context.labPrefs()=getSharedPreferences("laboratory",Context.MODE_PRIVATE)

@Singleton
class LabStore @Inject constructor(
    @ApplicationContext private val context:Context,
    private val settings:SettingsRepository,
){
    private val prefs=context.getSharedPreferences("lab_queue",Context.MODE_PRIVATE)
    val root=File(context.filesDir,"lab")
    suspend fun owner()=UUID.nameUUIDFromBytes(Json.encodeToString(listOf(
        settings.currentServerConfig().primaryUrl, settings.lastUsername.first(), settings.currentActiveCollection()
    )).toByteArray()).toString()
    fun read(owner: String): Batch? {
        val batch = prefs.getString(owner, null)?.let { batchJson.decodeFromString<Batch>(it) } ?: return null
        return batch.copy(frames = batch.frames.map { c -> c.confirmed { prefs.getBoolean(it, false) } })
    }

    fun observeReceipts(refresh: () -> Unit): () -> Unit {
        val listener = android.content.SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (key != null && (key.startsWith("create:") || key.startsWith("photos:"))) refresh()
        }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        return { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }

    fun forget(batch: Batch) {
        prefs.edit {
            batch.frames.forEach { remove("create:${it.key}"); remove("photos:${it.key}") }
        }
    }
    fun write(owner:String,b:Batch?){
        prefs.edit { putString(owner,b?.let{Json.encodeToString(it)}) }
    }
    fun original(b:Batch)=File(root,b.photo+".jpg")
    fun crop(c:Candidate)=File(root,"crops/"+c.key+".jpg")
    fun uri(c:Candidate)=fileUri(context,crop(c))
    suspend fun entry(key:String):Candidate {
        val c=read(owner())?.frames?.singleOrNull{it.key==key}?:error("Missing draft")
        check(c.progress==Progress.DRAFT && crop(c).isFile)
        return c
    }
    suspend fun mark(key:String,status:Progress, receipts: List<String> = emptyList()){
        val scope=owner()
        val b=read(scope)?:return
        // Arm both keys before enqueue: a worker can finish before the form returns.
        if (status == Progress.VERIFY) prefs.edit {
            putBoolean("create:$key", false)
            putBoolean("photos:$key", false)
        }
        write(scope,b.copy(frames=b.frames.map{if(it.key==key)it.copy(progress=status, receipts=receipts) else it}))
    }
}

private fun Bitmap.detector():Detector {
    check(width>=32 && height>=32)
    val strip=IntArray(width*4)
    val samples=sampleGrid(width,height){x,y->
        if(x==0 && y%4==0)getPixels(strip,0,width,0,y,width,4)
        strip[(y%4)*width+x]
    }
    return Detector(width/4,height/4,samples)
}

private fun Bitmap.jpeg(file:File){
    file.parentFile?.mkdirs()
    file.outputStream().use{check(compress(Bitmap.CompressFormat.JPEG,93,it))}
}

private fun Bitmap.export(c: Candidate, target: File) {
    val f = c.frame
    val output = Bitmap.createBitmap(this, f.x * 4, f.y * 4, f.w * 4, f.h * 4)
    try {
        output.jpeg(target)
    } finally {
        if (output !== this) output.recycle()
    }
}

@HiltViewModel
class LabModel @Inject constructor(
    savedState: SavedStateHandle,
    val store:LabStore,
    private val photos:PhotoProcessor,
    private val repository:EntityRepository,
    @ApplicationContext context:Context,
):ViewModel(){
    private val initialParent = savedState.toRoute<LabRoute>().parentId
    private val maxSize=if(context.getSystemService(android.app.ActivityManager::class.java)?.isLowRamDevice==true ||
        Runtime.getRuntime().maxMemory()<180_000_000L || android.os.Build.VERSION.SDK_INT<28) 1280 else 1920
    var batch by mutableStateOf<Batch?>(null)
        private set
    var tree by mutableStateOf<List<TreeNode>>(emptyList())
    var busy by mutableStateOf(true)
    var error by mutableStateOf(false)
    private var scope=""
    private val unsubscribe = store.observeReceipts { refresh() }
    override fun onCleared() { unsubscribe() }

    private val history = mutableStateListOf<List<Candidate>>()
    init {
        viewModelScope.launch {
            scope=store.owner()
            refresh()
            if (savedState.get<Boolean>("destinationApplied") != true) {
                val current = batch
                if (initialParent != null && current != null && current.frames.any { it.progress == Progress.DRAFT }) {
                    update(current.copy(parent = initialParent))
                }
                savedState["destinationApplied"] = true
            }
            busy=false
            tree=runCatching{repository.getTree()}.getOrDefault(emptyList())
        }
    }
    fun refresh(){ if(scope.isNotEmpty()) batch=store.read(scope) }
    fun update(b:Batch?){
        val old=batch
        if (old?.photo != b?.photo || b?.ready == true) history.clear()
        store.write(scope,b)
        batch=b
        if(old?.ready==true && b?.ready==false){
            viewModelScope.launch(Dispatchers.IO){old.frames.forEach{store.crop(it).delete()}}
        }
    }
    private fun work(capture: File? = null, block: suspend (MutableList<File>) -> Batch) {
        if (busy) {
            capture?.delete()
            return
        }
        busy=true
        error=false
        val created = mutableListOf<File>()
        viewModelScope.launch {
            try {
                val result=withContext(Dispatchers.IO){block(created)}
                check(scope==store.owner())
                update(result)
                created.clear()
            }catch(e:CancellationException){throw e}
            catch(_:Exception){error=true}
            finally {
                withContext(NonCancellable + Dispatchers.IO) {
                    capture?.delete()
                    created.forEach { it.delete() }
                }
                busy = false
            }
        }
    }
    fun load(uri: Uri, capture: File? = null) = work(capture) { created ->
        val b=Batch(parent = initialParent)
        created.add(store.original(b))
        val image=photos.decodeScaled(uri,maxSize)
        try{image.jpeg(store.original(b))}finally{image.recycle()}
        val source=checkNotNull(BitmapFactory.decodeFile(store.original(b).path))
        try{
            val frames=source.detector().detect().map{Candidate(it)}
            b.copy(frames=frames)
        }finally{source.recycle()}
    }
    val canUndo get() = history.isNotEmpty()

    fun editFrames(items: List<Candidate>) {
        val current = batch ?: return
        if (current.ready || current.frames == items) return
        if (history.size >= 50) history.removeAt(0)
        history.add(current.frames)
        update(current.copy(frames = items))
    }

    fun undo() {
        val current = batch ?: return
        if (!current.ready && canUndo && !busy) {
            update(current.copy(frames = history.removeAt(history.lastIndex)))
        }
    }

    fun redetect(b: Batch) {
        if (busy || b.ready) return
        busy = true
        error = false
        viewModelScope.launch {
            try {
                val frames = withContext(Dispatchers.IO) {
                    val source = checkNotNull(BitmapFactory.decodeFile(store.original(b).path))
                    try {
                        source.detector().detect().map { Candidate(it) }
                    } finally { source.recycle() }
                }
                if (batch == b && scope == store.owner()) editFrames(frames)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                error = true
            } finally { busy = false }
        }
    }

    fun queue(b: Batch) = work { created ->
        val image=checkNotNull(BitmapFactory.decodeFile(store.original(b).path))
        try{
            val d=image.detector()
            val list=b.frames.map {
                currentCoroutineContext().ensureActive()
                val fresh=it.copy(key=UUID.randomUUID().toString(),signature=d.signature(it.frame))
                created.add(store.crop(fresh))
                image.export(fresh,store.crop(fresh))
                fresh
            }
            b.copy(frames=list,ready=true)
        }finally{image.recycle()}
    }
    fun finishIfComplete() {
        val current = batch ?: return
        if (current.complete && store.read(scope) == current) discard(current)
    }

    fun discard(b:Batch){
        update(null)
        store.forget(b)
        viewModelScope.launch(Dispatchers.IO + NonCancellable){
            store.original(b).delete()
            b.frames.forEach{store.crop(it).delete()}
        }
    }
}

fun Candidate.suggestion():String {
    val ratio=frame.w.toFloat()/frame.h
    val colourful=signature.isNotEmpty() && signature.max()-signature.min()>35
    return pl.homebox.client.util.str(when {
        ratio<0.66 && colourful -> pl.homebox.client.R.string.lab_tall
        ratio>1.45 -> pl.homebox.client.R.string.lab_wide
        ratio in .87f..1.15f && colourful -> pl.homebox.client.R.string.lab_round
        else -> pl.homebox.client.R.string.lab_other
    })
}

internal val Batch.complete: Boolean
    get() = ready && frames.isNotEmpty() && frames.all {
        it.progress == Progress.SAVED || it.progress == Progress.QUEUED
    }
