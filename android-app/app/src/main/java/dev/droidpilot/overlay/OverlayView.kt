package dev.droidpilot.overlay

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.*
import android.os.SystemClock
import android.view.View
import android.view.animation.DecelerateInterpolator
import kotlin.math.max
import kotlin.math.min

enum class GlowTheme(val label: String, val colors: IntArray, val accent: Int) {
    GEMINI(
        "Gemini",
        intArrayOf(0xFF4285F4.toInt(), 0xFF9B72CB.toInt(), 0xFFD96570.toInt(), 0xFF00E5FF.toInt(), 0xFF4285F4.toInt()),
        0xFF60A5FA.toInt()
    ),
    AURORA(
        "Aurora",
        intArrayOf(0xFF00F5D4.toInt(), 0xFF00BBF9.toInt(), 0xFF9B5DE5.toInt(), 0xFFF15BB5.toInt(), 0xFF00F5D4.toInt()),
        0xFF00F5D4.toInt()
    ),
    EMERALD(
        "Emerald",
        intArrayOf(0xFF00FF87.toInt(), 0xFF00D4FF.toInt(), 0xFF10B981.toInt(), 0xFF34D399.toInt(), 0xFF00FF87.toInt()),
        0xFF10B981.toInt()
    )
}

class OverlayView(context: Context) : View(context) {

    var theme: GlowTheme = GlowTheme.GEMINI
        set(value) {
            field = value
            rebuildShaders()
            invalidate()
        }
    var enableGlow: Boolean = true
    var enableCursor: Boolean = true
    var enablePill: Boolean = true

    private var glowAlpha = 0f
    private var targetGlowAlpha = 0f
    private var cursorAlpha = 0f
    private var targetCursorAlpha = 0f

    private var curX = -1f
    private var curY = -1f
    private var statusText = ""

    private var swipeStartX = 0f
    private var swipeStartY = 0f
    private var swipeTrailAlpha = 0f

    private data class Ripple(val x: Float, val y: Float, val startMs: Long)
    private val ripples = mutableListOf<Ripple>()

    private var cursorAnimator: ValueAnimator? = null
    private var glowAngle = 0f
    private var lastFrameMs = SystemClock.uptimeMillis()
    private val dp = resources.displayMetrics.density

    private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val glowShaderMatrix = Matrix()
    private var sweepShader: SweepGradient? = null

