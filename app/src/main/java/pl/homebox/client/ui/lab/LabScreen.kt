// SPDX-FileCopyrightText: 2026 HomeBox Android Client contributors
// SPDX-License-Identifier: AGPL-3.0-or-later

package pl.homebox.client.ui.lab

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import coil3.compose.AsyncImage
import dev.chrisbanes.haze.rememberHazeState
import pl.homebox.client.R
import pl.homebox.client.ui.components.rememberPhotoPicker
import pl.homebox.client.ui.edit.LocationPickerSheet
import pl.homebox.client.ui.navigation.*
import pl.homebox.client.domain.model.pathTo
import pl.homebox.client.util.str
import kotlin.math.*

@Composable
fun AddMenu(close:()->Unit,choose:(Boolean)->Unit){
    AlertDialog(onDismissRequest=close,title={Text(str(R.string.common_add))},text={
        Column(verticalArrangement=Arrangement.spacedBy(10.dp)){
            Button({choose(false)},Modifier.fillMaxWidth()){Text(str(R.string.lab_single))}
            FilledTonalButton({choose(true)},Modifier.fillMaxWidth()){Text(str(R.string.lab_batch))}
        }
    },confirmButton={TextButton(close){Text(str(R.string.common_cancel))}})
}

@Composable
fun LabScreen(back:()->Unit,vm:LabModel=hiltViewModel(),open:(Candidate,String?)->Unit){
    val exit = { vm.finishIfComplete(); back() }
    androidx.activity.compose.BackHandler(onBack = exit)
    val picker = rememberPhotoPicker(single = true, onCapture = vm::load) { uris ->
        uris.firstOrNull()?.let { vm.load(it) }
    }
    val haze=rememberHazeState()
    val b=vm.batch
    var confirm by remember{mutableStateOf(false)}
    LifecycleResumeEffect(vm){vm.refresh();onPauseOrDispose{}}
    Scaffold(topBar={
        FloatingHeader(str(R.string.lab_batch),haze,leading={
            IconButton(exit,Modifier.glass(haze)){
                Icon(Icons.AutoMirrored.Outlined.ArrowBack,str(R.string.common_back))
            }
        })
    }){padding->
        key(b?.photo,b?.ready){
            Column(Modifier.fillMaxSize().imePadding().scrollUnderHeader(padding,rememberScrollState(),haze)
                .padding(16.dp),verticalArrangement=Arrangement.spacedBy(12.dp)){
                if(vm.error)Text(str(R.string.lab_error),color=MaterialTheme.colorScheme.error)
                when{
                    vm.busy -> LinearProgressIndicator(Modifier.fillMaxWidth())
                    b==null -> {
                        Text(str(R.string.lab_start))
                        if(picker.hasCamera)Button(picker::camera,Modifier.fillMaxWidth()){Text(str(R.string.lab_camera))}
                        OutlinedButton(picker::gallery,Modifier.fillMaxWidth()){Text(str(R.string.lab_gallery))}
                    }
                    else -> {
                        if(b.ready)Queue(vm,b,open) else Editor(vm,b)
                        if (!b.complete) FilledTonalButton(
                            onClick = { confirm = true },
                            colors = ButtonDefaults.filledTonalButtonColors(
                                containerColor = MaterialTheme.colorScheme.errorContainer,
                                contentColor = MaterialTheme.colorScheme.onErrorContainer
                            )
                        ) { Text(str(R.string.lab_clear)) }
                    }
                }
            }
        }
    }
    if(confirm && b!=null) AlertDialog(onDismissRequest={confirm=false},text={Text(str(R.string.lab_confirm))},
        confirmButton={TextButton({confirm=false;vm.discard(b)}){Text(str(R.string.common_delete))}},
        dismissButton={TextButton({confirm=false}){Text(str(R.string.common_cancel))}})
}

