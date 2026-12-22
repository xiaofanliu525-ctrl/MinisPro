package com.openminis.app.skydive

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.util.TypedValue
import android.view.Choreographer
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowInsets
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
import com.minispro.core.skydive.SkyDiveDisplayMode
import com.minispro.core.skydive.SkyDiveState
import kotlin.math.abs
import kotlin.math.sin

/**
 * Liquid Glass Skydive Overlay HUD v2.2:
 * 1. Full-screen passive visual layer (edge glow, gliding AI cursor + trail,
 *    expanding click ripples, magnetic target box). Uses `SHORT_EDGES` cutout
 *    mode so nothing collides with punch-hole cameras or app headers.
 * 2. Compact, draggable & **touchable** floating mini control capsule:
 *    - Shows live state dot + concise Chinese status
 *    - One-tap chips: `暂停 / 继续`, `副屏 / 主屏`, `急停`
 *    - Drags freely anywhere on screen without blocking touches elsewhere.
 */
class SkyDiveOverlayHud(private val context: Context) {

    interface ControlListener {
        fun onTogglePause()
        fun onSwitchDisplayMode()
        fun onStop()
    }

    var controlListener: ControlListener? = null

    private val wm = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private val mainHandler = Handler(Looper.getMainLooper())
    private var hudView: HudCanvasView? = null
    private var controlPill: LinearLayout? = null
    private var controlParams: WindowManager.LayoutParams? = null
    private var statusDotView: View? = null
    private var statusLabelView: TextView? = null
    private var pauseBtnView: TextView? = null
    private var modeBtnView: TextView? = null

    fun canDrawOverlays(): Boolean = Settings.canDrawOverlays(context)

    fun show(initialState: SkyDiveState = SkyDiveState.RUNNING_FAST, mode: SkyDiveDisplayMode = SkyDiveDisplayMode.MAIN_SCREEN, fullAuto: Boolean = false) {
        mainHandler.post {
            if (!canDrawOverlays()) return@post
            val overlayType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            } else {
                @Suppress("DEPRECATION")
                WindowManager.LayoutParams.TYPE_PHONE
            }

            if (mode == SkyDiveDisplayMode.ROOT_VIRTUAL_DISPLAY) {
                hudView?.let { v ->
                    v.stopLoop()
                    runCatching { wm.removeView(v) }
                    hudView = null
                }
            } else if (hudView == null) {
                val params = WindowManager.LayoutParams(
                    WindowManager.LayoutParams.MATCH_PARENT,
                    WindowManager.LayoutParams.MATCH_PARENT,
                    overlayType,
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                        WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                        WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                        WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                    PixelFormat.TRANSLUCENT,
                ).apply {
                    gravity = Gravity.TOP or Gravity.START
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                        layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
                    }
                }
                val view = HudCanvasView(context)
                runCatching {
                    wm.addView(view, params)
                    hudView = view
                    view.startLoop()
                }
            }

