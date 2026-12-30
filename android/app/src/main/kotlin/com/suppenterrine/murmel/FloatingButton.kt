package com.suppenterrine.murmel

import android.Manifest
import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.InputMethod
import android.annotation.SuppressLint
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.PixelFormat
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.inputmethod.EditorInfo
import android.widget.ImageButton
import android.widget.Toast
import kotlin.math.hypot

/**
 * Der schwebende Knopf: erscheint, sobald ein Textfeld aktiv ist, und schreibt
 * das Diktat direkt hinein. Die gewohnte Tastatur bleibt dabei offen.
 *
 * Ein Bedienungshilfe-Dienst, weil nur der über fremden Apps in ein Textfeld
 * schreiben darf. Er fordert bewusst weder Bildschirminhalte noch Ereignisse an
 * (siehe xml/floating_button.xml) und erfährt nur, welches Feld gerade aktiv ist.
 */
class FloatingButton : AccessibilityService() {
    private enum class Phase { IDLE, RECORDING, TRANSCRIBING }

    private data class Field(val app: String?, val id: Int)

    private val main = Handler(Looper.getMainLooper())
    private val prefs by lazy { getSharedPreferences("floating_button", MODE_PRIVATE) }
    private val windows by lazy { getSystemService(WindowManager::class.java) }

    private var phase = Phase.IDLE
    private var dictation: Dictation? = null
    private var field: Field? = null

    /** Das Feld, das beim Beenden der Aufnahme aktiv war. Dorthin gehört der Text. */
    private var target: Field? = null

    /** Fertiger Text, dessen Feld verschwunden ist. Wartet auf ein Antippen. */
    private var held: String? = null

    /** Nur beim Live-Mitschreiben: das Feld, in das gerade geschrieben wird. */
    private var live: LiveText? = null
    private var liveField: Field? = null

    private var settings = Settings()

    // Als Feld, weil SharedPreferences Zuhörer nur schwach festhält.
    private val settingsChanged = SharedPreferences.OnSharedPreferenceChangeListener { _, _ ->
        settings = Settings.load(this)
        hide.run()
        render()
    }

    private var root: View? = null
    private var marble = MarbleDrawable()
    private val position = WindowManager.LayoutParams(
        WindowManager.LayoutParams.WRAP_CONTENT,
        WindowManager.LayoutParams.WRAP_CONTENT,
        WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
        PixelFormat.TRANSLUCENT,
    ).apply { gravity = Gravity.TOP or Gravity.START }

    private val hide = Runnable {
        root?.let(windows::removeView)
        root = null
    }

    private val screenOff = object : BroadcastReceiver() {
        // Bei ausgeschaltetem Bildschirm wird nicht weiter zugehört.
        override fun onReceive(context: Context, intent: Intent) {
            if (phase == Phase.RECORDING) stop()
        }
    }

    override fun onServiceConnected() {
        settings = Settings.load(this)
        Settings.prefs(this).registerOnSharedPreferenceChangeListener(settingsChanged)
        registerReceiver(screenOff, IntentFilter(Intent.ACTION_SCREEN_OFF))
    }

    override fun onDestroy() {
        dictation?.cancel()
        Settings.prefs(this).unregisterOnSharedPreferenceChangeListener(settingsChanged)
        main.removeCallbacksAndMessages(null)
        hide.run()
        runCatching { unregisterReceiver(screenOff) }
        super.onDestroy()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) = Unit

    override fun onInterrupt() = Unit

    override fun onCreateInputMethod(): InputMethod = object : InputMethod(this) {
        override fun onStartInput(attribute: EditorInfo, restarting: Boolean) {
            field = attribute.takeIf { isDictatable(it.inputType) }
                ?.let { Field(it.packageName, it.fieldId) }
            render()
        }

        override fun onFinishInput() {
            field = null
            render()
        }
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        // Neu aufbauen: Bildschirmmaße und helle/dunkle Farben können sich geändert haben.
        hide.run()
        render()
    }

    private fun onTap() {
        when (phase) {
            Phase.RECORDING -> stop()
            Phase.TRANSCRIBING -> Unit
            Phase.IDLE -> {
                val waiting = held
                when {
                    waiting != null -> if (insert(waiting)) held = null else toast(R.string.held_button)
                    isSetUp() -> start()
                    else -> startActivity(
                        Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                    )
                }
                render()
            }
        }
    }