@Composable
private fun Queue(vm:LabModel,b:Batch,open:(Candidate,String?)->Unit){
    var show by remember{mutableStateOf(false)}
    val path=b.parent?.let{vm.tree.pathTo(it)}
    if(show)LocationPickerSheet(vm.tree,b.parent,emptySet(),str(R.string.edit_no_place),
        {vm.update(b.copy(parent=it));show=false},{show=false},includeItems=true)
    Text(str(R.string.lab_check),style=MaterialTheme.typography.bodyMedium)
    OutlinedButton({show=true},Modifier.fillMaxWidth()){
        Text(path?.joinToString(" › "){it.name}?:str(R.string.lab_place))
    }
    val all=b.frames
    if(all.all{it.progress==Progress.DRAFT}){
        OutlinedButton({vm.update(b.copy(ready=false))}){Text(str(R.string.lab_frames))}
    }
    val saved=all.count{it.progress!=Progress.DRAFT && it.progress!=Progress.VERIFY}
    LinearProgressIndicator(progress={saved.toFloat()/all.size},modifier=Modifier.fillMaxWidth())
    Text("$saved / ${all.size}",style=MaterialTheme.typography.labelLarge)
    for(pair in all.chunked(2)){
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(10.dp)){
            for(c in pair)key(c.key){
                fun change(new:Candidate)=vm.update(b.copy(frames=all.map{if(it.key==c.key)new else it}))
                Card(Modifier.weight(1f)){
                    Column(Modifier.padding(9.dp),verticalArrangement=Arrangement.spacedBy(6.dp)){
                        AsyncImage(vm.store.crop(c),c.title.ifBlank{c.suggestion()},
                            Modifier.fillMaxWidth().height(126.dp).clickable(enabled=c.progress==Progress.DRAFT){open(c,b.parent)},
                            contentScale=ContentScale.Fit)
                        if(c.progress==Progress.DRAFT){
                            OutlinedTextField(c.title,{change(c.copy(title=it))},Modifier.fillMaxWidth(),
                                label={Text(if(c.title.isBlank())c.suggestion() else str(R.string.lab_name))},singleLine=true)
                            val others=all.filter{it!=c && it.progress==Progress.DRAFT && it.title.isBlank() &&
                                similar(c.frame,it.frame,c.signature,it.signature)}
                            if(others.isNotEmpty()){
                                val n=c.count+others.sumOf{it.count}
                                TextButton({
                                    vm.update(b.copy(frames=(all-others.toSet()).map{if(it==c)c.copy(count=n)else it}))
                                    others.forEach{vm.store.crop(it).delete()}
                                }){Text(str(R.string.lab_merge)+" ×$n")}
                            }
                            Button({open(c,b.parent)},Modifier.fillMaxWidth(),contentPadding=PaddingValues(8.dp)){
                                Text(str(R.string.lab_open)+if(c.count>1)" ×${c.count}" else "")
                            }
                        }else{
                            Text(str(when(c.progress){
                                Progress.SAVED->R.string.lab_saved
                                Progress.QUEUED->if(c.receipts.isEmpty()) R.string.lab_unknown_sync else R.string.lab_queued
                                Progress.PHOTO_ERROR->R.string.lab_photo_error
                                else->R.string.lab_verify
                            }))
                            if(c.progress==Progress.VERIFY) TextButton({change(c.copy(progress=Progress.DRAFT))}){
                                Text(str(R.string.lab_again))
                            }
                        }
                    }
                }
            }
            if(pair.size==1)Spacer(Modifier.weight(1f))
        }
    }
}

