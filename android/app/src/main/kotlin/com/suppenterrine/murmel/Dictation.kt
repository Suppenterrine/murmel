package com.suppenterrine.murmel

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.util.Log
import java.util.concurrent.Future
import kotlin.concurrent.thread
import kotlin.math.sqrt

/**
 * Ein einzelnes Diktat vom ersten Ton bis zum Text. Die Rückrufe kommen auf dem
 * Hauptthread; nach [cancel] kommt keiner mehr.
 */
class Dictation(
    private val context: Context,
    private val onLevel: (Float) -> Unit,
    private val onDone: (Result<String>) -> Unit,
) {
    class MicrophoneException(cause: Throwable?) : Exception(cause)

    private val main = Handler(Looper.getMainLooper())

    @Volatile private var recording = true
    @Volatile private var cancelled = false

    fun start() {
        thread(name = "murmel-audio") { run() }
    }

    /** Beendet die Aufnahme; das Ergebnis folgt über [onDone]. */
    fun stop() {
        recording = false
    }

    fun cancel() {
        cancelled = true
        recording = false
    }

    private fun run() {
        val parts = mutableListOf<Future<String>>()
        val result = runCatching {
            record(parts)
            joinSegments(parts.map { it.get() })
        }
        result.exceptionOrNull()?.let { Log.e("Murmel", "Diktat fehlgeschlagen", it) }
        if (cancelled) parts.forEach { it.cancel(false) }
        main.post { if (!cancelled) onDone(result) }
    }

    private fun record(parts: MutableList<Future<String>>) {
        val segmenter = Segmenter()
        val chunk = ShortArray(SAMPLE_RATE / 20)
        var source: AudioSource? = null
        var heard = false
        try {
            source = AudioSource.create().also { it.start() }
            while (recording) {
                val n = source.read(chunk)
                // Bricht das Mikrofon mitten im Diktat weg, zählt das bisher Gesagte.
                if (n <= 0) break
                heard = true
                val samples = FloatArray(n) { chunk[it] / 32768f }
                segmenter.add(samples).forEach { parts += SpeechEngine.transcribe(context, it) }
                val level = rms(samples)
                main.post { if (recording) onLevel(level) }
            }
        } catch (e: Exception) {
            throw MicrophoneException(e)
        } finally {
            source?.close()
        }
        if (cancelled) return
        if (!heard && recording) throw MicrophoneException(null)
        val rest = segmenter.flush()
        // Ein versehentlicher Doppeltipp ist kein Diktat.
        if (rest.size >= SAMPLE_RATE / 4) parts += SpeechEngine.transcribe(context, rest)
    }

    private fun rms(samples: FloatArray): Float {
        var sum = 0f
        for (s in samples) sum += s * s
        return sqrt(sum / samples.size)
    }
}
