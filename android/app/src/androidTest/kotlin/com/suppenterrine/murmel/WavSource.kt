package com.suppenterrine.murmel

import java.io.File

/** Spielt eine Aufnahme (WAV, 16 kHz, mono) in Echtzeit ab, danach Stille. */
class WavSource(file: File, private val repeat: Int = 1) : AudioSource {
    private val samples = file.readBytes().let { bytes ->
        ShortArray((bytes.size - 44) / 2) {
            val i = 44 + it * 2
            ((bytes[i + 1].toInt() shl 8) or (bytes[i].toInt() and 0xff)).toShort()
        }
    }
    private var position = 0

    override fun start() = Unit

    override fun read(into: ShortArray): Int {
        Thread.sleep(into.size * 1000L / SAMPLE_RATE)
        for (i in into.indices) {
            into[i] = if (position < samples.size * repeat) samples[position % samples.size] else 0
            position++
        }
        return into.size
    }

    override fun close() = Unit
}
