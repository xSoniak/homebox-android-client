// SPDX-FileCopyrightText: 2026 HomeBox Android Client contributors
// SPDX-License-Identifier: AGPL-3.0-or-later

package pl.homebox.client.ui.lab

import kotlin.math.*
import kotlinx.serialization.Serializable

@Serializable
data class Frame(val x:Int, val y:Int, val w:Int, val h:Int) {
    fun contains(px:Int, py:Int) = px in x until x+w && py in y until y+h
    fun padded(by:Int, width:Int, height:Int):Frame {
        val l=max(0,x-by)
        val t=max(0,y-by)
        return Frame(l,t,min(width,x+w+by)-l,min(height,y+h+by)-t)
    }
}

// One averaged RGB sample per cell. Suppress weave and subtle shading before labelling blobs.
class Detector(val w:Int,val h:Int,val rgb:IntArray,private val vividOnly:Boolean=false) {
    private val mask=BooleanArray(rgb.size)
    private fun channel(c:Int,k:Int) = (c shr (8*k)) and 255
    private fun median(k:Int):Int {
        val bins=IntArray(256)
        rgb.forEach { bins[channel(it,k)]++ }
        var sum=0
        return bins.indices.first { sum+=bins[it]; sum>rgb.size/2 }
    }
    init {
        val bg=IntArray(3){median(it)}
        for(i in rgb.indices){
            val a=channel(rgb[i],0)-bg[0]
            val b=channel(rgb[i],1)-bg[1]
            val c=channel(rgb[i],2)-bg[2]
            val light=(a+2*b+c+bg[0]+2*bg[1]+bg[2])/4
            val color=maxOf(a,b,c)-minOf(a,b,c)
            mask[i] = if (vividOnly) color > 68 else color > 36 || light < 68 || light > 202
        }
        smooth(5)
        smooth(4)
        smooth(9)
        smooth(1)
    }
    private fun smooth(limit:Int){
        val src=mask.copyOf()
        for(y in 1 until h-1) for(x in 1 until w-1){
            var n=0
            for(d in -1..1) for(k in -1..1) if(src[(y+d)*w+x+k]) n++
            mask[y*w+x]=n>=limit
        }
    }

    private val areas=IntArray(mask.size)
    fun detect():List<Frame>{
        areas.fill(0)
        val found=mutableListOf<Pair<Int,Frame>>()
        val q=IntArray(mask.size)
        for(start in mask.indices){
            if(!mask[start]||areas[start]!=0) continue
            var end=0
            var next=0
            var l=w
            var r=0
            var t=h
            var b=0
            fun visit(i:Int){
                if(mask[i] && areas[i]==0){ areas[i]=start+1; q[end++]=i }
            }
            visit(start)
            while(next<end){
                val i=q[next++]
                val x=i%w
                val y=i/w
                l=min(l,x); r=max(r,x); t=min(t,y); b=max(b,y)
                if(x>0) visit(i-1)
                if(x<w-1) visit(i+1)
                if(y>0) visit(i-w)
                if(y<h-1) visit(i+w)
            }
            val f=Frame(l,t,r-l+1,b-t+1)
            if(end<mask.size/630 || min(f.w,f.h)<7 || end*5<f.w*f.h || end>mask.size*.65) continue
            val edge=listOf(l==0,t==0,r==w-1,b==h-1).count{it}
            if(end<mask.size/220 && (l<w/12 || t<h/12 || r>w*11/12 || b>h*11/12))continue
            if(edge>=2 || edge==1 && end<mask.size/35) continue
            // A narrow bridge often connects two objects through a shadow.
            val horizontal=f.w>f.h
            val bins=IntArray(max(f.w,f.h))
            fun axis(i:Int)=if(horizontal)i%w-l else i/w-t
            for(i in 0 until end) bins[axis(q[i])]++
            val cut=(bins.size/4 until bins.size*3/4).minBy { bins[it] }
            val peak=min(bins.take(cut).max(),bins.drop(cut).max())
            if(bins[cut]*2 < peak && bins.size>48){
                for(side in listOf(false,true)){
                    var count=0
                    var x0=w
                    var y0=h
                    var x1=0
                    var y1=0
                    for(i in 0 until end){
                        val z=q[i]
                        if((axis(z)>=cut)!=side)continue
                        if(side)areas[z]=-start-1
                        count++
                        x0=min(x0,z%w);x1=max(x1,z%w)
                        y0=min(y0,z/w);y1=max(y1,z/w)
                    }
                    if(count>=mask.size/700)found+=count to Frame(x0,y0,x1-x0+1,y1-y0+1)
                }
            }else found+=end to f
        }
        val result=mutableListOf<Frame>()
        for((_,f) in found.sortedByDescending{it.first}){
            if(result.any{it.contains(f.x+f.w/2,f.y+f.h/2)})continue
            result+=f.padded(max(3,max(f.w,f.h)/10),w,h)
            if(result.size==20)break
        }
        if(!vividOnly && result.size<20){
            // Recover small coloured objects joined to a larger one by a dark shadow.
            val coloured=Detector(w,h,rgb,vividOnly=true).detect()
            for(f in coloured){
                if(result.size>=20)break
                if(result.none{other->
                    val overlapX=(min(other.x+other.w,f.x+f.w)-max(other.x,f.x)).coerceAtLeast(0)
                    val overlapY=(min(other.y+other.h,f.y+f.h)-max(other.y,f.y)).coerceAtLeast(0)
                    overlapX*overlapY>min(f.w*f.h,other.w*other.h)*.82
                }) result+=f
            }
        }
        return result.sortedBy{it.y}
    }

    fun signature(f:Frame):List<Int>{
        val avg=IntArray(3)
        var count=0
        for(y in f.y until f.y+f.h) for(x in f.x until f.x+f.w){
            val i=y*w+x
            if(mask[i]){
                for(k in 0..2)avg[k]+=channel(rgb[i],k)
                count++
            }
        }
        return avg.map{ it/max(1,count) }
    }
}

fun similar(a:Frame,b:Frame,first:List<Int>,second:List<Int>) =
    abs(a.w-b.w)<=a.w*.14 && abs(a.h-b.h)<=a.h*.14 &&
        first.indices.sumOf{abs(first[it]-second[it])}<30

fun sampleGrid(width:Int,height:Int,pixel:(Int,Int)->Int):IntArray {
    val w=width/4
    return IntArray(w*(height/4)){ i ->
        val x=i%w*4
        val y=i/w*4
        var r=0
        var g=0
        var b=0
        for(j in 0..3)for(k in 0..3){
            val p=pixel(x+j,y+k)
            r+=(p shr 16) and 255
            g+=(p shr 8) and 255
            b+=p and 255
        }
        (r/16 shl 16) or (g/16 shl 8) or (b/16)
    }
}
