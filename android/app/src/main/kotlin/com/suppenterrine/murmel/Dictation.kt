package com.suppenterrine.murmel

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.util.Log
import kotlin.concurrent.thread
import kotlin.math.sqrt

/**
 * Ein einzelnes Diktat vom ersten Ton bis zum Text. Die Rückrufe kommen auf dem
 * Hauptthread; nach [cancel] kommt keiner mehr.
 */
class Dictation(
    private val context: Context,
    private val onLevel: (Float) -> Unit,
    private val onPartial: (String) -> Unit = {},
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
        var transcription: Transcription? = null
        val result = runCatching {
            val running = SpeechEngine.start(context) { text ->
                main.post { if (!cancelled) onPartial(text) }
            }
            transcription = running
            record(running)
            if (cancelled) "" else running.finish()
        }
        result.exceptionOrNull()?.let { Log.e("Murmel", "Diktat fehlgeschlagen", it) }
        if (cancelled || result.isFailure) transcription?.cancel()
        main.post { if (!cancelled) onDone(result) }
    }

    private fun record(transcription: Transcription) {
        val chunk = ShortArray(SAMPLE_RATE / 20)
        var heard = false
        val source = try {
            AudioSource.create()
        } catch (e: Exception) {
            throw MicrophoneException(e)
        }
        try {
            try {
                source.start()
            } catch (e: Exception) {
                throw MicrophoneException(e)
            }
            while (recording) {
                val n = source.read(chunk)
                // Bricht das Mikrofon mitten im Diktat weg, zählt das bisher Gesagte.
                if (n <= 0) break
                heard = true
                val samples = FloatArray(n) { chunk[it] / 32768f }
                transcription.add(samples)
                val level = rms(samples)
                main.post { if (recording) onLevel(level) }
            }
        } finally {
            source.close()
        }
        if (!heard && recording) throw MicrophoneException(null)
    }

    private fun rms(samples: FloatArray): Float {
        var sum = 0f
        for (s in samples) sum += s * s
        return sqrt(sum / samples.size)
    }
}
