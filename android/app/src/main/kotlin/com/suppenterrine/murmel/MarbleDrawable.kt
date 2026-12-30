package com.suppenterrine.murmel

import android.animation.ValueAnimator
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.Outline
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.Shader
import android.graphics.drawable.Drawable
import android.os.SystemClock
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.pow
import kotlin.math.sin

/**
 * Die Murmel aus dem Logo, deren Band sich bewegen kann. Das Band liegt auf einer
 * gedachten Kugel: Sein Verlauf hängt vom Längengrad ab, gezeichnet wird die
 * vordere Hälfte. In Ruhe ergibt das genau das Logo.
 */
class MarbleDrawable(bandColor: Int = INK) : Drawable() {
    /** Das Band schlägt Wellen, umso höher, je lauter [level] ist. */
    var listening = false
        set(value) { field = value; if (!value) level = 0f; invalidateSelf() }

    /** Lautstärke von 0 bis 1. */
    var level = 0f
        set(value) { field = value.coerceIn(0f, 1f) }

    /** Die Wellen laufen um die Kugel, mit kurzer Pause nach jeder Runde. */
    var working = false
        set(value) {
            if (value && !field) spin()
            field = value
            invalidateSelf()
        }

    var bandColor = bandColor
        set(value) { field = value; invalidateSelf() }

    /** Ohne Band ist Platz für ein Symbol auf der Kugel. */
    var bandVisible = true
        set(value) { field = value; invalidateSelf() }

    // Geglättete Ist-Werte, die den Vorgaben oben weich folgen.
    private var waves = 0f
    private var loudness = 0f
    private var visibility = 1f
    private val shownColor = FloatArray(3).also { split(bandColor, it) }
    private val wantedColor = shownColor.copyOf()

    private var wavePhase = 0f

    /** Sekunden seit Beginn der Runde, negativ während der Pause, null ohne Runde. */
    private var turn: Float? = null
    private var lastFrame = 0L