    private val ripplePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val trailPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val cursorFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.WHITE
    }
    private val cursorStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2.2f * dp
        strokeJoin = Paint.Join.ROUND
    }
    private val pillBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = 0xD910131C.toInt()
    }
    private val pillBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1.5f * dp
    }
    private val pillTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textSize = 13f * dp
        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
    }

    private val rect = RectF()
    private val cursorPath = Path()
    private val hideRunnable = Runnable { hideAll() }

    init {
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
        isClickable = false
        isFocusable = false
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        rebuildShaders()
    }

    private fun rebuildShaders() {
        if (width <= 0 || height <= 0) return
        sweepShader = SweepGradient(width / 2f, height / 2f, theme.colors, null)
        borderPaint.shader = sweepShader
        pillBorderPaint.shader = LinearGradient(
            0f, 0f, width.toFloat(), 0f, theme.colors, null, Shader.TileMode.CLAMP
        )
    }

    fun showActive(label: String? = null, timeoutMs: Long = 5000L) {
        if (!label.isNullOrBlank()) statusText = label
        targetGlowAlpha = 1f
        scheduleAutoHide(timeoutMs)
        startLoop()
    }

    fun showTap(x: Float, y: Float, label: String? = null, timeoutMs: Long = 5000L) {
        if (!label.isNullOrBlank()) statusText = label
        targetGlowAlpha = 1f
        targetCursorAlpha = 1f
        scheduleAutoHide(timeoutMs)

        if (curX < 0f || curY < 0f) {
            curX = width / 2f
            curY = height / 2f
        }
        animateCursorTo(curX, curY, x, y, 160L) {
            ripples.add(Ripple(x, y, SystemClock.uptimeMillis()))
            startLoop()
        }
        startLoop()
    }

    fun showSwipe(x1: Float, y1: Float, x2: Float, y2: Float, durationMs: Long = 320L, label: String? = null) {
        if (!label.isNullOrBlank()) statusText = label
        targetGlowAlpha = 1f
        targetCursorAlpha = 1f
        scheduleAutoHide(5000L)

        swipeStartX = x1
        swipeStartY = y1
        swipeTrailAlpha = 1f
        curX = x1
        curY = y1
        ripples.add(Ripple(x1, y1, SystemClock.uptimeMillis()))
        animateCursorTo(x1, y1, x2, y2, durationMs.coerceIn(120L, 2000L), null)
        startLoop()
    }

    fun hideAll() {
        removeCallbacks(hideRunnable)
        targetGlowAlpha = 0f
        targetCursorAlpha = 0f
        startLoop()
    }

    private fun scheduleAutoHide(timeoutMs: Long) {
        removeCallbacks(hideRunnable)
        if (timeoutMs > 0) postDelayed(hideRunnable, timeoutMs)
    }

    private fun animateCursorTo(sx: Float, sy: Float, ex: Float, ey: Float, duration: Long, onEnd: (() -> Unit)?) {
        cursorAnimator?.cancel()
        var fired = false
        cursorAnimator = ValueAnimator.ofFloat(0f, 1f).apply {
            this.duration = duration
            interpolator = DecelerateInterpolator()
            addUpdateListener { anim ->
                val t = anim.animatedValue as Float
                curX = sx + (ex - sx) * t
                curY = sy + (ey - sy) * t
                if (t >= 0.99f && !fired) {
                    fired = true
                    onEnd?.invoke()
                }
                postInvalidateOnAnimation()
            }
            start()
        }
    }

    private fun startLoop() {
        if (visibility != VISIBLE) visibility = VISIBLE
        lastFrameMs = SystemClock.uptimeMillis()
        postInvalidateOnAnimation()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val now = SystemClock.uptimeMillis()
        val dt = ((now - lastFrameMs).coerceIn(1L, 64L)) / 1000f
        lastFrameMs = now

        // Smooth alpha transitions
        glowAlpha = approach(glowAlpha, targetGlowAlpha, dt * if (targetGlowAlpha > glowAlpha) 5.5f else 2.4f)
        cursorAlpha = approach(cursorAlpha, targetCursorAlpha, dt * if (targetCursorAlpha > cursorAlpha) 7f else 2.2f)
        if (swipeTrailAlpha > 0f && (cursorAnimator?.isRunning != true)) {
            swipeTrailAlpha = max(0f, swipeTrailAlpha - dt * 2.2f)
        }
        glowAngle = (glowAngle + dt * 95f) % 360f

        if (enableGlow && glowAlpha > 0.005f) drawEdgeGlow(canvas)
        if (enableCursor) {
            if (swipeTrailAlpha > 0.01f) drawSwipeTrail(canvas)
            drawRipples(canvas, now)
            if (cursorAlpha > 0.01f && curX >= 0f && curY >= 0f) drawCursor(canvas)
        }
        if (enablePill && glowAlpha > 0.02f && statusText.isNotBlank()) drawStatusPill(canvas)

        val stillAnimating =
            glowAlpha > 0.005f || targetGlowAlpha > 0f ||
            cursorAlpha > 0.005f || targetCursorAlpha > 0f ||
            swipeTrailAlpha > 0.005f || ripples.isNotEmpty()

        if (stillAnimating) {
            postInvalidateOnAnimation()
        } else {
            visibility = INVISIBLE
        }
    }

    private fun drawEdgeGlow(canvas: Canvas) {
        val shader = sweepShader ?: return
        glowShaderMatrix.setRotate(glowAngle, width / 2f, height / 2f)
        shader.setLocalMatrix(glowShaderMatrix)

        // Multi-pass GPU-friendly soft bloom along screen edge
        val layers = arrayOf(
            Pair(26f * dp, 0.10f),
            Pair(16f * dp, 0.22f),
            Pair(9f * dp, 0.45f),
            Pair(3.5f * dp, 0.92f)
        )
        val radius = 24f * dp
        for ((stroke, baseAlpha) in layers) {
            val inset = stroke / 2f
            rect.set(inset, inset, width - inset, height - inset)
            borderPaint.strokeWidth = stroke
            borderPaint.alpha = (glowAlpha * baseAlpha * 255).toInt().coerceIn(0, 255)
            canvas.drawRoundRect(rect, radius, radius, borderPaint)
        }
    }

    private fun drawSwipeTrail(canvas: Canvas) {
        trailPaint.shader = LinearGradient(
            swipeStartX, swipeStartY, curX, curY,
            Color.TRANSPARENT, theme.accent, Shader.TileMode.CLAMP
        )
        trailPaint.strokeWidth = 6f * dp
        trailPaint.alpha = (swipeTrailAlpha * 210).toInt().coerceIn(0, 255)
        canvas.drawLine(swipeStartX, swipeStartY, curX, curY, trailPaint)
    }

    private fun drawRipples(canvas: Canvas, now: Long) {
        val iter = ripples.iterator()
        while (iter.hasNext()) {
            val r = iter.next()
            val p = (now - r.startMs) / 520f
            if (p >= 1f) {
                iter.remove()
                continue
            }
            val ease = 1f - (1f - p) * (1f - p)
            val rad = (10f + 42f * ease) * dp
            val alpha = ((1f - p) * 235).toInt().coerceIn(0, 255)

            ripplePaint.color = theme.accent
            ripplePaint.strokeWidth = (3.5f * (1f - p * 0.5f)) * dp
            ripplePaint.alpha = alpha
            canvas.drawCircle(r.x, r.y, rad, ripplePaint)

            dotPaint.color = Color.WHITE
            dotPaint.alpha = ((1f - p) * 140).toInt().coerceIn(0, 255)
            canvas.drawCircle(r.x, r.y, (10f * (1f - p * 0.6f)) * dp, dotPaint)
        }
    }

    private fun drawCursor(canvas: Canvas) {
        val a = (cursorAlpha * 255).toInt().coerceIn(0, 255)

        // Glowing halo behind pointer tip
        dotPaint.color = theme.accent
        dotPaint.alpha = (cursorAlpha * 95).toInt()
        canvas.drawCircle(curX, curY, 16f * dp, dotPaint)
        dotPaint.alpha = (cursorAlpha * 180).toInt()
        canvas.drawCircle(curX, curY, 7f * dp, dotPaint)

        // Crisp vector pointer arrow
        cursorPath.reset()
        cursorPath.moveTo(curX, curY)
        cursorPath.lineTo(curX, curY + 24f * dp)
        cursorPath.lineTo(curX + 6.5f * dp, curY + 18.5f * dp)
        cursorPath.lineTo(curX + 11f * dp, curY + 28f * dp)
        cursorPath.lineTo(curX + 14.5f * dp, curY + 26.2f * dp)
        cursorPath.lineTo(curX + 10f * dp, curY + 17f * dp)
        cursorPath.lineTo(curX + 18f * dp, curY + 16.5f * dp)
        cursorPath.close()

        cursorFillPaint.alpha = a
        cursorStrokePaint.color = theme.accent
        cursorStrokePaint.alpha = a
        canvas.drawPath(cursorPath, cursorFillPaint)
        canvas.drawPath(cursorPath, cursorStrokePaint)
    }

    private fun drawStatusPill(canvas: Canvas) {
        val display = "✦  DroidPilot · $statusText"
        val textW = pillTextPaint.measureText(display)
        val padH = 16f * dp
        val pillH = 34f * dp
        val pillW = min(width - 48f * dp, textW + padH * 2)
        val left = (width - pillW) / 2f
        val top = 38f * dp

        rect.set(left, top, left + pillW, top + pillH)
        pillBgPaint.alpha = (glowAlpha * 218).toInt().coerceIn(0, 255)
        pillBorderPaint.alpha = (glowAlpha * 235).toInt().coerceIn(0, 255)
        pillTextPaint.alpha = (glowAlpha * 255).toInt().coerceIn(0, 255)

        canvas.drawRoundRect(rect, pillH / 2f, pillH / 2f, pillBgPaint)
        canvas.drawRoundRect(rect, pillH / 2f, pillH / 2f, pillBorderPaint)

        val fm = pillTextPaint.fontMetrics
        val textY = top + (pillH - fm.ascent - fm.descent) / 2f
        canvas.drawText(display, left + padH, textY, pillTextPaint)
    }

    private fun approach(cur: Float, target: Float, step: Float): Float =
        if (cur < target) min(target, cur + step) else max(target, cur - step)
}
