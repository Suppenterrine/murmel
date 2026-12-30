package com.suppenterrine.murmel

import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** Spielt eine Aufnahme (WAV, 16 kHz, mono) in Echtzeit ab, danach Stille. */
class WavSource(file: File, private val repeat: Int = 1) : AudioSource {
    private val samples = samples(file)
    private var position = 0

    override fun start() = Unit

    override fun read(into: ShortArray): Int {
        Thread.sleep(into.size * 1000L / SAMPLE_RATE)
        for (i in into.indices) {
            val sample = if (position < samples.size * repeat) samples[position % samples.size] else 0f
            into[i] = (sample * 32768).toInt().toShort()
            position++
        }
        return into.size
    }

    override fun close() = Unit

    companion object {
        fun samples(file: File): FloatArray = file.readBytes().let { bytes ->
            val rate = ByteBuffer.wrap(bytes, 24, 4).order(ByteOrder.LITTLE_ENDIAN).int
            require(rate == SAMPLE_RATE) { "Die Aufnahme hat $rate Hz statt $SAMPLE_RATE" }
            FloatArray((bytes.size - 44) / 2) {
                val i = 44 + it * 2
                ((bytes[i + 1].toInt() shl 8) or (bytes[i].toInt() and 0xff)) / 32768f
            }
        }
    }
}
