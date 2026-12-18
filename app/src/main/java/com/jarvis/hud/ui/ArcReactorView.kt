package com.jarvis.hud.ui

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.util.AttributeSet
import android.view.View
import android.view.animation.LinearInterpolator
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

class ArcReactorView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    enum class State {
        STANDBY, LISTENING, PROCESSING, SPEAKING
    }

    var state: State = State.STANDBY
        set(value) {
            field = value
            invalidate()
        }

    /** Normalized audio RMS level in [0f, 1f] used during LISTENING state. */
    var audioLevel: Float = 0f
        set(value) {
            field = value.coerceIn(0f, 1f)
            invalidate()
        }

    private var phase = 0f
    private var lastFrameMs = 0L

    private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val tickPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val corePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val arcRect = RectF()

    private val animator = ValueAnimator.ofFloat(0f, 1f).apply {
        duration = 1000L
        repeatCount = ValueAnimator.INFINITE
        interpolator = LinearInterpolator()
        addUpdateListener {
            val now = System.currentTimeMillis()
            val dt = if (lastFrameMs == 0L) 0.016f else ((now - lastFrameMs).coerceAtMost(50L) / 1000f)
            lastFrameMs = now
            val speed = when (state) {
                State.STANDBY -> 1.0f
                State.LISTENING -> 2.1f
                State.PROCESSING -> 3.8f
                State.SPEAKING -> 2.6f
            }
            phase += dt * speed
            invalidate()
        }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        lastFrameMs = System.currentTimeMillis()
        if (!animator.isRunning) animator.start()
    }

    override fun onDetachedFromWindow() {
        animator.cancel()
        super.onDetachedFromWindow()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val cx = width / 2f
        val cy = height / 2f
        val maxR = min(width, height) / 2f * 0.92f
        if (maxR <= 0f) return

        val accent = when (state) {
            State.STANDBY -> Color.parseColor("#00E5FF")
            State.LISTENING -> Color.parseColor("#00F5D4")
            State.PROCESSING -> Color.parseColor("#FFB300")
            State.SPEAKING -> Color.parseColor("#40C4FF")
        }

        val pulseBase = (sin(phase * 2.4).toFloat() + 1f) * 0.5f
        val dynamicBoost = when (state) {
            State.LISTENING -> audioLevel * 0.35f + pulseBase * 0.12f
            State.SPEAKING -> (sin(phase * 6.5).toFloat() + 1f) * 0.14f
            State.PROCESSING -> pulseBase * 0.16f
            State.STANDBY -> pulseBase * 0.08f
        }

        // Ambient radial glow behind the reactor
        val glowRadius = maxR * (0.92f + dynamicBoost * 0.25f)
        corePaint.shader = RadialGradient(
            cx, cy, glowRadius,
            intArrayOf(withAlpha(accent, 95), withAlpha(accent, 25), Color.TRANSPARENT),
            floatArrayOf(0f, 0.55f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawCircle(cx, cy, glowRadius, corePaint)
        corePaint.shader = null

        // Outer static crosshair ticks (36 ticks)
        val tickOuter = maxR * 0.98f
        val tickInnerShort = maxR * 0.91f
        val tickInnerLong = maxR * 0.86f
        for (i in 0 until 36) {
            val angle = Math.toRadians((i * 10.0))
            val isMajor = i % 3 == 0
            tickPaint.color = withAlpha(accent, if (isMajor) 190 else 75)
            tickPaint.strokeWidth = if (isMajor) 3f else 1.6f
            val rIn = if (isMajor) tickInnerLong else tickInnerShort
            canvas.drawLine(
                cx + (rIn * cos(angle)).toFloat(),
                cy + (rIn * sin(angle)).toFloat(),
                cx + (tickOuter * cos(angle)).toFloat(),
                cy + (tickOuter * sin(angle)).toFloat(),
                tickPaint
            )
        }

        // Outer rotating segmented HUD ring
        val r1 = maxR * 0.80f
        arcRect.set(cx - r1, cy - r1, cx + r1, cy + r1)
        ringPaint.color = withAlpha(accent, 220)
        ringPaint.strokeWidth = maxR * 0.032f
        val deg1 = (phase * 36f) % 360f
        for (i in 0 until 4) {
            canvas.drawArc(arcRect, deg1 + i * 90f, 52f, false, ringPaint)
        }

        // Counter-rotating dashed coil ring
        val r2 = maxR * 0.67f
        arcRect.set(cx - r2, cy - r2, cx + r2, cy + r2)
        ringPaint.color = withAlpha(accent, 150)
        ringPaint.strokeWidth = maxR * 0.06f
        val deg2 = (-phase * 48f) % 360f
        for (i in 0 until 10) {
            canvas.drawArc(arcRect, deg2 + i * 36f, 18f, false, ringPaint)
        }

        // Inner thin precision ring
        val r3 = maxR * 0.51f
        arcRect.set(cx - r3, cy - r3, cx + r3, cy + r3)
        ringPaint.color = withAlpha(accent, 210)
        ringPaint.strokeWidth = maxR * 0.02f
        canvas.drawCircle(cx, cy, r3, ringPaint)

        // Bright scanning arc
        ringPaint.color = Color.WHITE
        ringPaint.strokeWidth = maxR * 0.028f
        canvas.drawArc(arcRect, (phase * 110f) % 360f, 40f, false, ringPaint)

        // Glowing central energy core
        val coreR = maxR * (0.31f + dynamicBoost * 0.14f)
        corePaint.shader = RadialGradient(
            cx, cy, coreR,
            intArrayOf(Color.WHITE, withAlpha(accent, 235), withAlpha(accent, 50)),
            floatArrayOf(0f, 0.58f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawCircle(cx, cy, coreR, corePaint)
        corePaint.shader = null
    }

    private fun withAlpha(color: Int, alpha: Int): Int {
        return Color.argb(alpha.coerceIn(0, 255), Color.red(color), Color.green(color), Color.blue(color))
    }
}
