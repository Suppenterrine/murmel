package com.suppenterrine.murmel

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SegmenterTest {
    /** Eindeutige, laute Werte, damit jede Verschiebung auffällt. */
    private fun speech(size: Int) = FloatArray(size) { 0.5f + (it % 1000) / 10_000f }

    @Test
    fun `kurzes Diktat bleibt ein Stueck`() {
        val segmenter = Segmenter()
        val audio = speech(5 * SAMPLE_RATE)
        assertTrue(segmenter.add(audio).isEmpty())
        assertArrayEquals(audio, segmenter.flush(), 0f)
        assertEquals(0, segmenter.flush().size)
    }

    @Test
    fun `geschnitten wird in der Sprechpause`() {
        val pause = 14 * SAMPLE_RATE until 14 * SAMPLE_RATE + SAMPLE_RATE / 2
        val audio = speech(25 * SAMPLE_RATE).also { for (i in pause) it[i] = 0f }
        val cut = Segmenter().add(audio).single().size
        assertTrue("Schnitt bei $cut", cut in pause)
    }

    @Test
    fun `kein Sample geht verloren, egal wie es ankommt`() {
        val audio = speech(95 * SAMPLE_RATE + 123)
        for (chunk in listOf(800, 7_777, audio.size)) {
            val segmenter = Segmenter()
            val parts = audio.toList().chunked(chunk).flatMap { segmenter.add(it.toFloatArray()) }
            assertTrue(parts.all { it.size in Segmenter.MIN..Segmenter.MAX })
            val whole = (parts + segmenter.flush()).reduce(FloatArray::plus)
            assertArrayEquals(audio, whole, 0f)
        }
    }
}
