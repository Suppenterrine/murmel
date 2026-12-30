package com.suppenterrine.murmel

import android.Manifest
import android.accessibilityservice.AccessibilityServiceInfo
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.accessibility.AccessibilityManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** Alles, was die Oberfläche über den Zustand von Murmel wissen muss. */
data class AppState(
    val microphone: Boolean,
    val button: Boolean,
    val models: Map<String, ModelStore.State>,
    val active: SpeechModel?,
    val freeBytes: Long,
) {
    val ready = microphone && button && active != null
}

class MainActivity : ComponentActivity() {
    private val main = Handler(Looper.getMainLooper())
    private var settings by mutableStateOf(Settings())
    private var state by mutableStateOf<AppState?>(null)

    // Berechtigungen und Downloads ändern sich außerhalb der App. Gleicher
    // Zustand löst in Compose kein Neuzeichnen aus, das Nachfragen ist billig.
    private val refresh = object : Runnable {
        override fun run() {
            state = readState()
            main.postDelayed(this, 500)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        settings = Settings.load(this)
        state = readState()
        enableEdgeToEdge()
        setContent {
            MurmelTheme(settings.accent) {
                state?.let { MurmelApp(it, settings, ::change, actions) }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        refresh.run()
    }

    override fun onPause() {
        main.removeCallbacks(refresh)
        super.onPause()
    }

    private fun change(new: Settings) {
        val old = settings
        settings = new
        new.save(this)
        if (old.theme != new.theme) applyTheme(this, new.theme)
        state = readState()
    }

    private fun readState() = AppState(
        microphone = checkSelfPermission(Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED,
        button = getSystemService(AccessibilityManager::class.java)
            .getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK)
            .any { it.resolveInfo.serviceInfo.packageName == packageName },
        models = SpeechModel.all.associate { it.id to ModelStore.poll(this, it) },
        active = ModelStore.active(this),
        // Gerundet, sonst zeichnet jedes geschriebene Kilobyte die Liste neu.
        freeBytes = ModelStore.freeBytes(this) / 100_000_000 * 100_000_000,
    )

    private val actions = object : Actions {
        override fun allowMicrophone() = requestMicrophone()

        override fun enableButton() =
            startActivity(Intent(android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS))

        override fun download(model: SpeechModel) {
            ModelStore.download(this@MainActivity, model)
            state = readState()
        }

        override fun delete(model: SpeechModel) {
            SpeechEngine.release()
            ModelStore.delete(this@MainActivity, model)
            state = readState()
        }
    }

    private fun requestMicrophone() {
        val prefs = getPreferences(MODE_PRIVATE)
        val asked = prefs.getBoolean(ASKED, false)
        if (asked && !shouldShowRequestPermissionRationale(Manifest.permission.RECORD_AUDIO)) {
            // Endgültig abgelehnt: Android zeigt den Dialog nicht mehr.
            startActivity(
                Intent(
                    android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.fromParts("package", packageName, null),
                ),
            )
        } else {
            prefs.edit().putBoolean(ASKED, true).apply()
            requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), 0)
        }
    }

    private companion object {
        const val ASKED = "asked_for_microphone"
    }
}
