package com.suppenterrine.murmel

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.View
import android.view.WindowInsets
import android.view.inputmethod.InputMethodManager
import android.widget.Button
import android.widget.ProgressBar

/** Vier Schritte bis zum ersten Diktat, danach nur noch ein Testfeld. */
class SetupActivity : Activity() {
    private val main = Handler(Looper.getMainLooper())
    private val refresh = object : Runnable {
        override fun run() {
            render()
            main.postDelayed(this, 500)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.setup)
        findViewById<View>(R.id.root).setOnApplyWindowInsetsListener { v, insets ->
            val bars = insets.getInsets(
                WindowInsets.Type.systemBars() or WindowInsets.Type.ime() or
                    WindowInsets.Type.displayCutout(),
            )
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            insets
        }
        findViewById<View>(R.id.step_mic).setOnClickListener { requestMic() }
        findViewById<View>(R.id.step_model).setOnClickListener {
            ModelStore.download(this)
            render()
        }
        findViewById<View>(R.id.step_enable).setOnClickListener {
            startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS))
        }
        findViewById<View>(R.id.step_select).setOnClickListener {
            getSystemService(InputMethodManager::class.java).showInputMethodPicker()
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

    private fun requestMic() {
        val prefs = getPreferences(MODE_PRIVATE)
        val asked = prefs.getBoolean(ASKED, false)
        if (asked && !shouldShowRequestPermissionRationale(Manifest.permission.RECORD_AUDIO)) {
            // Endgültig abgelehnt: Android zeigt den Dialog nicht mehr.
            startActivity(
                Intent(
                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.fromParts("package", packageName, null),
                ),
            )
        } else {
            prefs.edit().putBoolean(ASKED, true).apply()
            requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), 0)
        }
    }

    private fun render() {
        step(
            R.id.step_mic, getString(R.string.step_mic),
            checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED,
        )

        val state = ModelStore.poll(this)
        val label = when (state) {
            ModelStore.State.Missing, ModelStore.State.Ready -> getString(R.string.step_model)
            is ModelStore.State.Downloading ->
                getString(R.string.step_model_running, (state.fraction * 100).toInt())
            ModelStore.State.WaitingForNetwork -> getString(R.string.step_model_waiting)
            ModelStore.State.Verifying -> getString(R.string.step_model_verifying)
            ModelStore.State.Failed -> getString(R.string.step_model_failed)
        }
        step(
            R.id.step_model, label, state == ModelStore.State.Ready,
            clickable = state == ModelStore.State.Missing || state == ModelStore.State.Failed,
        )
        findViewById<ProgressBar>(R.id.progress).apply {
            visibility = if (state is ModelStore.State.Downloading) View.VISIBLE else View.GONE
            if (state is ModelStore.State.Downloading) progress = (state.fraction * 1000).toInt()
        }

        val enabled = getSystemService(InputMethodManager::class.java)
            .enabledInputMethodList.any { it.packageName == packageName }
        step(R.id.step_enable, getString(R.string.step_enable), enabled)

        val selected = Settings.Secure.getString(contentResolver, Settings.Secure.DEFAULT_INPUT_METHOD)
            ?.startsWith("$packageName/") == true
        // Der Wechsel muss auch danach möglich bleiben, etwa zurück zur alten Tastatur.
        step(R.id.step_select, getString(R.string.step_select), selected, clickable = enabled)
    }

    /** Läuft alle halbe Sekunde, deshalb nur anfassen, was sich geändert hat. */
    private fun step(id: Int, label: String, done: Boolean, clickable: Boolean = !done) {
        findViewById<Button>(id).apply {
            val shown = if (done) getString(R.string.done, label) else label
            if (text.toString() != shown) text = shown
            isEnabled = clickable
            val color = getColor(if (done) R.color.text_dim else R.color.text)
            if (currentTextColor != color) setTextColor(color)
        }
    }

    private companion object {
        const val ASKED = "asked_for_microphone"
    }
}
