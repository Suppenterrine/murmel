package com.suppenterrine.murmel

import android.app.UiAutomation
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.os.SystemClock
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeNotNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Kein Test: Macht die Rohbilder für den Play Store. Läuft nur mit `-e store <Name>`;
 * der Name steht vorn im Dateinamen (siehe PLAY-STORE.md).
 */
@RunWith(AndroidJUnit4::class)
class StoreScreens : ButtonTest() {
    private val prefix = InstrumentationRegistry.getArguments().getString("store")

    @Before
    fun onlyOnRequest() = assumeNotNull(prefix)

    @Test
    fun chat() {
        // Neben die Nachrichten statt darauf; danach wieder an den Platz des Besitzers.
        val place = context.getSharedPreferences("floating_button", Context.MODE_PRIVATE)
        val height = place.getFloat("height", 0.4f)
        place.edit().putFloat("height", if (device.displayWidth < device.displayHeight) 0.62f else 0.55f).commit()
        try {
            photographChat()
        } finally {
            place.edit().putFloat("height", height).commit()
        }
    }

    private fun photographChat() {
        look(Theme.LIGHT, Accent.RUST, live = true)
        play()
        context.startActivity(
            Intent().setComponent(ComponentName(instrumentation.context.packageName, "com.suppenterrine.murmel.DemoChat"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK),
        )
        // Der Wechsel von hell und dunkel baut den Knopf noch einmal neu auf.
        Thread.sleep(2_000)
        find(mic).click()
        val field = find(By.clazz("android.widget.EditText"))
        val deadline = SystemClock.uptimeMillis() + 8_000
        while (!field.text.orEmpty().contains("Wurst hat zwei")) {
            assertTrue("Pointe fehlt: ${field.text}", SystemClock.uptimeMillis() < deadline)
            Thread.sleep(30)
        }
        // Die Anzeige hinkt dem gemeldeten Text etwas hinterher.
        Thread.sleep(150)
        shoot("chat")
        find(cancel).click()
    }

    @Test
    fun app() {
        look(Theme.DARK, Accent.RUST)
        open()
        shoot("start")
        find(By.text(context.getString(R.string.page_models))).click()
        Thread.sleep(800)
        shoot("modelle")
    }

    @Test
    fun colours() {
        look(Theme.LIGHT, Accent.LAKE)
        open()
        find(By.text(context.getString(R.string.page_settings))).click()
        Thread.sleep(500)
        repeat(2) {
            device.swipe(device.displayWidth / 2, device.displayHeight * 7 / 10, device.displayWidth / 2, device.displayHeight / 5, 20)
        }
        Thread.sleep(1_000)
        shoot("farben")
    }

    private fun look(theme: Theme, accent: Accent, live: Boolean = false) {
        if (live) useLiveModel()
        Settings.load(context).copy(theme = theme, accent = accent).save(context)
        applyTheme(context, theme)
        Thread.sleep(500)
    }

    private fun open() {
        context.startActivity(
            Intent(context, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK),
        )
        // Beim Öffnen dreht die Murmel eine Runde.
        Thread.sleep(2_500)
    }

    private fun shoot(name: String) {
        val file = File(context.getExternalFilesDir("store"), "$prefix-$name.png")
        // Ohne die Kennung schaltet schon das Fotografieren den Knopf ab.
        val camera = instrumentation.getUiAutomation(UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES)
        file.outputStream().use {
            camera.takeScreenshot().compress(Bitmap.CompressFormat.PNG, 100, it)
        }
    }
}
