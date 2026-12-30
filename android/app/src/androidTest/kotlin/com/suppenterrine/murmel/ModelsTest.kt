package com.suppenterrine.murmel

import android.os.Bundle
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import java.util.Collections
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** Prüft jedes geladene Modell an derselben deutschen Aufnahme. Nicht geladene fallen aus. */
@RunWith(AndroidJUnit4::class)
class ModelsTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext
    private lateinit var before: Settings

    @Before fun remember() { before = Settings.load(context) }

    @After fun restore() {
        before.save(context)
        SpeechEngine.release()
    }

    private fun check(id: String, language: String) {
        val model = SpeechModel.all.first { it.id == id }
        assumeTrue("${model.name} nicht geladen", ModelStore.isReady(context, model))
        before.copy(model = id, language = language).save(context)
        val wav = WavSource.samples(File(context.getExternalFilesDir(null), "test.wav"))
        val partials = Collections.synchronizedList(mutableListOf<String>())
        fun transcribe(): Pair<String, Long> {
            val run = SpeechEngine.start(context) { partials += it }
            wav.toList().chunked(800).forEach { run.add(it.toFloatArray()) }
            val started = System.nanoTime()
            return run.finish() to (System.nanoTime() - started) / 1_000_000
        }
        val (_, cold) = transcribe()
        val (text, warm) = transcribe()
        instrumentation.sendStatus(0, Bundle().apply {
            putString("erkannt", "$id/$language kalt ${cold}ms warm ${warm}ms für ${wav.size / 16} ms: $text | ${partials.take(4)}")
        })
        assertTrue(text, text.startsWith("Alles hat ein Ende") && text.contains("Wurst hat zwei"))
        if (model.live) assertTrue("Keine Zwischenstände", partials.size >= 3)
    }

    @Test fun parakeet() = check("parakeet-v3", Settings.AUTO)
    @Test fun nemotronAutomatisch() = check("nemotron-3.5", Settings.AUTO)
    @Test fun nemotronDeutsch() = check("nemotron-3.5", "de")
    @Test fun canary() = check("canary-180m", "de")
    @Test fun whisperAutomatisch() = check("whisper-turbo", Settings.AUTO)
}