    private fun start() {
        phase = Phase.RECORDING
        SpeechEngine.warmUp(this)
        live = LiveText().takeIf { settings.live && ModelStore.active(this)?.live == true }
        liveField = field
        dictation = Dictation(applicationContext, ::showLevel, ::onPartial, ::onDone).also { it.start() }
    }

    private fun stop() {
        target = field
        dictation?.stop()
        phase = Phase.TRANSCRIBING
        render()
    }

    private fun discard() {
        dictation?.cancel()
        dictation = null
        live?.let { if (field == liveField) replace(it.written, "") }
        live = null
        held = null
        phase = Phase.IDLE
        render()
    }

    /** Beim Verlassen des Feldes schreibt Murmel nicht weiter mit; der Rest folgt am Ende. */
    private fun onPartial(text: String) {
        val live = live ?: return
        if (field == null || field != liveField) return
        val first = live.written.isEmpty()
        val edit = live.advance(text)
        if (edit.insert.isEmpty()) return
        if (first) insert(edit.insert) else connection()?.commitText(edit.insert, 1, null)
    }

    private fun onDone(result: Result<String>) {
        val live = live
        this.live = null
        dictation = null
        phase = Phase.IDLE
        result.onSuccess { text ->
            when {
                text.isEmpty() -> toast(R.string.nothing_heard)
                live != null && live.written.isNotEmpty() -> finishLive(live, text)
                // Inzwischen ein anderes Feld: nicht in den falschen Chat schreiben.
                target == null || target != field || !insert(text) -> {
                    held = text
                    toast(R.string.held_button)
                }
            }
        }.onFailure {
            toast(
                if (it is Dictation.MicrophoneException) R.string.mic_failed
                else R.string.engine_failed,
            )
        }
        render()
    }

    private fun finishLive(live: LiveText, text: String) {
        val before = live.written
        val edit = live.finish(text)
        if (field != null && field == liveField) {
            replace(before.takeLast(edit.delete), edit.insert)
        } else if (edit.insert.isNotBlank()) {
            // Der Anfang steht schon im alten Feld, es fehlt nur der Rest.
            held = edit.insert.trim()
            toast(R.string.held_button)
        }
    }

    /** Ersetzt [old] direkt vor dem Cursor, aber nur, wenn es dort wirklich noch steht. */
    private fun replace(old: String, new: String) {
        val connection = connection() ?: return
        if (old.isNotEmpty()) {
            val before = connection.getSurroundingText(old.length, 0, 0)
                ?.let { it.text.subSequence(0, it.selectionStart.coerceIn(0, it.text.length)) }
            if (before == null || !before.endsWith(old)) return
            connection.deleteSurroundingText(old.length, 0)
        }
        if (new.isNotEmpty()) connection.commitText(new, 1, null)
    }

    private fun connection() = if (field == null) null else inputMethod?.currentInputConnection

    private fun insert(text: String): Boolean {
        val connection = connection() ?: return false
        val before = connection.getSurroundingText(1, 0, 0)
            ?.let { it.text.subSequence(0, it.selectionStart.coerceIn(0, it.text.length)) }
        connection.commitText(spacedAfter(before, text), 1, null)
        return true
    }

    private fun isSetUp() = ModelStore.active(this) != null &&
        checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

    private fun toast(message: Int) = Toast.makeText(this, message, Toast.LENGTH_SHORT).show()

    private fun showLevel(level: Float) {
        if (phase != Phase.RECORDING) return
        marble.level = level * 8f
        val scale = 1f + (level * 3f).coerceAtMost(0.25f)
        root?.findViewById<View>(R.id.floating_level)
            ?.animate()?.scaleX(scale)?.scaleY(scale)?.setDuration(220)?.start()
    }

