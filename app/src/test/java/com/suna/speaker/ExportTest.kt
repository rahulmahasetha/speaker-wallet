package com.suna.speaker

import com.suna.speaker.core.Cleanup
import com.suna.speaker.core.Report
import org.junit.Assert.*
import org.junit.Test

class ExportTest {
    @Test fun money() {
        assertEquals("0.05", Report.grouped(5)); assertEquals("999.00", Report.grouped(99_900))
        assertEquals("1,25,000.50", Report.grouped(12_500_050)); assertEquals("125000.50", Report.plain(12_500_050))
    }
    @Test fun cells() {
        assertEquals("\"a,\"\"b\"", Report.cell("a,\"b")); assertEquals("'=1+1", Report.cell("=1+1"))
        assertEquals("'20261223000012345678", Report.cell("20261223000012345678")); assertEquals("0AB12CD", Report.cell("0AB12CD"))
    }
    @Test fun thirtyDays() {
        val now = System.currentTimeMillis()
        assertTrue(Cleanup.day(now, -30) >= Cleanup.cutoff(now))  // day 30 stays
        assertTrue(Cleanup.day(now, -31) < Cleanup.cutoff(now))   // day 31 goes
        assertEquals(Cleanup.day(now, 0), Cleanup.due(Cleanup.day(now, -31), 0))
        assertEquals(Cleanup.firstStart(now), Cleanup.due(Cleanup.day(now, -200), Cleanup.firstStart(now)))
    }
}
