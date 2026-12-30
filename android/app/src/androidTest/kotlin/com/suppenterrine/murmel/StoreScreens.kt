package com.suppenterrine.murmel

import android.content.ComponentName
import android.content.Intent
import android.graphics.Bitmap
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import java.io.File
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
        look(Theme.LIGHT, Accent.RUST, live = true)
        play()
        context.startActivity(
            Intent().setComponent(ComponentName(instrumentation.context.packageName, "com.suppenterrine.murmel.DemoChat"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK),
        )
        find(mic).click()
        Thread.sleep(2_300)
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
        file.outputStream().use {
            instrumentation.uiAutomation.takeScreenshot().compress(Bitmap.CompressFormat.PNG, 100, it)
        }
    }
}
