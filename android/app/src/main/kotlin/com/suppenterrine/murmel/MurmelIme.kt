package com.suppenterrine.murmel

import android.Manifest
import android.annotation.SuppressLint
import android.content.Intent
import android.content.pm.PackageManager
import android.inputmethodservice.InputMethodService
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.text.InputType
import android.view.HapticFeedbackConstants
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.WindowInsets
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.ImageButton
import android.widget.TextView

/** Die Mikrofon-Tastatur: tippen, sprechen, tippen, Text steht im Feld. */
class MurmelIme : InputMethodService() {
    private enum class Phase { IDLE, RECORDING, TRANSCRIBING }

    private val main = Handler(Looper.getMainLooper())
    private var phase = Phase.IDLE
    private var dictation: Dictation? = null
    private var startedAt = 0L

    /**
     * Zählt hoch, sobald die Tastatur verschwindet. Stimmt der Wert am Ende eines
     * Diktats nicht mehr, könnte ein anderes Feld (ein anderer Chat) offen sein.
     * Dann wird der Text bereitgehalten statt blind eingefügt.
     */
    private var fieldSession = 0
    private var dictationSession = 0

    /** Nur im Arbeitsspeicher, nie auf der Platte. */
    private var lastText: String? = null
    private var message: Int? = null

    private var root: View? = null

    @SuppressLint("InflateParams")
    override fun onCreateInputView(): View {
        val view = layoutInflater.inflate(R.layout.keyboard, null)
        val padding = view.paddingBottom
        view.setOnApplyWindowInsetsListener { v, insets ->
            val bars = insets.getInsets(WindowInsets.Type.systemBars())
            v.setPadding(v.paddingLeft, v.paddingTop, v.paddingRight, padding + bars.bottom)
            insets
        }
        view.findViewById<View>(R.id.mic).setOnClickListener {
            it.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
            onMic()
        }
        view.findViewById<View>(R.id.cancel).setOnClickListener { cancel() }
        view.findViewById<View>(R.id.insert_last).setOnClickListener {
            message = null
            lastText?.let(::insert)
            render()
        }
        view.findViewById<View>(R.id.switch_keyboard).setOnClickListener {
            if (!switchToPreviousInputMethod()) {
                getSystemService(InputMethodManager::class.java).showInputMethodPicker()
            }
        }
        view.findViewById<View>(R.id.space).setOnClickListener {
            currentInputConnection?.commitText(" ", 1)
        }
        view.findViewById<View>(R.id.enter).setOnClickListener { onEnter() }
        repeatWhileHeld(view.findViewById(R.id.backspace)) {
            sendDownUpKeyEvents(KeyEvent.KEYCODE_DEL)
        }
        root = view
        render()
        return view
    }

    // Im Querformat würde Android sonst das Textfeld der App verdecken.
    override fun onEvaluateFullscreenMode() = false

    override fun onStartInputView(info: EditorInfo?, restarting: Boolean) {
        super.onStartInputView(info, restarting)
        if (ModelStore.isReady(this)) SpeechEngine.warmUp(this)
        render()
    }

    override fun onFinishInputView(finishingInput: Boolean) {
        super.onFinishInputView(finishingInput)
        fieldSession++
        // Unsichtbar wird nicht weiter zugehört; das bisher Gesagte bleibt erhalten.
        if (phase == Phase.RECORDING) stop()
    }

    override fun onDestroy() {
        dictation?.cancel()
        main.removeCallbacksAndMessages(null)
        super.onDestroy()
    }