    private val ball = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = RadialGradient(
            47f, 41f, 81f,
            intArrayOf(Color.WHITE, 0xFFFAF8F3.toInt(), 0xFFDDD7C8.toInt(), 0xFFB9B1A0.toInt()),
            floatArrayOf(0f, 0.42f, 0.78f, 1f),
            Shader.TileMode.CLAMP,
        )
    }
    private val gloss = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = RadialGradient(
            44f, 40f, 17f, 0xF2FFFFFF.toInt(), 0x00FFFFFF, Shader.TileMode.CLAMP,
        )
    }
    private val rim = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = RadialGradient(
            CENTER, CENTER, RADIUS,
            intArrayOf(0x00141410, 0x00141410, 0x4D141410),
            floatArrayOf(0f, 0.82f, 1f),
            Shader.TileMode.CLAMP,
        )
    }
    private val band = Paint(Paint.ANTI_ALIAS_FLAG)
    private val path = Path()

    /** Eine einzelne Runde. Läuft schon eine, bleibt es dabei. */
    fun spin() {
        if (turn.let { it == null || it < 0f }) turn = 0f
        invalidateSelf()
    }

    override fun draw(canvas: Canvas) {
        val moving = advance()
        canvas.save()
        canvas.translate(bounds.left.toFloat(), bounds.top.toFloat())
        val scale = bounds.width() / (2 * RADIUS)
        canvas.scale(scale, scale)
        canvas.translate(RADIUS - CENTER, RADIUS - CENTER)
        canvas.drawCircle(CENTER, CENTER, RADIUS, ball)
        if (visibility > 0.01f) {
            band.color = Color.argb(visibility, shownColor[0], shownColor[1], shownColor[2])
            tracePath()
            canvas.drawPath(path, band)
        }
        canvas.drawOval(25f, 27f, 63f, 53f, gloss)
        canvas.drawCircle(CENTER, CENTER, RADIUS, rim)
        canvas.restore()
        if (moving) invalidateSelf() else lastFrame = 0L
    }

    /** Rechnet bis zum jetzigen Bild weiter. Liefert false, sobald alles ruht. */
    private fun advance(): Boolean {
        // Eine begonnene Runde behält ihre Farbe bis zum Schluss.
        if (listening || turn.let { it == null || it < 0f }) split(bandColor, wantedColor)
        val now = SystemClock.uptimeMillis()
        // Nach einer Ruhephase nicht springen, sondern dort weitermachen.
        val dt = if (lastFrame == 0L) 0.016f else ((now - lastFrame) / 1000f).coerceAtMost(0.05f)
        lastFrame = now
        val animated = ValueAnimator.areAnimatorsEnabled()

        waves = follow(waves, if (listening && animated) 1f else 0f, dt, 0.16f)
        loudness = follow(loudness, level, dt, if (level > loudness) 0.06f else 0.22f)
        visibility = follow(visibility, if (bandVisible) 1f else 0f, dt, 0.09f)
        for (i in shownColor.indices) {
            shownColor[i] = follow(shownColor[i], wantedColor[i], dt, 0.12f)
        }
        wavePhase = (wavePhase + dt * (5f + 4f * loudness)) % (2 * PI.toFloat())

        turn = when {
            !animated -> null
            else -> turn?.plus(dt)?.let {
                if (it < TURN) it else if (working) -PAUSE else null
            }
        }
        return turn != null || waves > 0f || visibility != (if (bandVisible) 1f else 0f) ||
            !shownColor.contentEquals(wantedColor)
    }

    private fun tracePath() {
        val progress = ((turn ?: 0f) / TURN).coerceIn(0f, 1f)
        val angle = 2 * PI.toFloat() * ease(progress)
        val swell = sin(PI.toFloat() * progress)
        path.rewind()
        for (i in 0..STEPS) edge(i, 1f, angle, swell)
        for (i in STEPS downTo 0) edge(i, -1f, angle, swell)
        path.close()
    }

    private fun edge(step: Int, side: Float, angle: Float, swell: Float) {
        val longitude = PI.toFloat() * (step.toFloat() / STEPS - 0.5f)
        val turned = longitude - angle
        val taper = cos(longitude).pow(2)
        val middle = middle(longitude, angle, swell)
        // Steile Stellen brauchen mehr Höhe, damit das Band überall gleich breit wirkt.
        val slope = (middle(longitude + 0.01f, angle, swell) - middle) / 0.01f
        val halfWidth = HALF_WIDTH * hypot(1f, slope.coerceIn(-1.5f, 1.5f)) *
            ((1f - swell) * taper + swell * (0.45f + 0.55f * abs(cos(turned))))
        val latitude = middle + side * halfWidth
        val along = cos(latitude) * sin(longitude) * RADIUS
        val across = sin(latitude) * RADIUS
        // Das Band liegt diagonal, von unten links nach oben rechts.
        val x = CENTER + DIAGONAL * (along + across)
        val y = CENTER + DIAGONAL * (across - along)
        if (path.isEmpty) path.moveTo(x, y) else path.lineTo(x, y)
    }

    /** Der Breitengrad der Bandmitte. */
    private fun middle(longitude: Float, angle: Float, swell: Float) =
        -CURVE * (1f + 1.4f * swell) * sin(PI.toFloat() * sin(longitude - angle)) -
            waves * (0.06f + 0.2f * loudness) * cos(longitude).pow(2) *
            sin(2 * PI.toFloat() * sin(longitude) - wavePhase)

    override fun getOutline(outline: Outline) = outline.setOval(bounds)

    override fun onBoundsChange(bounds: Rect) = invalidateSelf()

    override fun setAlpha(alpha: Int) = Unit

    override fun setColorFilter(colorFilter: ColorFilter?) = Unit

    @Deprecated("Deprecated in Java")
    override fun getOpacity() = PixelFormat.TRANSLUCENT

    private companion object {
        const val INK = 0xFF141410.toInt()

        // Das Logo ist auf einem Feld von 128 × 128 gezeichnet.
        const val CENTER = 64f
        const val RADIUS = 52f
        const val DIAGONAL = 0.70710678f

        const val CURVE = 0.11f
        const val HALF_WIDTH = 0.072f
        const val STEPS = 64

        const val TURN = 1.1f
        const val PAUSE = 0.3f

        fun ease(p: Float) = if (p < 0.5f) 4 * p * p * p else 1 - (2 - 2 * p).pow(3) / 2

        fun follow(value: Float, target: Float, dt: Float, time: Float): Float {
            val next = target + (value - target) * exp(-dt / time)
            return if (abs(next - target) < 0.002f) target else next
        }

        fun split(color: Int, into: FloatArray) {
            into[0] = Color.red(color) / 255f
            into[1] = Color.green(color) / 255f
            into[2] = Color.blue(color) / 255f
        }
    }
}
