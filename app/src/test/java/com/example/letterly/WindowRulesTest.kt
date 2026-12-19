package com.example.letterly

import java.util.Calendar
import java.util.TimeZone
import org.junit.Assert.*
import org.junit.Test

class WindowRulesTest {
    @Test fun responsiveSlots() {
        for (width in 192..1280) for (count in 1..128) {
            val n=slotColumns(width,54,count)
            assertTrue(n in 1..9 && width/n>=54)
        }
        assertFalse(wideSearch(412,915))
        assertTrue(wideSearch(720,360))
        assertFalse(wideSearch(600,960))
        assertTrue(wideSearch(840,1024))
    }

    @Test fun localRemindersAcrossDST() {
        for (zone in listOf("Asia/Dhaka","America/New_York","Europe/London","Australia/Sydney","UTC")) {
            val now=Calendar.getInstance(TimeZone.getTimeZone(zone))
            now.clear()
            now.set(2026,0,1,18,0)
            repeat(730) {
                val next=now.clone() as Calendar
                next.timeInMillis=PipReminders.next(now,1080)
                assertTrue(next.after(now))
                assertEquals(18,next.get(Calendar.HOUR_OF_DAY))
                assertEquals(0,next.get(Calendar.MINUTE))
                assertEquals(now.timeInMillis+60000,PipReminders.next(now,1081))
                now.add(Calendar.DAY_OF_YEAR,1)
                assertEquals(now.timeInMillis,next.timeInMillis)
            }
        }
    }
}
