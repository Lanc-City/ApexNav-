package com.example.apexnav.core

import kotlin.test.*

class TripNotesTests {
    @Test fun closingTimes() {
        assertEquals(22 * 60, ClosingCheck.closing("Open · Closes 10 pm")?.second)
        assertEquals(17 * 60 + 30, ClosingCheck.closing("Open ⋅ Closes 5:30 pm")?.second)
        assertEquals("5:30 pm", ClosingCheck.closing("Open ⋅ Closes 5:30 pm")?.first)
        assertEquals(17 * 60, ClosingCheck.closing("Closes soon ⋅ 5 PM")?.second)
        assertEquals(17 * 60, ClosingCheck.closing("Open · Closes 17:00")?.second)
        assertEquals(0, ClosingCheck.closing("Open · Closes 12 am")?.second)
        assertEquals(24 * 60, ClosingCheck.closing("Open · Closes midnight")?.second)
        assertNull(ClosingCheck.closing("Open 24 hours"))
        assertNull(ClosingCheck.closing("Closed · Opens 9 am"))
        assertNull(ClosingCheck.closing(null))
    }

    @Test fun closesBeforeArrival() {
        assertEquals(ClosingCheck.Warning("5 pm", true), ClosingCheck.warning("Open · Closes 5 pm", 16 * 60 + 30, 40.0 * 60))
        assertEquals(ClosingCheck.Warning("5 pm", false), ClosingCheck.warning("Open · Closes 5 pm", 16 * 60 + 30, 20.0 * 60))
        assertNull(ClosingCheck.warning("Open · Closes 10 pm", 16 * 60 + 30, 40.0 * 60))
        assertNull(ClosingCheck.warning("Open · Closes 1 am", 22 * 60, 20.0 * 60))
        assertEquals(true, ClosingCheck.warning("Open · Closes 1 am", 22 * 60, 4.0 * 3600)?.before)
    }
}