            if (controlPill == null) {
                val pill = buildControlPill()
                val topOffset = statusBarHeightPx() + dp(56)
                val params = WindowManager.LayoutParams(
                    WindowManager.LayoutParams.WRAP_CONTENT,
                    WindowManager.LayoutParams.WRAP_CONTENT,
                    overlayType,
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                        WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                    PixelFormat.TRANSLUCENT,
                ).apply {
                    gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
                    x = 0
                    y = topOffset
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                        layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
                    }
                }
                attachDragBehavior(pill, params)
                runCatching {
                    wm.addView(pill, params)
                    controlPill = pill
                    controlParams = params
                }
            }

            updateBanner(initialState, fullAuto, mode)
        }
    }

    fun updateCursor(xPx: Float, yPx: Float, label: String = "", showRipple: Boolean = false) {
        mainHandler.post {
            hudView?.setCursorTarget(xPx, yPx, label, showRipple)
        }
    }

    fun clearHighlightAndCursor() {
        mainHandler.post {
            hudView?.clearVisuals()
        }
    }

    fun updateHighlightBox(left: Float, top: Float, right: Float, bottom: Float) {
        mainHandler.post {
            hudView?.setBoxTarget(RectF(left, top, right, bottom))
        }
    }

    fun updateBanner(
        state: SkyDiveState,
        fullAuto: Boolean,
        mode: SkyDiveDisplayMode = SkyDiveDisplayMode.MAIN_SCREEN,
    ) {
        mainHandler.post {
            hudView?.setStateVisual(state, fullAuto)
            val isPaused = state == SkyDiveState.PAUSED_USER_TOUCH || state == SkyDiveState.PAUSED_SENSITIVE
            val accent = when {
                state == SkyDiveState.PAUSED_SENSITIVE -> Color.parseColor("#F59E0B")
                state == SkyDiveState.PAUSED_USER_TOUCH -> Color.parseColor("#94A3B8")
                fullAuto -> Color.parseColor("#EF4444")
                mode == SkyDiveDisplayMode.ROOT_VIRTUAL_DISPLAY -> Color.parseColor("#818CF8")
                else -> Color.parseColor("#38BDF8")
            }
            val label = when {
                state == SkyDiveState.PAUSED_USER_TOUCH -> "已暂停让权"
                state == SkyDiveState.PAUSED_SENSITIVE -> "安全暂停"
                state == SkyDiveState.RUNNING_SLOW_RECOVERY -> "排障中"
                mode == SkyDiveDisplayMode.ROOT_VIRTUAL_DISPLAY -> "后台副屏"
                fullAuto -> "完全权限·Skydive"
                else -> "Skydive 运行中"
            }
            statusDotView?.background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(accent)
            }
            statusLabelView?.text = label
            pauseBtnView?.text = if (isPaused) "继续" else "暂停"
            modeBtnView?.text = if (mode == SkyDiveDisplayMode.ROOT_VIRTUAL_DISPLAY) "主屏" else "副屏"
            controlPill?.background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(24).toFloat()
                setColor(Color.argb(232, 15, 20, 30))
                setStroke(dp(1), Color.argb(175, Color.red(accent), Color.green(accent), Color.blue(accent)))
            }
        }
    }

    fun hide() {
        mainHandler.post {
            hudView?.let { v ->
                v.stopLoop()
                runCatching { wm.removeView(v) }
                hudView = null
            }
            controlPill?.let { p ->
                runCatching { wm.removeView(p) }
                controlPill = null
                controlParams = null
            }
            statusDotView = null
            statusLabelView = null
            pauseBtnView = null
            modeBtnView = null
        }
    }

    private fun buildControlPill(): LinearLayout {
        val root = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(10), dp(4), dp(7), dp(4))
            elevation = dp(10).toFloat()
        }

        val dot = View(context).apply {
            layoutParams = LinearLayout.LayoutParams(dp(8), dp(8)).apply {
                marginEnd = dp(7)
            }
        }
        statusDotView = dot
        root.addView(dot)

        val label = TextView(context).apply {
            text = "Skydive"
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            paint.isFakeBoldText = true
            maxLines = 1
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            ).apply {
                marginEnd = dp(8)
            }
        }
        statusLabelView = label
        root.addView(label)

        val pauseBtn = makeChip("暂停", Color.argb(46, 255, 255, 255), Color.WHITE) {
            controlListener?.onTogglePause()
        }
        pauseBtnView = pauseBtn
        root.addView(pauseBtn)

        val modeBtn = makeChip("副屏", Color.argb(48, 129, 140, 248), Color.parseColor("#C7D2FE")) {
            controlListener?.onSwitchDisplayMode()
        }
        modeBtnView = modeBtn
        root.addView(modeBtn)

        val stopBtn = makeChip("急停", Color.argb(210, 220, 38, 38), Color.WHITE) {
            controlListener?.onStop()
        }
        root.addView(stopBtn)

        return root
    }

    private fun makeChip(
        title: String,
        bgColor: Int,
        textColor: Int,
        onClick: () -> Unit,
    ): TextView = TextView(context).apply {
        text = title
        setTextColor(textColor)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
        paint.isFakeBoldText = true
        setPadding(dp(9), dp(4), dp(9), dp(4))
        background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(14).toFloat()
            setColor(bgColor)
        }
        layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT,
            LinearLayout.LayoutParams.WRAP_CONTENT,
        ).apply {
            marginStart = dp(5)
        }
        setOnClickListener { onClick() }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun attachDragBehavior(pill: View, params: WindowManager.LayoutParams) {
        var downRawX = 0f
        var downRawY = 0f
        var startX = 0
        var startY = 0
        var dragging = false
        val slop = dp(8)
        pill.setOnTouchListener { _, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downRawX = event.rawX
                    downRawY = event.rawY
                    startX = params.x
                    startY = params.y
                    dragging = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (event.rawX - downRawX).toInt()
                    val dy = (event.rawY - downRawY).toInt()
                    if (!dragging && (abs(dx) > slop || abs(dy) > slop)) dragging = true
                    if (dragging) {
                        params.x = startX + dx
                        params.y = (startY + dy).coerceAtLeast(statusBarHeightPx() + dp(4))
                        runCatching { wm.updateViewLayout(pill, params) }
                    }
                    dragging
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> dragging
                else -> false
            }
        }
    }

    private fun statusBarHeightPx(): Int {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val insets = wm.currentWindowMetrics.windowInsets.getInsetsIgnoringVisibility(WindowInsets.Type.statusBars())
            if (insets.top > 0) return insets.top
        }
        val resId = context.resources.getIdentifier("status_bar_height", "dimen", "android")
        return if (resId > 0) context.resources.getDimensionPixelSize(resId) else dp(32)
    }

    private fun dp(value: Int): Int =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value.toFloat(), context.resources.displayMetrics).toInt()

    private data class TrailDot(val x: Float, val y: Float, var alpha: Float)
    private data class RippleRing(val x: Float, val y: Float, var progress: Float)

    private class HudCanvasView(context: Context) : View(context), Choreographer.FrameCallback {
        private var running = false
        private var lastFrameNanos = 0L
        private var breathTime = 0f

        private var cursorX = -1f
        private var cursorY = -1f
        private var targetX = -1f
        private var targetY = -1f
        private var velX = 0f
        private var velY = 0f
        private var cursorLabel = ""
        private var yieldFade = 1f
        private var targetYieldFade = 1f

        private val trail = ArrayDeque<TrailDot>()
        private val ripples = mutableListOf<RippleRing>()

        private var curBox: RectF? = null
        private var targetBox: RectF? = null

        private var accentColor = Color.parseColor("#38BDF8")
        private var fullAutoMode = false
        private var pausedTouch = false

        private val cursorCorePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        private val cursorHaloPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        private val ripplePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 5f
        }
        private val boxPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 4.5f
        }
        private val edgeGlowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 10f
        }
        private val pillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        private val pillStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 2f
        }
        private val labelTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 30f
        }

        fun startLoop() {
            if (running) return
            running = true
            lastFrameNanos = 0L
            Choreographer.getInstance().postFrameCallback(this)
        }

        fun stopLoop() {
            running = false
            Choreographer.getInstance().removeFrameCallback(this)
        }

        fun setCursorTarget(x: Float, y: Float, label: String, triggerRipple: Boolean) {
            if (cursorX < 0 || cursorY < 0) {
                cursorX = x
                cursorY = y
            }
            targetX = x
            targetY = y
            cursorLabel = label
            if (triggerRipple) {
                ripples.add(RippleRing(x, y, 0f))
            }
            invalidate()
        }

        fun clearVisuals() {
            cursorX = -1f
            cursorY = -1f
            targetX = -1f
            targetY = -1f
            curBox = null
            targetBox = null
            cursorLabel = ""
            trail.clear()
            invalidate()
        }

        fun setBoxTarget(rect: RectF?) {
            if (curBox == null && rect != null) curBox = RectF(rect)
            targetBox = rect
            invalidate()
        }

        fun setStateVisual(state: SkyDiveState, fullAuto: Boolean) {
            fullAutoMode = fullAuto
            pausedTouch = state == SkyDiveState.PAUSED_USER_TOUCH
            targetYieldFade = if (pausedTouch) 0.18f else 1f
            accentColor = when {
                state == SkyDiveState.PAUSED_SENSITIVE -> Color.parseColor("#F59E0B")
                pausedTouch -> Color.parseColor("#94A3B8")
                fullAuto -> Color.parseColor("#EF4444")
                else -> Color.parseColor("#38BDF8")
            }
            invalidate()
        }

        override fun doFrame(frameTimeNanos: Long) {
            if (!running) return
            val dt = if (lastFrameNanos == 0L) 0.016f else ((frameTimeNanos - lastFrameNanos) / 1e9f).coerceIn(0.001f, 0.05f)
            lastFrameNanos = frameTimeNanos
            breathTime += dt

            if (targetX >= 0 && targetY >= 0) {
                val stiffness = 240f
                val damping = 26f
                val ax = (targetX - cursorX) * stiffness - velX * damping
                val ay = (targetY - cursorY) * stiffness - velY * damping
                velX += ax * dt
                velY += ay * dt
                cursorX += velX * dt
                cursorY += velY * dt

                val speed = abs(velX) + abs(velY)
                if (speed > 25f) {
                    trail.addLast(TrailDot(cursorX, cursorY, 0.55f))
                    if (trail.size > 14) trail.removeFirst()
                }
            }

            val trailIter = trail.iterator()
            while (trailIter.hasNext()) {
                val dot = trailIter.next()
                dot.alpha -= dt * 2.2f
                if (dot.alpha <= 0.02f) trailIter.remove()
            }

            val rippleIter = ripples.iterator()
            while (rippleIter.hasNext()) {
                val r = rippleIter.next()
                r.progress += dt * 1.9f
                if (r.progress >= 1f) rippleIter.remove()
            }

            val tb = targetBox
            val cb = curBox
            if (tb != null && cb != null) {
                val k = (dt * 12f).coerceIn(0f, 1f)
                cb.left += (tb.left - cb.left) * k
                cb.top += (tb.top - cb.top) * k
                cb.right += (tb.right - cb.right) * k
                cb.bottom += (tb.bottom - cb.bottom) * k
            } else if (tb == null) {
                curBox = null
            }

            yieldFade += (targetYieldFade - yieldFade) * (dt * 10f).coerceIn(0f, 1f)

            invalidate()
            Choreographer.getInstance().postFrameCallback(this)
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val breath = 0.45f + 0.55f * (0.5f + 0.5f * sin(breathTime * (if (fullAutoMode) 4.2f else 2.2f)).toFloat())
            val r = Color.red(accentColor)
            val g = Color.green(accentColor)
            val b = Color.blue(accentColor)

            // 1. Subtle breathing screen-edge glow frame
            val edgeAlpha = ((if (fullAutoMode) 140 else 95) * breath * yieldFade).toInt().coerceIn(0, 255)
            edgeGlowPaint.color = Color.argb(edgeAlpha, r, g, b)
            val pad = 4f
            canvas.drawRoundRect(RectF(pad, pad, width - pad, height - pad), 44f, 44f, edgeGlowPaint)

            // 2. Magnetic highlight box
            curBox?.let { box ->
                boxPaint.color = Color.argb((210 * yieldFade).toInt(), r, g, b)
                canvas.drawRoundRect(box, 22f, 22f, boxPaint)
            }

            // 3. Soft cursor trail
            trail.forEachIndexed { idx, dot ->
                val frac = (idx + 1).toFloat() / trail.size.coerceAtLeast(1)
                cursorHaloPaint.color = Color.argb((dot.alpha * 130 * yieldFade).toInt(), r, g, b)
                canvas.drawCircle(dot.x, dot.y, 6f + frac * 7f, cursorHaloPaint)
            }

            // 4. Multi-ring expanding ripples
            ripples.forEach { ring ->
                val p = ring.progress.coerceIn(0f, 1f)
                val radius = 18f + p * 84f
                val alpha = ((1f - p) * (1f - p) * 200 * yieldFade).toInt().coerceIn(0, 255)
                ripplePaint.color = Color.argb(alpha, r, g, b)
                canvas.drawCircle(ring.x, ring.y, radius, ripplePaint)
                if (p > 0.2f) {
                    val p2 = ((p - 0.2f) / 0.8f).coerceIn(0f, 1f)
                    ripplePaint.color = Color.argb(((1f - p2) * 120 * yieldFade).toInt(), 255, 255, 255)
                    canvas.drawCircle(ring.x, ring.y, 12f + p2 * 56f, ripplePaint)
                }
            }

            // 5. Spring AI cursor dot with crisp white rim
            if (cursorX >= 0 && cursorY >= 0 && yieldFade > 0.05f) {
                cursorHaloPaint.color = Color.argb((75 * breath * yieldFade).toInt(), r, g, b)
                canvas.drawCircle(cursorX, cursorY, 32f, cursorHaloPaint)
                cursorCorePaint.color = Color.argb((240 * yieldFade).toInt(), r, g, b)
                canvas.drawCircle(cursorX, cursorY, 15f, cursorCorePaint)
                cursorCorePaint.color = Color.argb((245 * yieldFade).toInt(), 255, 255, 255)
                canvas.drawCircle(cursorX, cursorY, 6f, cursorCorePaint)

                if (cursorLabel.isNotBlank()) {
                    val w = labelTextPaint.measureText(cursorLabel)
                    val lx = (cursorX + 26f).coerceAtMost(width - w - 58f).coerceAtLeast(16f)
                    val pill = RectF(lx, cursorY - 24f, lx + 36f + w, cursorY + 24f)
                    pillPaint.color = Color.argb((220 * yieldFade).toInt(), 15, 20, 30)
                    canvas.drawRoundRect(pill, 18f, 18f, pillPaint)
                    pillStrokePaint.color = Color.argb((140 * yieldFade).toInt(), r, g, b)
                    canvas.drawRoundRect(pill, 18f, 18f, pillStrokePaint)
                    labelTextPaint.alpha = (255 * yieldFade).toInt()
                    canvas.drawText(cursorLabel, lx + 18f, cursorY + 10f, labelTextPaint)
                }
            }
        }
    }
}
