// SPDX-FileCopyrightText: 2026 HomeBox Android Client contributors
// SPDX-License-Identifier: AGPL-3.0-or-later

package pl.homebox.client.ui.lab

import org.junit.Test
import org.junit.Assert.*

class DetectorTest {
    @Test fun objects(){
        val colors=IntArray(400*400){0x989898}
        assertTrue(Detector(400,400,colors).detect().isEmpty())
        repeat(25){n->
            for(y in 0..30)for(x in 0..30) colors[(20+70*(n/5)+y)*400+20+70*(n%5)+x]=0xd02020
        }
        val d=Detector(400,400,colors)
        val frames=d.detect()
        assertEquals(20,frames.size)
        assertTrue(similar(frames[0],frames[1],d.signature(frames[0]),d.signature(frames[1])))
    }

}
