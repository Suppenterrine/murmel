package com.suppenterrine.murmel

import android.content.Context
import android.util.Log
import com.k2fsa.sherpa.onnx.OfflineCanaryModelConfig
import com.k2fsa.sherpa.onnx.OfflineModelConfig
import com.k2fsa.sherpa.onnx.OfflineRecognizer
import com.k2fsa.sherpa.onnx.OfflineRecognizerConfig
import com.k2fsa.sherpa.onnx.OfflineTransducerModelConfig
import com.k2fsa.sherpa.onnx.OfflineWhisperModelConfig
import com.k2fsa.sherpa.onnx.OnlineModelConfig
import com.k2fsa.sherpa.onnx.OnlineRecognizer
import com.k2fsa.sherpa.onnx.OnlineRecognizerConfig
import com.k2fsa.sherpa.onnx.OnlineStream
import com.k2fsa.sherpa.onnx.OnlineTransducerModelConfig
import java.util.concurrent.Callable
import java.util.concurrent.ExecutionException
import java.util.concurrent.Future
import java.util.concurrent.ScheduledFuture
import java.util.concurrent.ScheduledThreadPoolExecutor
import java.util.concurrent.TimeUnit

/** Eine laufende Umwandlung: Audio hinein, am Ende Text heraus. */
interface Transcription {
    fun add(samples: FloatArray)

    /** Wartet auf den Rest und liefert den ganzen Text. */
    fun finish(): String

    fun cancel()
}

/**
 * Hält das Modell und rechnet. Alles Native läuft auf einem einzigen Thread,
 * deshalb kann nichts entladen werden, während es rechnet.
 */
object SpeechEngine {
    private const val TAG = "Murmel"
    private const val THREADS = 4

    private class Loaded(val key: String, val offline: OfflineRecognizer?, val online: OnlineRecognizer?) {
        fun release() {
            offline?.release()
            online?.release()
        }
    }

    private val executor = ScheduledThreadPoolExecutor(1) { task ->
        Thread(task, "murmel-speech")
    }.apply { removeOnCancelPolicy = true }

    private var loaded: Loaded? = null
    private var unload: ScheduledFuture<*>? = null

    /** Lädt das Modell vorsorglich, damit es beim Ende des Diktats bereitsteht. */
    fun warmUp(context: Context) {
        val app = context.applicationContext
        val settings = Settings.load(app)
        val model = ModelStore.active(app) ?: return
        executor.execute {
            try {
                load(app, model, settings)
            } catch (e: Exception) {
                Log.e(TAG, "Modell lässt sich nicht laden", e)
            }
            unloadLater(settings)
        }
    }

    /** Gibt den Arbeitsspeicher frei, etwa bevor ein Modell gelöscht wird. */
    fun release() {
        executor.execute {
            loaded?.release()
            loaded = null
        }
    }

    /** [onPartial] liefert bei Live-Modellen den bisherigen Text, auf dem Rechen-Thread. */
    fun start(context: Context, onPartial: (String) -> Unit): Transcription {
        val app = context.applicationContext
        val settings = Settings.load(app)
        val model = checkNotNull(ModelStore.active(app)) { "Kein Modell geladen" }
        return if (model.live) Live(app, model, settings, onPartial) else Whole(app, model, settings)
    }

    /** Für Modelle, die ganze Abschnitte brauchen. */
    private class Whole(
        private val context: Context,
        private val model: SpeechModel,
        private val settings: Settings,
    ) : Transcription {
        private val segmenter = Segmenter()
        private val parts = mutableListOf<Future<String>>()

        override fun add(samples: FloatArray) = segmenter.add(samples).forEach(::submit)

        override fun finish(): String {
            val rest = segmenter.flush()
            // Ein versehentlicher Doppeltipp ist kein Diktat.
            if (rest.size >= SAMPLE_RATE / 4) submit(rest)
            return joinSegments(parts.map { await(it) })
        }

        override fun cancel() = parts.forEach { it.cancel(false) }

        private fun submit(samples: FloatArray) {
            parts += run(settings) {
                val recognizer = checkNotNull(load(context, model, settings).offline)
                val stream = recognizer.createStream()
                try {
                    timed(samples.size) {
                        stream.acceptWaveform(samples, SAMPLE_RATE)
                        recognizer.decode(stream)
                        recognizer.getResult(stream).text
                    }
                } finally {
                    stream.release()
                }
            }
        }
    }

