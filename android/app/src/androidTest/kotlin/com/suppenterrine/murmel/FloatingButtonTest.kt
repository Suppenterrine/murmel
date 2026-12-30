package com.suppenterrine.murmel

import android.app.UiAutomation
import android.content.Intent
import android.media.AudioManager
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

/** Bedient den schwebenden Knopf über einer fremden App, der Suche der Einstellungen. */
@RunWith(AndroidJUnit4::class)
class FloatingButtonTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext
    private lateinit var device: UiDevice
    private var servicesBefore = ""
    private lateinit var settingsBefore: Settings

    private fun shell(command: String): String =
        ParcelFileDescriptor.AutoCloseInputStream(
            instrumentation.getUiAutomation(UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES)
                .executeShellCommand(command),
        ).use { it.readBytes().decodeToString().trim() }

    private fun find(selector: BySelector, timeout: Long = 10_000): UiObject2 {
        val found = device.wait(Until.findObject(selector), timeout)
        assertNotNull("Nicht gefunden: $selector", found)
        return found
    }

    private val mic = By.res(context.packageName, "floating_mic")
    private val cancel = By.res(context.packageName, "floating_cancel")
    private val search = By.res(Pattern.compile(".*:id/search_src_text"))

    private fun enableService(services: String) =
        shell("settings put secure enabled_accessibility_services $services")

    private fun disableService(others: List<String>) {
        if (others.isEmpty()) shell("settings delete secure enabled_accessibility_services")
        else enableService(others.joinToString(":"))
        Thread.sleep(700)
    }

    @Before
    fun openForeignTextField() {
        assumeTrue("Modell fehlt", ModelStore.active(context) != null)
        settingsBefore = Settings.load(context)
        Settings().save(context)
        // Ohne diese Kennung schaltet die Testumgebung alle Bedienungshilfen ab.
        Configurator.getInstance().apply {
            uiAutomationFlags = UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES
            waitForIdleTimeout = 500
        }
        device = UiDevice.getInstance(instrumentation)
        servicesBefore = shell("settings get secure enabled_accessibility_services")
        shell("pm grant ${context.packageName} android.permission.RECORD_AUDIO")
        val others = servicesBefore.split(":")
            .filter { it.contains("/") && !it.startsWith(context.packageName) }
        // Der Teststart beendet die App. Ein schon eingeschalteter Dienst startet
        // erst wieder, wenn sich die Einstellung wirklich ändert.
        disableService(others)
        enableService((others + "${context.packageName}/.FloatingButton").joinToString(":"))
        device.pressHome()
        context.startActivity(
            Intent(android.provider.Settings.ACTION_APP_SEARCH_SETTINGS)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK),
        )
        find(search).click()
        find(mic)
    }

    @After
    fun restore() {
        AudioSource.create = ::MicSource
        if (::settingsBefore.isInitialized) settingsBefore.save(context)
        if (servicesBefore.contains("/")) enableService(servicesBefore)
        else shell("settings delete secure enabled_accessibility_services")
        device.pressHome()
    }

    private fun play() {
        val wav = File(context.getExternalFilesDir(null), "test.wav")
        assumeTrue("test.wav fehlt", wav.exists())
        AudioSource.create = { WavSource(wav) }
    }

    @Test
    fun diktatLandetSofortImFremdenFeld() {
        play()
        find(mic).click()
        Thread.sleep(4_500)
        find(mic).click()
        assertTrue(device.wait(Until.gone(cancel), 10_000))
        Thread.sleep(300)
        assertEquals("Alles hat ein Ende, nur die Wurst hat zwei.", find(search).text)
    }

    private fun useLiveModel() {
        val live = SpeechModel.all.first { it.live }
        assumeTrue("${live.name} nicht geladen", ModelStore.isReady(context, live))
        Settings(model = live.id).save(context)
        // Laden dauert länger als die Aufnahme; hier geht es um das Mitschreiben.
        SpeechEngine.start(context) {}.run {
            add(FloatArray(SAMPLE_RATE))
            finish()
        }
    }

    @Test
    fun liveErscheintDerTextBeimSprechen() {
        useLiveModel()
        play()
        find(mic).click()
        Thread.sleep(3_000)
        val halfway = find(search).text.orEmpty()
        assertTrue("Noch nichts da: '$halfway'", halfway.startsWith("Alles hat"))
        Thread.sleep(1_500)
        find(mic).click()
        assertTrue(device.wait(Until.gone(cancel), 10_000))
        Thread.sleep(300)
        val text = find(search).text
        assertTrue(text, text.startsWith(halfway) && text.contains("Wurst hat zwei"))
    }

    @Test
    fun verwerfenEntferntLiveGeschriebenes() {
        useLiveModel()
        play()
        find(mic).click()
        Thread.sleep(3_000)
        assertTrue(find(search).text.orEmpty().contains("Alles"))
        find(cancel).click()
        Thread.sleep(800)
        assertFalse(find(search).text.orEmpty().contains("Alles"))
    }

    @Test
    fun aufDemHomescreenWartetDerText() = textWartet { device.pressHome() }

    @Test
    fun inEinerAppOhneFeldWartetDerText() = textWartet {
        context.startActivity(
            Intent(android.provider.Settings.ACTION_DATE_SETTINGS)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }

    private fun textWartet(leave: () -> Unit) {
        play()
        find(mic).click()
        Thread.sleep(4_500)
        leave()
        Thread.sleep(1_000)
        find(mic).click()
        Thread.sleep(3_000)
        assertEquals(context.getString(R.string.insert_last), find(mic).contentDescription)
        find(cancel).click()
        assertTrue("Knopf bleibt ohne Feld stehen", device.wait(Until.gone(mic), 3_000))
    }

    /** Das echte Mikrofon: Android sperrt es für Apps im Hintergrund normalerweise. */
    @Test
    fun mikrofonIstUeberFremderAppFrei() {
        find(mic).click()
        Thread.sleep(1_500)
        val active = context.getSystemService(AudioManager::class.java).activeRecordingConfigurations
        assertTrue("Keine Aufnahme aktiv", active.isNotEmpty())
        assertFalse("Vom System stummgeschaltet", active.any { it.isClientSilenced })
        find(cancel).click()
    }
}
