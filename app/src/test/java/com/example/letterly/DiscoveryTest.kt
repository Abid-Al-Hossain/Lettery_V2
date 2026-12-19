package com.example.letterly

import org.junit.Assert.*
import org.junit.Test

class DiscoveryTest {
    @Test fun sizesKeepExplicitSeparators() {
        assertEquals("??????-??-???",groupedPositions("6-2-3").joinToString("") { it.token() })
        assertEquals("???␣?????",groupedPositions("3,5").joinToString("") { it.token() })
        assertTrue(runCatching { groupedPositions("256-1") }.isFailure)
        assertEquals("motherinlaw",gridKey("Mother‑in-law"))
    }
    @Test fun conflictingFiltersDoNotRun() {
        for(rule in listOf(WordFilters(crossing="ab",meet="1,3"),WordFilters(different="2,2"),
            WordFilters(requireFlags=1,hideFlags=1),WordFilters(stress="01",syllables="3"),
            WordFilters(alternative="????"),WordFilters(ranges="e4-5"))) {
            assertTrue(runCatching { Matcher.compile(Search(text="???",filters=rule)) }.isFailure)
        }
    }
    @Test fun blankWholeWordsAndSchedule() {
        assertEquals("The _____ and the catalogue.",blankSentence("cat","The Cat and the catalogue."))
        assertNull(blankSentence("cat","A catalogue"))
        for(days in 0..365) {
            val intervals=(0..3).map { reviewDelay(days,it) }
            assertEquals(intervals.sorted(),intervals)
            assertTrue(intervals.first()==0 && intervals.last()<=365)
        }
    }
    @Test fun encryptedBackupDetectsTampering() {
        val key="test only - café".toCharArray()
        val raw="test backup: leaf".toByteArray()
        val data=BackupCodec.transform(raw,key,true)
        assertArrayEquals(raw,BackupCodec.transform(data,key,false))
        assertTrue(runCatching { BackupCodec.transform(data,"wrong password".toCharArray(),false) }.isFailure)
        data[data.lastIndex]=(data.last().toInt() xor 1).toByte()
        assertTrue(runCatching { BackupCodec.transform(data,key,false) }.isFailure)
    }
}
