package com.suppenterrine.murmel

import org.junit.Assert.assertEquals
import org.junit.Test

class TextTest {
    @Test
    fun `Stille zwischen Abschnitten hinterlaesst keine Luecke`() {
        assertEquals("Eins. Zwei.", joinSegments(listOf(" Eins.", "", " ", "Zwei. ")))
        assertEquals("", joinSegments(listOf("", " ")))
    }

    @Test
    fun `Leerzeichen nur direkt am Wort`() {
        assertEquals("Hallo", spacedAfter(null, "Hallo"))
        assertEquals("Hallo", spacedAfter("", "Hallo"))
        assertEquals("Hallo", spacedAfter("\n", "Hallo"))
        assertEquals("Hallo", spacedAfter("(", "Hallo"))
        assertEquals(" Hallo", spacedAfter(".", "Hallo"))
    }
}
