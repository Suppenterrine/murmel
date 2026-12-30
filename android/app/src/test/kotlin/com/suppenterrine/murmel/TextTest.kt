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

class LiveTextTest {
    @Test
    fun `Mitschreiben haengt nur an`() {
        val live = LiveText()
        assertEquals(LiveText.Edit(0, "Alles hat"), live.advance("Alles hat"))
        assertEquals(LiveText.Edit(0, " ein"), live.advance("Alles hat ein"))
        assertEquals(LiveText.Edit(0, ""), live.advance("Alles hatte"))
        assertEquals("Alles hat ein", live.written)
    }

    @Test
    fun `am Ende wird ab der ersten Abweichung korrigiert`() {
        val live = LiveText()
        live.advance("Alles hat ein")
        assertEquals(LiveText.Edit(4, "te."), live.finish("Alles hatte."))
    }

    @Test
    fun `Sprachmarke verschwindet`() {
        assertEquals("Hallo Welt.", withoutLanguageTag("Hallo Welt. <de-DE>"))
        assertEquals("Eins. Zwei.", withoutLanguageTag("Eins. <de-DE> Zwei. <en-US>"))
        assertEquals("a < b > c", withoutLanguageTag("a < b > c"))
    }
}
