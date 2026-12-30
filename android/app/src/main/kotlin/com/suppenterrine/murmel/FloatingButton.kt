package com.suppenterrine.murmel

import android.Manifest
import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.InputMethod
import android.annotation.SuppressLint
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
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

    private var root: View? = null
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
        registerReceiver(screenOff, IntentFilter(Intent.ACTION_SCREEN_OFF))
    }

    override fun onDestroy() {
        dictation?.cancel()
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
                        Intent(this, SetupActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                    )
                }
                render()
            }
        }
    }

    private fun start() {
        phase = Phase.RECORDING
        SpeechEngine.warmUp(this)
        dictation = Dictation(applicationContext, ::showLevel, ::onDone).also { it.start() }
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
        held = null
        phase = Phase.IDLE
        render()
    }

    private fun onDone(result: Result<String>) {
        dictation = null
        phase = Phase.IDLE
        result.onSuccess { text ->
            when {
                text.isEmpty() -> toast(R.string.nothing_heard)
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

    private fun insert(text: String): Boolean {
        if (field == null) return false
        val connection = inputMethod?.currentInputConnection ?: return false
        val before = connection.getSurroundingText(1, 0, 0)
            ?.let { it.text.subSequence(0, it.selectionStart.coerceIn(0, it.text.length)) }
        connection.commitText(spacedAfter(before, text), 1, null)
        return true
    }

    private fun isSetUp() = ModelStore.isReady(this) &&
        checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

    private fun toast(message: Int) = Toast.makeText(this, message, Toast.LENGTH_SHORT).show()

    private fun showLevel(level: Float) {
        if (phase != Phase.RECORDING) return
        val scale = 1f + (level * 4f).coerceAtMost(0.3f)
        root?.findViewById<View>(R.id.floating_level)
            ?.animate()?.scaleX(scale)?.scaleY(scale)?.setDuration(60)?.start()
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
        view.findViewById<ImageButton>(R.id.floating_mic).apply {
            isActivated = recording || held != null
            alpha = if (phase == Phase.TRANSCRIBING) 0.5f else 1f
            setImageResource(
                when {
                    recording -> R.drawable.ic_stop
                    held != null -> R.drawable.ic_insert
                    else -> R.drawable.ic_mic
                },
            )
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
            isActivated = true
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
        button.setOnClickListener {
            it.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
            onTap()
        }
        makeDraggable(button)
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