@Composable
private fun Editor(vm:LabModel,b:Batch){
    val file=vm.store.original(b)
    val bounds=remember(file){
        android.graphics.BitmapFactory.Options().apply{
            inJustDecodeBounds=true
            android.graphics.BitmapFactory.decodeFile(file.path,this)
        }
    }
    val w=bounds.outWidth/4
    val h=bounds.outHeight/4
    if(w<8 || h<8){Text(str(R.string.lab_error));return}
    var list by remember(b.frames){mutableStateOf(b.frames)}
    var selected by remember{mutableIntStateOf(0)}
    LaunchedEffect(b.frames) { selected = selected.coerceIn(0, max(0, b.frames.lastIndex)) }
    fun save(items: List<Candidate>) {
        vm.editFrames(items)
        list = items
        selected = selected.coerceIn(0, max(0, items.lastIndex))
    }
    Text(str(R.string.lab_guide),style=MaterialTheme.typography.bodySmall)
    Box(Modifier.fillMaxWidth().aspectRatio(w.toFloat()/h)){
        AsyncImage(file,null,Modifier.fillMaxSize(),contentScale=ContentScale.FillBounds)
        val down=remember { mutableStateOf(Offset.Zero) }
        Canvas(Modifier.matchParentSize().pointerInput(Unit){
            awaitEachGesture { down.value=awaitFirstDown(requireUnconsumed=false).position }
        }.pointerInput(list.size){
            detectTapGestures { point ->
                val index=list.indexOfLast{it.frame.contains((point.x*w/size.width).toInt(),(point.y*h/size.height).toInt())}
                if(index>=0)selected=index
            }
        }.pointerInput(b){
            var start=Offset.Zero
            var change:(Offset)->Unit={}
            detectDragGestures(onDragStart={
                val p=down.value
                start=p
                val x=(p.x*w/size.width).toInt().coerceIn(0,w-4)
                val y=(p.y*h/size.height).toInt().coerceIn(0,h-4)
                val handle=12.dp.toPx()*w/size.width
                val current=list.getOrNull(selected)?.frame
                val nearCorner=current!=null &&
                    min(abs(current.x-x),abs(current.x+current.w-x))<handle &&
                    min(abs(current.y-y),abs(current.y+current.h-y))<handle
                val index=if(nearCorner)selected else list.indexOfLast{it.frame.contains(x,y)}
                val add=index<0 && list.size<20
                if(add || index>=0){
                    if(add)list=list+Candidate(Frame(x,y,4,4))
                    selected=if(add)list.lastIndex else index
                    val f=list[selected].frame
                    val left=x<f.x+f.w/2
                    val top=y<f.y+f.h/2
                    val corner=nearCorner || (abs(x-f.x-f.w/2)>f.w*.21 && abs(y-f.y-f.h/2)>f.h*.21)
                    change={pos->
                        val dx=((pos.x-start.x)*w/size.width).roundToInt()
                        val dy=((pos.y-start.y)*h/size.height).roundToInt()
                        val frame=when{
                            add->{
                                val tx=(x+dx).coerceIn(0,w)
                                val ty=(y+dy).coerceIn(0,h)
                                Frame(min(x,tx),min(y,ty),max(4,abs(tx-x)),max(4,abs(ty-y)))
                            }
                            corner->{
                                val l=if(left)(f.x+dx).coerceIn(0,f.x+f.w-4) else f.x
                                val t=if(top)(f.y+dy).coerceIn(0,f.y+f.h-4) else f.y
                                val r=if(left)f.x+f.w else (f.x+f.w+dx).coerceIn(l+4,w)
                                val bottom=if(top)f.y+f.h else (f.y+f.h+dy).coerceIn(t+4,h)
                                Frame(l,t,r-l,bottom-t)
                            }
                            else->f.copy(x=(f.x+dx).coerceIn(0,w-f.w),y=(f.y+dy).coerceIn(0,h-f.h))
                        }
                        list=list.mapIndexed{i,c->if(i==selected)c.copy(frame=frame)else c}
                    }
                }else change={}
            },onDragEnd={save(list)},onDragCancel={list=b.frames}){event,_->event.consume();change(event.position)}
        }){
            val paint=android.graphics.Paint().apply{textSize=12.dp.toPx();isFakeBoldText=true}
            list.forEachIndexed{i,c->
                val f=c.frame
                val start=Offset(f.x*size.width/w,f.y*size.height/h)
                val extent=Size(f.w*size.width/w,f.h*size.height/h)
                val color=if(i==selected)Color(0xFFFFCF47) else Color(0xFF63FFDF)
                drawRect(Color.Black,start,extent,style=Stroke(3.dp.toPx()))
                drawRect(color,start,extent,style=Stroke(1.7.dp.toPx()))
                if(i==selected)for(x in listOf(0f,extent.width))for(y in listOf(0f,extent.height))
                    drawCircle(color,4.dp.toPx(),start+Offset(x,y))
                drawRoundRect(color,start,Size(22.dp.toPx(),18.dp.toPx()),CornerRadius(5f))
                drawContext.canvas.nativeCanvas.drawText((i+1).toString(),start.x+4.dp.toPx(),start.y+14.dp.toPx(),paint)
            }
        }
    }
    val c=list.getOrNull(selected)
    Row(verticalAlignment=Alignment.CenterVertically){
        Text(if(c==null)"0 / 20" else "#${selected+1} · ${list.size}/20")
        Spacer(Modifier.weight(1f))
        TextButton({vm.undo();list=vm.batch?.frames.orEmpty();selected=selected.coerceAtMost(max(0,list.lastIndex))},enabled=vm.canUndo){Text(str(R.string.lab_undo))}
        TextButton({save(list.filterIndexed{i,_->i!=selected})},enabled=c!=null){Text(str(R.string.common_delete))}
    }
    Row{
        OutlinedButton({
            selected=list.size
            save(list+Candidate(Frame(w/3,h/3,min(w-w/3,max(4,w/4)),min(h-h/3,max(4,h/4)))))
        },enabled=list.size<20){Text(str(R.string.lab_new))}
        Spacer(Modifier.width(8.dp))
        OutlinedButton({vm.redetect(b)}){Text(str(R.string.lab_redetect))}
    }
    Button({vm.queue(b)},Modifier.fillMaxWidth(),enabled=list.isNotEmpty()){Text(str(R.string.lab_queue))}
}