    private fun render() {
        main.removeCallbacks(hide)
        if (field == null && phase == Phase.IDLE && held == null) {
            // Beim Wechsel zwischen zwei Feldern soll der Knopf nicht flackern.
            main.postDelayed(hide, 300)
            return
        }
        val view = root ?: attach()
        val recording = phase == Phase.RECORDING
        view.keepScreenOn = recording
        val waiting = phase == Phase.IDLE && held != null
        val accent = ColorStateList.valueOf(settings.accent.color(this))
        marble.listening = recording
        // Ist der Text schneller fertig als die Runde, läuft sie trotzdem zu Ende.
        marble.working = phase == Phase.TRANSCRIBING
        marble.bandVisible = !waiting
        marble.bandColor =
            if (phase != Phase.IDLE || settings.colorfulButton) settings.accent.light
            else getColor(R.color.marble_band)
        view.findViewById<ImageButton>(R.id.floating_mic).apply {
            setImageResource(if (waiting) R.drawable.ic_insert else 0)
            contentDescription = getString(
                when {
                    recording -> R.string.stop_dictation
                    phase == Phase.TRANSCRIBING -> R.string.transcribing
                    held != null -> R.string.insert_last
                    else -> R.string.start_dictation
                },
            )
        }
        view.findViewById<View>(R.id.floating_level).apply {
            backgroundTintList = accent
            visibility = if (recording) View.VISIBLE else View.INVISIBLE
        }
        view.findViewById<View>(R.id.floating_cancel).visibility =
            if (phase == Phase.IDLE && held == null) View.GONE else View.VISIBLE
    }

    @SuppressLint("InflateParams")
    private fun attach(): View {
        // Als Dienst ohne eigenes Theme sonst mit den Farben des Systems.
        val themed = android.view.ContextThemeWrapper(this, R.style.Theme_Murmel)
        val view = LayoutInflater.from(themed).inflate(R.layout.floating_button, null)
        val button = view.findViewById<View>(R.id.floating_mic)
        marble = MarbleDrawable(getColor(R.color.marble_band))
        button.background = marble
        button.setOnClickListener {
            if (settings.vibrate) it.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
            onTap()
        }
        makeDraggable(button)
        val size = (settings.buttonSize.dp * resources.displayMetrics.density).toInt()
        for (part in listOf(button, view.findViewById(R.id.floating_level))) {
            part.layoutParams = part.layoutParams.apply { width = size; height = size }
        }
        (button.parent as View).let {
            it.layoutParams = it.layoutParams.apply { width = size * 4 / 3; height = size * 4 / 3 }
        }
        button.setPadding(size / 4, size / 4, size / 4, size / 4)
        view.findViewById<View>(R.id.floating_cancel).setOnClickListener { discard() }
        view.measure(View.MeasureSpec.UNSPECIFIED, View.MeasureSpec.UNSPECIFIED)
        val screen = windows.currentWindowMetrics.bounds
        position.x = if (prefs.getBoolean(LEFT, false)) 0 else screen.width() - view.measuredWidth
        position.y = (screen.height() * prefs.getFloat(HEIGHT, 0.4f)).toInt()
        windows.addView(view, position)
        root = view
        return view
    }

    @SuppressLint("ClickableViewAccessibility") // Antippen bleibt ein normaler Klick.
    private fun makeDraggable(button: View) {
        val slop = ViewConfiguration.get(this).scaledTouchSlop
        var startX = 0f
        var startY = 0f
        var fromX = 0
        var fromY = 0
        var dragging = false
        button.setOnTouchListener { _, event ->
            val view = root ?: return@setOnTouchListener false
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    startX = event.rawX
                    startY = event.rawY
                    fromX = position.x
                    fromY = position.y
                    dragging = false
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = event.rawX - startX
                    val dy = event.rawY - startY
                    if (!dragging && hypot(dx, dy) > slop) {
                        dragging = true
                        button.isPressed = false
                    }
                    if (dragging) {
                        position.x = fromX + dx.toInt()
                        position.y = fromY + dy.toInt()
                        windows.updateViewLayout(view, position)
                    }
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> if (dragging) dock(view)
            }
            dragging
        }
    }

    /** Rastet am näheren Rand ein und merkt sich die Stelle. */
    private fun dock(view: View) {
        val screen = windows.currentWindowMetrics.bounds
        val left = position.x + view.width / 2 < screen.width() / 2
        position.x = if (left) 0 else screen.width() - view.width
        position.y = position.y.coerceIn(0, screen.height() - view.height)
        windows.updateViewLayout(view, position)
        prefs.edit()
            .putBoolean(LEFT, left)
            .putFloat(HEIGHT, position.y.toFloat() / screen.height())
            .apply()
    }

    private companion object {
        const val LEFT = "left"
        const val HEIGHT = "height"
    }
}
