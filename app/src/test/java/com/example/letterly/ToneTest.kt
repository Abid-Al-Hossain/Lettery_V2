package com.example.letterly

import org.junit.Test
import org.junit.Assert.*

class ToneTest {
    @Test fun allHuesAndExtremeLightness() {
        assertEquals(Tone.BLACK,Tone.rgb(0,0,0))
        assertEquals(Tone.WHITE,Tone.rgb(0,0,100))
        for(hue in 0..359) for(chroma in listOf(0,18,36)) for(light in listOf(0,12,35,48,55,62,79,92,100)) {
            val c=Tone.rgb(hue,chroma,light)
            assertTrue(Tone.contrast(Tone.on(c),c)>=4.5)
            for(surfaces in listOf(listOf(Tone.WHITE,0xffdceaff.toInt()),listOf(Tone.BLACK,0xff2b4661.toInt()))) {
                val adjusted=Tone.legible(c,surfaces,Tone.on(surfaces.first()))
                assertTrue(surfaces.all { Tone.contrast(adjusted,it)>=4.5 })
            }
        }
    }
}
