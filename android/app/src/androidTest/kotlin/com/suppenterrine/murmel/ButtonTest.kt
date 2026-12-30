package com.suppenterrine.murmel

import android.app.UiAutomation
import android.os.ParcelFileDescriptor
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.BySelector
import androidx.test.uiautomator.Configurator
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.UiObject2
import androidx.test.uiautomator.Until
import java.io.File
import org.junit.After
import org.junit.Assert.assertNotNull
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test

/** Schaltet den schwebenden Knopf für einen Test ein und stellt danach alles zurück. */
abstract class ButtonTest {
    protected val instrumentation = InstrumentationRegistry.getInstrumentation()
    protected val context = instrumentation.targetContext
    protected lateinit var device: UiDevice
    private var servicesBefore = ""
    private lateinit var settingsBefore: Settings

    protected fun shell(command: String): String =
        ParcelFileDescriptor.AutoCloseInputStream(
            instrumentation.getUiAutomation(UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES)
                .executeShellCommand(command),
        ).use { it.readBytes().decodeToString().trim() }

    protected fun find(selector: BySelector, timeout: Long = 10_000): UiObject2 {
        val found = device.wait(Until.findObject(selector), timeout)
        assertNotNull("Nicht gefunden: $selector", found)
        return found
    }

    protected val mic = By.res(context.packageName, "floating_mic")
    protected val cancel = By.res(context.packageName, "floating_cancel")

    private fun enableService(services: String) =
        shell("settings put secure enabled_accessibility_services $services")

    private fun disableService(others: List<String>) {
        if (others.isEmpty()) shell("settings delete secure enabled_accessibility_services")
        else enableService(others.joinToString(":"))
        Thread.sleep(700)
    }

    @Before
    fun prepare() {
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
    }

    @After
    fun restore() {
        AudioSource.create = ::MicSource
        if (::settingsBefore.isInitialized) {
            settingsBefore.save(context)
            applyTheme(context, settingsBefore.theme)
        }
        if (servicesBefore.contains("/")) enableService(servicesBefore)
        else shell("settings delete secure enabled_accessibility_services")
        device.pressHome()
    }

    protected fun play() {
        val wav = File(context.getExternalFilesDir(null), "test.wav")
        assumeTrue("test.wav fehlt", wav.exists())
        AudioSource.create = { WavSource(wav) }
    }

    protected fun useLiveModel() {
        val live = SpeechModel.all.first { it.live }
        assumeTrue("${live.name} nicht geladen", ModelStore.isReady(context, live))
        Settings(model = live.id).save(context)
        // Laden dauert länger als die Aufnahme; hier geht es um das Mitschreiben.
        SpeechEngine.start(context) {}.run {
            add(FloatArray(SAMPLE_RATE))
            finish()
        }
    }
}