    private fun onMic() {
        when (phase) {
            Phase.RECORDING -> stop()
            Phase.TRANSCRIBING -> Unit
            Phase.IDLE -> when {
                !isSetUp() -> startActivity(
                    Intent(this, SetupActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                )
                !isPasswordField() -> start()
            }
        }
    }

    private fun start() {
        message = null
        phase = Phase.RECORDING
        startedAt = SystemClock.elapsedRealtime()
        dictationSession = fieldSession
        SpeechEngine.warmUp(this)
        dictation = Dictation(applicationContext, ::showLevel, ::onDone).also { it.start() }
        render()
    }

    private fun stop() {
        dictation?.stop()
        phase = Phase.TRANSCRIBING
        render()
    }

    private fun cancel() {
        dictation?.cancel()
        dictation = null
        phase = Phase.IDLE
        render()
    }

    private fun onDone(result: Result<String>) {
        dictation = null
        phase = Phase.IDLE
        result.onSuccess { text ->
            if (text.isEmpty()) {
                message = R.string.nothing_heard
            } else {
                lastText = text
                val sameField = dictationSession == fieldSession && isInputViewShown
                if (!sameField || !insert(text)) message = R.string.held
            }
        }.onFailure {
            message = if (it is Dictation.MicrophoneException) R.string.mic_failed
            else R.string.engine_failed
        }
        render()
    }

    private fun insert(text: String): Boolean {
        val connection = currentInputConnection ?: return false
        return connection.commitText(spacedAfter(connection.getTextBeforeCursor(1, 0), text), 1)
    }

    private fun onEnter() {
        val info = currentInputEditorInfo ?: return
        val action = info.imeOptions and EditorInfo.IME_MASK_ACTION
        val plainNewline = info.imeOptions and EditorInfo.IME_FLAG_NO_ENTER_ACTION != 0 ||
            action == EditorInfo.IME_ACTION_NONE || action == EditorInfo.IME_ACTION_UNSPECIFIED
        if (plainNewline) {
            sendDownUpKeyEvents(KeyEvent.KEYCODE_ENTER)
        } else {
            currentInputConnection?.performEditorAction(action)
        }
    }

    private fun isSetUp() = ModelStore.isReady(this) &&
        checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

    private fun isPasswordField(): Boolean {
        val type = currentInputEditorInfo?.inputType ?: return false
        val variation = type and InputType.TYPE_MASK_VARIATION
        return when (type and InputType.TYPE_MASK_CLASS) {
            InputType.TYPE_CLASS_TEXT -> variation == InputType.TYPE_TEXT_VARIATION_PASSWORD ||
                variation == InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD ||
                variation == InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD
            InputType.TYPE_CLASS_NUMBER -> variation == InputType.TYPE_NUMBER_VARIATION_PASSWORD
            else -> false
        }
    }

    private fun showLevel(level: Float) {
        if (phase != Phase.RECORDING) return
        val scale = 1f + (level * 6f).coerceAtMost(0.4f)
        root?.findViewById<View>(R.id.level)
            ?.animate()?.scaleX(scale)?.scaleY(scale)?.setDuration(60)?.start()
        renderStatus()
    }

    private fun render() {
        val view = root ?: return
        val recording = phase == Phase.RECORDING
        view.keepScreenOn = phase != Phase.IDLE
        view.findViewById<ImageButton>(R.id.mic).apply {
            isActivated = recording
            isEnabled = phase != Phase.TRANSCRIBING
            alpha = if (isEnabled) 1f else 0.4f
            setImageResource(if (recording) R.drawable.ic_stop else R.drawable.ic_mic)
            contentDescription =
                getString(if (recording) R.string.stop_dictation else R.string.start_dictation)
        }
        view.findViewById<View>(R.id.level).apply {
            isActivated = true
            visibility = if (recording) View.VISIBLE else View.INVISIBLE
        }
        view.findViewById<View>(R.id.cancel).visibility =
            if (phase == Phase.IDLE) View.INVISIBLE else View.VISIBLE
        view.findViewById<View>(R.id.insert_last).visibility =
            if (phase == Phase.IDLE && lastText != null) View.VISIBLE else View.INVISIBLE
        renderStatus()
    }

    private fun renderStatus() {
        val text = when (phase) {
            Phase.RECORDING -> {
                val seconds = (SystemClock.elapsedRealtime() - startedAt) / 1000
                getString(R.string.recording, "%d:%02d".format(seconds / 60, seconds % 60))
            }
            Phase.TRANSCRIBING -> getString(R.string.transcribing)
            Phase.IDLE -> getString(
                when {
                    !isSetUp() -> R.string.setup_needed
                    isPasswordField() -> R.string.password_field
                    else -> message ?: R.string.idle
                },
            )
        }
        root?.findViewById<TextView>(R.id.status)?.let { if (it.text != text) it.text = text }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun repeatWhileHeld(key: View, action: () -> Unit) {
        val repeat = object : Runnable {
            override fun run() {
                action()
                main.postDelayed(this, 50)
            }
        }
        // Der Klick selbst bleibt erhalten, damit TalkBack die Taste bedienen kann.
        key.setOnClickListener { action() }
        key.setOnLongClickListener {
            repeat.run()
            true
        }
        key.setOnTouchListener { _, event ->
            if (event.actionMasked == MotionEvent.ACTION_UP ||
                event.actionMasked == MotionEvent.ACTION_CANCEL
            ) {
                main.removeCallbacks(repeat)
            }
            false
        }
        key.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(v: View) = Unit
            override fun onViewDetachedFromWindow(v: View) = main.removeCallbacks(repeat)
        })
    }
}
