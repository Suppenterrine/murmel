package com.suppenterrine.murmel

import android.content.Context
import android.util.Log
import com.k2fsa.sherpa.onnx.OfflineModelConfig
import com.k2fsa.sherpa.onnx.OfflineRecognizer
import com.k2fsa.sherpa.onnx.OfflineRecognizerConfig
import com.k2fsa.sherpa.onnx.OfflineTransducerModelConfig
import java.util.concurrent.Callable
import java.util.concurrent.Future
import java.util.concurrent.ScheduledFuture
import java.util.concurrent.ScheduledThreadPoolExecutor
import java.util.concurrent.TimeUnit

/**
 * Hält das Modell und wandelt Abschnitte nacheinander um. Alles läuft auf einem
 * einzigen Thread, deshalb kann nichts entladen werden, während es rechnet.
 */
object SpeechEngine {
    private const val TAG = "Murmel"
    private const val IDLE_MINUTES = 5L

    private val executor = ScheduledThreadPoolExecutor(1) { task ->
        Thread(task, "murmel-speech")
    }.apply { removeOnCancelPolicy = true }

    private var recognizer: OfflineRecognizer? = null
    private var unload: ScheduledFuture<*>? = null

    /** Lädt das Modell vorsorglich, damit es beim Ende des Diktats bereitsteht. */
    fun warmUp(context: Context) {
        val app = context.applicationContext
        executor.execute {
            try {
                load(app)
            } catch (e: Exception) {
                Log.e(TAG, "Modell lässt sich nicht laden", e)
            }
            unloadLater()
        }
    }

    fun transcribe(context: Context, samples: FloatArray): Future<String> {
        val app = context.applicationContext
        return executor.submit(Callable {
            try {
                decode(load(app), samples)
            } finally {
                unloadLater()
            }
        })
    }

    private fun decode(recognizer: OfflineRecognizer, samples: FloatArray): String {
        val started = System.nanoTime()
        val stream = recognizer.createStream()
        try {
            stream.acceptWaveform(samples, SAMPLE_RATE)
            recognizer.decode(stream)
            // Nur Zeiten ins Log, niemals den Text.
            Log.i(TAG, "${samples.size * 1000L / SAMPLE_RATE} ms Audio in " +
                "${(System.nanoTime() - started) / 1_000_000} ms umgewandelt")
            return recognizer.getResult(stream).text
        } finally {
            stream.release()
        }
    }

    private fun load(context: Context): OfflineRecognizer {
        recognizer?.let { return it }
        check(ModelStore.isReady(context)) { "Modell fehlt" }
        val started = System.nanoTime()
        fun path(name: String) = ModelStore.file(context, name).path
        val config = OfflineRecognizerConfig(
            modelConfig = OfflineModelConfig(
                transducer = OfflineTransducerModelConfig(
                    encoder = path("encoder.int8.onnx"),
                    decoder = path("decoder.int8.onnx"),
                    joiner = path("joiner.int8.onnx"),
                ),
                tokens = path("tokens.txt"),
                modelType = "nemo_transducer",
                numThreads = 4,
            ),
        )
        return OfflineRecognizer(null, config).also {
            recognizer = it
            Log.i(TAG, "Modell geladen in ${(System.nanoTime() - started) / 1_000_000} ms")
        }
    }

    /** Das Modell belegt viel Arbeitsspeicher; ungenutzt soll es nicht liegen bleiben. */
    private fun unloadLater() {
        unload?.cancel(false)
        unload = executor.schedule({
            recognizer?.release()
            recognizer = null
        }, IDLE_MINUTES, TimeUnit.MINUTES)
    }
}
