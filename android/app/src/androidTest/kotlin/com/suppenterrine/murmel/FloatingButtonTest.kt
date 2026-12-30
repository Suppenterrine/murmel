package com.suppenterrine.murmel

import android.content.Intent
import android.media.AudioManager
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.uiautomator.By
import androidx.test.uiautomator.Until
import java.util.regex.Pattern
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** Bedient den schwebenden Knopf über einer fremden App, der Suche der Einstellungen. */
@RunWith(AndroidJUnit4::class)
class FloatingButtonTest : ButtonTest() {
    private val search = By.res(Pattern.compile(".*:id/search_src_text"))

    @Before
    fun openForeignTextField() {
        device.pressHome()
        context.startActivity(
            Intent(android.provider.Settings.ACTION_APP_SEARCH_SETTINGS)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK),
        )
        find(search).click()
        find(mic)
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
