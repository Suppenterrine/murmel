package com.suppenterrine.murmel

import android.content.Intent
import android.media.AudioManager
import android.os.Bundle
import android.os.ParcelFileDescriptor
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.BySelector
import androidx.test.uiautomator.Configurator
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.UiObject2
import androidx.test.uiautomator.Until
import java.io.File
import java.util.regex.Pattern
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Bedient die echte Tastatur auf dem Gerät. Statt des Mikrofons spielt sie eine
 * Aufnahme ein. Braucht das geladene Modell und `test.wav` (16 kHz, mono) im
 * Dateiordner der App, siehe android/README.md.
 */
@RunWith(AndroidJUnit4::class)
class DictationFlowTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext
    private val device = UiDevice.getInstance(instrumentation)
    private val ime = "com.suppenterrine.murmel/.MurmelIme"
    private var previousIme = ""

    /** Spielt die Aufnahme in Echtzeit ab, danach Stille. */
    private class WavSource(file: File, private val repeat: Int) : AudioSource {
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

    private fun shell(command: String): String =
        ParcelFileDescriptor.AutoCloseInputStream(
            instrumentation.uiAutomation.executeShellCommand(command),
        ).use { it.readBytes().decodeToString().trim() }

    private fun find(selector: BySelector, timeout: Long = 10_000): UiObject2 {
        val found = device.wait(Until.findObject(selector), timeout)
        assertNotNull("Nicht gefunden: $selector", found)
        return found
    }

    private fun key(id: String) = find(By.res(context.packageName, id))
    private fun field() = key("try_field")
    private fun fieldText() = field().text.orEmpty().takeIf { it != context.getString(R.string.try_here) }.orEmpty()

    private fun waitForIdle(timeout: Long = 60_000) {
        assertTrue(
            "Umwandlung hängt",
            device.wait(Until.gone(By.res(context.packageName, "cancel")), timeout),
        )
    }

    @Before
    fun openKeyboard() {
        assumeTrue("Modell fehlt", ModelStore.isReady(context))
        // Die Laufzeitanzeige ändert sich ständig; auf völlige Ruhe zu warten lohnt nicht.
        Configurator.getInstance().waitForIdleTimeout = 500
        previousIme = shell("settings get secure default_input_method")
        shell("pm grant ${context.packageName} android.permission.RECORD_AUDIO")
        shell("ime enable $ime")
        shell("ime set $ime")
        context.startActivity(
            Intent(context, SetupActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK),
        )
        field().click()
        key("mic")
    }

    @After
    fun restore() {
        AudioSource.create = ::MicSource
        if (previousIme.isNotEmpty()) shell("ime set $previousIme")
    }

    private fun play(repeat: Int = 1): File {
        val wav = File(context.getExternalFilesDir(null), "test.wav")
        assumeTrue("test.wav fehlt", wav.exists())
        AudioSource.create = { WavSource(wav, repeat) }
        return wav
    }

    @Test
    fun diktatLandetImFeldUndLaesstSichWiederholen() {
        play()
        key("mic").click()
        Thread.sleep(5_000)
        key("mic").click()
        waitForIdle()
        val once = fieldText()
        instrumentation.sendStatus(0, Bundle().apply { putString("erkannt", once) })
        assertTrue("Zu wenig Text: '$once'", once.split(" ").size >= 4)

        key("insert_last").click()
        device.waitForIdle()
        Thread.sleep(500)
        assertEquals("$once $once", fieldText())
    }

    @Test
    fun abbrechenSchreibtNichts() {
        play()
        key("mic").click()
        Thread.sleep(2_000)
        key("cancel").click()
        waitForIdle(2_000)
        Thread.sleep(4_000)
        assertEquals("", fieldText())
    }

    @Test
    fun verschwindetDieTastaturBleibtDasDiktatErhalten() {
        play()
        key("mic").click()
        Thread.sleep(5_000)
        device.pressBack()
        Thread.sleep(8_000)
        assertEquals("Darf nicht blind eingefügt werden", "", fieldText())
        field().click()
        key("insert_last").click()
        Thread.sleep(500)
        assertFalse(fieldText().isEmpty())
    }

    @Test
    fun langesDiktatWirdZerlegt() {
        play(repeat = 7)
        key("mic").click()
        Thread.sleep(28_000)
        key("mic").click()
        waitForIdle()
        val words = fieldText().split(" ").size
        assertTrue("Nur $words Wörter", words >= 24)
    }

    /** Das echte Mikrofon, mit der Tastatur über einer fremden App. */
    @Test
    fun mikrofonWirdVomSystemNichtStummgeschaltet() {
        context.startActivity(
            Intent(android.provider.Settings.ACTION_APP_SEARCH_SETTINGS)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
        find(By.res(Pattern.compile(".*:id/search_src_text"))).click()
        key("mic").click()
        Thread.sleep(1_500)
        val active = context.getSystemService(AudioManager::class.java).activeRecordingConfigurations
        assertTrue("Keine Aufnahme aktiv", active.isNotEmpty())
        assertFalse("Vom System stummgeschaltet", active.any { it.isClientSilenced })
        key("cancel").click()
    }
}