    /** Für Modelle, die mitschreiben, während gesprochen wird. */
    private class Live(
        private val context: Context,
        private val model: SpeechModel,
        private val settings: Settings,
        private val onPartial: (String) -> Unit,
    ) : Transcription {
        // Nur auf dem Rechen-Thread angefasst.
        private var stream: OnlineStream? = null
        private var last = ""

        @Volatile private var cancelled = false
        private var failure: Future<*>? = null

        override fun add(samples: FloatArray) {
            // Ein früher Fehler (Modell kaputt) soll nicht erst am Ende auffallen.
            failure?.takeIf { it.isDone }?.let { await(it) }
            failure = run(settings) { if (!cancelled) feed(samples) }
        }

        override fun finish(): String = await(
            run(settings) {
                try {
                    // Etwas Stille hinterher, sonst bleibt das letzte Wort im Modell stecken.
                    timed(0) {
                        feed(FloatArray(SAMPLE_RATE))
                        val recognizer = checkNotNull(load(context, model, settings).online)
                        stream?.inputFinished()
                        decode(recognizer)
                        last
                    }
                } finally {
                    close()
                }
            },
        )

        override fun cancel() {
            cancelled = true
            run(settings) { close() }
        }

        private fun feed(samples: FloatArray) {
            val recognizer = checkNotNull(load(context, model, settings).online)
            val open = stream ?: recognizer.createStream("").also { new ->
                new.setOption("language", settings.languageFor(model) ?: Settings.AUTO)
                // Ohne kurze Stille vorweg verschluckt das Modell das erste Wort.
                new.acceptWaveform(FloatArray(SAMPLE_RATE * 3 / 10), SAMPLE_RATE)
                stream = new
            }
            open.acceptWaveform(samples, SAMPLE_RATE)
            decode(recognizer)
        }

        private fun decode(recognizer: OnlineRecognizer) {
            val open = stream ?: return
            var worked = false
            while (recognizer.isReady(open)) {
                recognizer.decode(open)
                worked = true
            }
            if (!worked) return
            val text = withoutLanguageTag(recognizer.getResult(open).text)
            if (text != last) {
                last = text
                onPartial(text)
            }
        }

        private fun close() {
            stream?.release()
            stream = null
        }
    }

    private fun <T> run(settings: Settings, work: () -> T): Future<T> = executor.submit(
        Callable {
            try {
                work()
            } finally {
                unloadLater(settings)
            }
        },
    )

    private fun <T> await(future: Future<T>): T = try {
        future.get()
    } catch (e: ExecutionException) {
        throw e.cause ?: e
    }

    /** Nur Zeiten ins Log, niemals den Text. */
    private fun timed(samples: Int, work: () -> String): String {
        val started = System.nanoTime()
        return work().also {
            Log.i(TAG, "${samples * 1000L / SAMPLE_RATE} ms Audio in " +
                "${(System.nanoTime() - started) / 1_000_000} ms umgewandelt")
        }
    }

    private fun load(context: Context, model: SpeechModel, settings: Settings): Loaded {
        val language = settings.languageFor(model)
        // Whisper und Canary bekommen die Sprache beim Laden, Nemotron pro Diktat.
        val key = if (model.live) model.id else "${model.id}/$language"
        loaded?.let {
            if (it.key == key) return it
            it.release()
            loaded = null
        }
        check(ModelStore.isReady(context, model)) { "Modell fehlt" }
        val started = System.nanoTime()
        fun path(name: String) = ModelStore.file(context, model, name).path

        fun offline(config: OfflineModelConfig) = Loaded(
            key, OfflineRecognizer(null, OfflineRecognizerConfig(modelConfig = config)), null,
        )
        val result = when (model.kind) {
            SpeechModel.Kind.PARAKEET -> offline(
                OfflineModelConfig(
                    transducer = OfflineTransducerModelConfig(
                        encoder = path("encoder.int8.onnx"),
                        decoder = path("decoder.int8.onnx"),
                        joiner = path("joiner.int8.onnx"),
                    ),
                    tokens = path("tokens.txt"),
                    modelType = "nemo_transducer",
                    numThreads = THREADS,
                ),
            )
            SpeechModel.Kind.CANARY -> offline(
                OfflineModelConfig(
                    canary = OfflineCanaryModelConfig(
                        encoder = path("encoder.int8.onnx"),
                        decoder = path("decoder.int8.onnx"),
                        srcLang = language ?: "en",
                        tgtLang = language ?: "en",
                    ),
                    tokens = path("tokens.txt"),
                    numThreads = THREADS,
                ),
            )
            SpeechModel.Kind.WHISPER -> offline(
                OfflineModelConfig(
                    whisper = OfflineWhisperModelConfig(
                        encoder = path("turbo-encoder.int8.onnx"),
                        decoder = path("turbo-decoder.int8.onnx"),
                        language = language ?: "",
                    ),
                    tokens = path("turbo-tokens.txt"),
                    modelType = "whisper",
                    numThreads = THREADS,
                ),
            )
            SpeechModel.Kind.NEMOTRON -> Loaded(
                key,
                null,
                OnlineRecognizer(
                    null,
                    OnlineRecognizerConfig(
                        modelConfig = OnlineModelConfig(
                            transducer = OnlineTransducerModelConfig(
                                encoder = path("encoder.int8.onnx"),
                                decoder = path("decoder.int8.onnx"),
                                joiner = path("joiner.int8.onnx"),
                            ),
                            tokens = path("tokens.txt"),
                            numThreads = THREADS,
                        ),
                        enableEndpoint = false,
                    ),
                ),
            )
        }
        loaded = result
        Log.i(TAG, "${model.name} geladen in ${(System.nanoTime() - started) / 1_000_000} ms")
        return result
    }

    /** Das Modell belegt viel Arbeitsspeicher; ungenutzt soll es nicht liegen bleiben. */
    private fun unloadLater(settings: Settings) {
        unload?.cancel(false)
        unload = executor.schedule({
            loaded?.release()
            loaded = null
        }, settings.unloadMinutes.toLong(), TimeUnit.MINUTES)
    }
}
