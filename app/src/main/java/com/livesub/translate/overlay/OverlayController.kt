package com.livesub.translate.overlay

import android.accessibilityservice.AccessibilityService
import android.annotation.SuppressLint
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.text.style.RelativeSizeSpan
import android.text.style.StyleSpan
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.view.ViewTreeObserver
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import com.livesub.translate.R
import com.livesub.translate.pipeline.DisplayState
import com.livesub.translate.settings.AppSettings
import com.livesub.translate.settings.Locales
import com.livesub.translate.settings.SettingsStore
import com.livesub.translate.settings.SubtitleAlign
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * The floating subtitle window.
 *
 * Uses `TYPE_ACCESSIBILITY_OVERLAY`, which an accessibility service may show
 * without the "display over other apps" permission. The window is centred
 * horizontally, and its position is stored as a fraction of the screen so it
 * survives rotation.
 *
 * Size: height is a number of lines ([AppSettings.displayCount]); width is
 * automatic (the box hugs the text) until the user sets one, per orientation.
 * With a width set the box has a fixed size and the text sits at its bottom,
 * like Live Caption's own box. Drag the box to move it, drag the corner grip
 * to resize it, or tap once to toggle quick controls (source / lock / stop).
 *
 * All methods must be called on the main thread.
 */
@SuppressLint("ClickableViewAccessibility")
class OverlayController(
    private val service: AccessibilityService,
    private val store: SettingsStore,
    private val onStop: () -> Unit = {},
) {
    private val wm = service.getSystemService(WindowManager::class.java)
    private val density = service.resources.displayMetrics.density
    private val touchSlop = ViewConfiguration.get(service).scaledTouchSlop
    private val strokePx = dp(1f).roundToInt().coerceAtLeast(1)

    private val background = GradientDrawable().apply {
        cornerRadius = dp(18f)
        // A faint light edge keeps the box crisp over dark scenes.
        setStroke(strokePx, IDLE_STROKE)
    }
    private val textView = TextView(service).apply {
        setTextColor(Color.WHITE)
        setLineSpacing(0f, 1.18f)
        letterSpacing = 0.015f
        setShadowLayer(dp(2.5f), 0f, dp(1f), Color.argb(220, 0, 0, 0))
        // A little extra room on the right and bottom for the resize grip.
        setPadding(dp(20f).roundToInt(), dp(10f).roundToInt(), dp(22f).roundToInt(), dp(12f).roundToInt())
        // Like Live Caption: a fixed number of lines, older text scrolls off the top.
        isVerticalFadingEdgeEnabled = true
        setFadingEdgeLength(dp(16f).roundToInt())
    }
    /** Small icon, finger-sized (44dp) touch area anchored at the bottom-right corner. */
    private val grip = ImageView(service).apply {
        setImageResource(R.drawable.ic_resize_grip)
        alpha = 0.55f
        val inner = dp(4f).roundToInt()
        val outer = dp(24f).roundToInt()
        setPadding(outer, outer, inner, inner)
    }

    private val sourceBtn = toolbarButton(R.drawable.ic_overlay_subtitles) {
        store.update { it.copy(showSource = !it.showSource) }
        scheduleToolbarHide()
    }
    private val lockBtn = toolbarButton(R.drawable.ic_overlay_lock) {
        hideToolbar(animate = false)
        store.update { it.copy(overlayLocked = true) }
        val ctx = Locales.wrap(service, settings.language)
        Toast.makeText(ctx, ctx.getString(R.string.toast_overlay_locked), Toast.LENGTH_SHORT).show()
    }
    private val stopBtn = toolbarButton(R.drawable.ic_overlay_stop, tint = STOP_TINT) {
        hideToolbar(animate = false)
        onStop()
    }

    /** Compact quick-action pill revealed by tapping the overlay when unlocked. */
    private val toolbar = LinearLayout(service).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        val padH = dp(6f).roundToInt()
        val padV = dp(4f).roundToInt()
        setPadding(padH, padV, padH, padV)
        background = GradientDrawable().apply {
            cornerRadius = dp(999f)
            setColor(Color.argb(230, 18, 20, 36))
            setStroke(strokePx, Color.argb(56, 255, 255, 255))
        }
        addView(sourceBtn)
        addView(lockBtn)
        addView(stopBtn)
        visibility = View.GONE
        alpha = 0f
    }

    private val root = FrameLayout(service).apply {
        background = this@OverlayController.background
        addView(textView)
        val gripSize = dp(44f).roundToInt()
        addView(grip, FrameLayout.LayoutParams(gripSize, gripSize, Gravity.BOTTOM or Gravity.END))
        val barLp = FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT,
            ViewGroup.LayoutParams.WRAP_CONTENT,
            Gravity.TOP or Gravity.END,
        ).apply {
            val m = dp(6f).roundToInt()
            setMargins(m, m, m, m)
        }
        addView(toolbar, barLp)
        visibility = View.GONE
    }
    private val params = WindowManager.LayoutParams(
        WindowManager.LayoutParams.WRAP_CONTENT,
        WindowManager.LayoutParams.WRAP_CONTENT,
        WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
        PixelFormat.TRANSLUCENT,
    ).apply {
        gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
    }

    private var attached = false
    private var settings: AppSettings = store.current
    private var state = DisplayState()
    private var status: String? = null
    /** True while a move or resize gesture is in progress. */
    private var gesturing = false
    /** A settings change arrived during a gesture and still has to be applied. */
    private var settingsPending = false
    private var tailScrollPending = false
    private val hideToolbarTask = Runnable { hideToolbar(animate = true) }

    init {
        attachMove()
        attachResize()
        applySettings(store.current)
    }

    private fun toolbarButton(iconRes: Int, tint: Int = Color.WHITE, onClick: () -> Unit): ImageView {
        val size = dp(32f).roundToInt()
        val pad = dp(7f).roundToInt()
        return ImageView(service).apply {
            layoutParams = LinearLayout.LayoutParams(size, size).apply {
                val gap = dp(2f).roundToInt()
                setMargins(gap, 0, gap, 0)
            }
            setPadding(pad, pad, pad, pad)
            setImageResource(iconRes)
            setColorFilter(tint)
            setOnClickListener { onClick() }
        }
    }

    fun attach() {
        if (attached) return
        layoutForScreen()
        try {
            wm.addView(root, params)
            attached = true
        } catch (_: Exception) {
            // Service unbound mid-call — nothing to show on.
        }
    }

    fun detach() {
        if (!attached) return
        hideToolbar(animate = false)
        try { wm.removeView(root) } catch (_: Exception) {}
        attached = false
        state = DisplayState()
        status = null
        root.visibility = View.GONE
    }

    /** Placeholder shown until the first captions arrive; null clears it. */
    fun setStatus(text: String?) {
        status = text
        redraw()
    }

    fun render(newState: DisplayState) {
        state = newState
        if (newState.lines.isNotEmpty()) status = null
        redraw()
    }

    fun applySettings(s: AppSettings) {
        if (gesturing) {
            // The gesture owns size and position until it ends; catch up afterwards.
            settingsPending = true
            return
        }
        val old = settings
        settings = s
        textView.setTextSize(TypedValue.COMPLEX_UNIT_SP, s.fontSp)
        background.setColor(Color.argb(s.bgAlpha, 0, 0, 0))
        grip.visibility = if (s.overlayLocked) View.GONE else View.VISIBLE
        if (s.overlayLocked) hideToolbar(animate = false)
        updateToolbarState(s)
        params.flags = if (s.overlayLocked) {
            params.flags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
        } else {
            params.flags and WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE.inv()
        }
        val landscape = isLandscape(screen())
        if (old.overlayPosition(landscape) != s.overlayPosition(landscape)) {
            layoutForScreen()
        } else {
            applySize(screen())
            updateLayout()
        }
        redraw()
    }

    private fun updateToolbarState(s: AppSettings) {
        sourceBtn.setColorFilter(if (s.showSource) ACTIVE_TINT else MUTED_TINT)
        lockBtn.setColorFilter(Color.WHITE)
        val ctx = Locales.wrap(service, s.language)
        sourceBtn.contentDescription = ctx.getString(R.string.overlay_action_source)
        lockBtn.contentDescription = ctx.getString(R.string.overlay_action_lock)
        stopBtn.contentDescription = ctx.getString(R.string.overlay_action_stop)
    }

    private fun toggleToolbar() {
        if (settings.overlayLocked) return
        if (toolbar.visibility == View.VISIBLE) {
            hideToolbar(animate = true)
        } else {
            showToolbar()
        }
    }

    private fun showToolbar() {
        root.removeCallbacks(hideToolbarTask)
        toolbar.animate().cancel()
        toolbar.visibility = View.VISIBLE
        toolbar.animate().alpha(1f).setDuration(140).start()
        scheduleToolbarHide()
    }

    private fun scheduleToolbarHide() {
        root.removeCallbacks(hideToolbarTask)
        root.postDelayed(hideToolbarTask, TOOLBAR_HIDE_MS)
    }

    private fun hideToolbar(animate: Boolean) {
        root.removeCallbacks(hideToolbarTask)
        toolbar.animate().cancel()
        if (!animate || toolbar.visibility != View.VISIBLE) {
            toolbar.alpha = 0f
            toolbar.visibility = View.GONE
            return
        }
        toolbar.animate()
            .alpha(0f)
            .setDuration(140)
            .withEndAction { toolbar.visibility = View.GONE }
            .start()
    }

    private fun setActiveBorder(active: Boolean) {
        background.setStroke(
            if (active) (strokePx * 1.5f).roundToInt().coerceAtLeast(2) else strokePx,
            if (active) ACTIVE_STROKE else IDLE_STROKE,
        )
    }

    fun onConfigurationChanged() = layoutForScreen()

    private fun screen(): Rect = try {
        wm.currentWindowMetrics.bounds
    } catch (_: Exception) {
        val dm = service.resources.displayMetrics
        Rect(0, 0, dm.widthPixels, dm.heightPixels)
    }

    private fun isLandscape(b: Rect) = b.width() > b.height()

    private fun layoutForScreen() {
        val b = screen()
        applySize(b)
        val (savedX, savedY) = settings.overlayPosition(isLandscape(b))
        val fx = savedX.takeUnless { it.isNaN() } ?: 0f
        val fy = savedY.takeUnless { it.isNaN() } ?: DEFAULT_Y
        params.x = (fx * b.width()).roundToInt()
        params.y = (fy * b.height()).roundToInt()
        clamp(b)
        updateLayout()
    }

    private fun visibleLines(lines: Int = settings.displayCount) = lines * if (settings.showSource) 2 else 1

    private fun horizontalGravity(): Int = when (settings.subtitleAlign) {
        SubtitleAlign.CENTER -> Gravity.CENTER_HORIZONTAL
        SubtitleAlign.START -> Gravity.START
    }

    /** Width and height from the settings, for the current orientation. */
    private fun applySize(b: Rect) {
        val fraction = settings.overlayWidth(isLandscape(b))
        applySize(
            widthPx = if (fraction.isNaN()) null else (fraction * b.width()).roundToInt(),
            lines = settings.displayCount,
            b = b,
        )
    }

    /** @param widthPx null = automatic width. */
    private fun applySize(widthPx: Int?, lines: Int, b: Rect) {
        val visible = visibleLines(lines)
        val hGrav = horizontalGravity()
        textView.maxLines = visible
        if (widthPx == null) {
            params.width = WindowManager.LayoutParams.WRAP_CONTENT
            textView.layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
            )
            textView.maxWidth = (b.width() * if (isLandscape(b)) 0.72f else 0.94f).roundToInt()
            textView.minLines = 0
            textView.gravity = hGrav
        } else {
            params.width = widthPx.coerceIn(minWidthPx(), b.width())
            textView.layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT,
            )
            textView.maxWidth = Int.MAX_VALUE
            // Fixed box: always this many lines tall, newest text at the bottom.
            textView.minLines = visible
            textView.gravity = Gravity.BOTTOM or hGrav
        }
    }

    private fun minWidthPx() = dp(120f).roundToInt()

    private fun updateLayout() {
        if (!attached) return
        try {
            wm.updateViewLayout(root, params)
        } catch (_: IllegalArgumentException) {
            // The system already removed the window (service connection lost).
            attached = false
        }
    }

    private fun endGesture() {
        gesturing = false
        setActiveBorder(false)
        if (settingsPending) {
            settingsPending = false
            applySettings(store.current)
        }
    }

    private fun currentWidth() = if (params.width > 0) params.width else root.width

    private fun clamp(b: Rect) {
        val w = currentWidth().coerceAtLeast(0)
        val h = root.height.takeIf { it > 0 } ?: dp(64f).roundToInt()
        val maxX = ((b.width() - w) / 2).coerceAtLeast(0)
        params.x = params.x.coerceIn(-maxX, maxX)
        params.y = params.y.coerceIn(0, (b.height() - h).coerceAtLeast(0))
    }

    private fun redraw() {
        val text = buildText()
        if (text.isEmpty()) {
            hideToolbar(animate = false)
            root.visibility = View.GONE
            return
        }
        textView.text = text
        root.visibility = View.VISIBLE
        scrollToTailBeforeDraw()
    }

    /** Once the new text is laid out, scroll so its last lines are the ones visible. */
    private fun scrollToTailBeforeDraw() {
        if (tailScrollPending) return
        tailScrollPending = true
        textView.viewTreeObserver.addOnPreDrawListener(object : ViewTreeObserver.OnPreDrawListener {
            override fun onPreDraw(): Boolean {
                textView.viewTreeObserver.removeOnPreDrawListener(this)
                tailScrollPending = false
                val layout = textView.layout ?: return true
                val hidden = layout.lineCount - textView.maxLines
                val target = if (hidden > 0) layout.getLineTop(hidden) else 0
                if (textView.scrollY != target) textView.scrollTo(0, target)
                return true
            }
        })
    }

    private fun buildText(): CharSequence {
        val sb = SpannableStringBuilder()
        val baseColor = settings.subtitleColor.argb
        val liveColor = Color.argb(195, Color.red(baseColor), Color.green(baseColor), Color.blue(baseColor))
        // Every caption line takes at least one row, so only the last [displayCount] can
        // be on screen. Leaving the rest out keeps lines that have scrolled away from
        // widening an auto-sized box.
        for (line in state.lines.takeLast(settings.displayCount)) {
            if (sb.isNotEmpty()) sb.append('\n')
            if (settings.showSource) {
                sb.appendStyled(line.source, SOURCE_COLOR, SOURCE_SCALE, bold = false)
                if (line.translation != null) sb.append('\n')
            }
            when {
                line.translation != null -> sb.appendStyled(
                    line.translation,
                    if (line.live) liveColor else baseColor,
                    1f,
                    bold = settings.boldTranslation,
                )
                !settings.showSource -> sb.appendStyled("…", SOURCE_COLOR, 1f, bold = false)
            }
        }
        val note = state.error?.let { "⚠ $it" } ?: status.takeIf { state.lines.isEmpty() }
        if (note != null) {
            if (sb.isNotEmpty()) sb.append('\n')
            sb.appendStyled(note, if (state.error != null) ERROR_COLOR else SOURCE_COLOR, NOTE_SCALE, bold = false)
        }
        return sb
    }

    private fun SpannableStringBuilder.appendStyled(s: String, color: Int, scale: Float, bold: Boolean) {
        val start = length
        append(s)
        setSpan(ForegroundColorSpan(color), start, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        if (scale != 1f) setSpan(RelativeSizeSpan(scale), start, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        if (bold) setSpan(StyleSpan(Typeface.BOLD), start, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
    }

    /** Drag anywhere on the box to move it; tap once to toggle quick controls. */
    private fun attachMove() {
        var downX = 0f
        var downY = 0f
        var startX = 0
        var startY = 0
        var moving = false
        root.setOnTouchListener { _, e ->
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downX = e.rawX
                    downY = e.rawY
                    startX = params.x
                    startY = params.y
                    moving = false
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = e.rawX - downX
                    val dy = e.rawY - downY
                    if (!moving && (abs(dx) > touchSlop || abs(dy) > touchSlop)) {
                        moving = true
                        gesturing = true
                        hideToolbar(animate = false)
                        setActiveBorder(true)
                    }
                    if (moving) {
                        params.x = startX + dx.roundToInt()
                        params.y = startY + dy.roundToInt()
                        clamp(screen())
                        updateLayout()
                    }
                }
                MotionEvent.ACTION_UP -> {
                    if (moving) {
                        savePosition()
                    } else {
                        toggleToolbar()
                    }
                    moving = false
                    endGesture()
                }
                MotionEvent.ACTION_CANCEL -> {
                    if (moving) savePosition()
                    moving = false
                    endGesture()
                }
            }
            true
        }
    }

    /**
     * Drag the corner grip to resize: horizontally changes the width (the left
     * edge stays put), vertically changes the height in whole lines.
     */
    private fun attachResize() {
        var downX = 0f
        var downY = 0f
        var startWidth = 0
        var startX = 0
        var startLines = 0
        var width = 0
        var lines = 0
        var resizing = false
        grip.setOnTouchListener { _, e ->
            val b = screen()
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    gesturing = true
                    downX = e.rawX
                    downY = e.rawY
                    startWidth = currentWidth()
                    startX = params.x
                    startLines = settings.displayCount
                    width = startWidth
                    lines = startLines
                    resizing = false
                }
                MotionEvent.ACTION_MOVE -> {
                    if (!resizing &&
                        abs(e.rawX - downX) <= touchSlop && abs(e.rawY - downY) <= touchSlop
                    ) return@setOnTouchListener true
                    if (!resizing) {
                        resizing = true
                        hideToolbar(animate = false)
                        setActiveBorder(true)
                    }
                    val maxWidth = b.width()
                    width = (startWidth + (e.rawX - downX).roundToInt()).coerceIn(minWidthPx(), maxWidth)
                    // The window is centre-anchored: shift it so the left edge doesn't move.
                    params.x = startX + (width - startWidth) / 2
                    // A caption line is one translation row, plus a smaller source row if shown.
                    val perLine = (textView.lineHeight * if (settings.showSource) 1f + SOURCE_SCALE else 1f).roundToInt()
                    val stepped = startLines + ((e.rawY - downY) / perLine.coerceAtLeast(1)).roundToInt()
                    lines = stepped.coerceIn(AppSettings.DISPLAY_RANGE)
                    applySize(width, lines, b)
                    clamp(b)
                    updateLayout()
                    scrollToTailBeforeDraw()
                }
                MotionEvent.ACTION_CANCEL -> {
                    // Interrupted: put back the saved size instead of keeping half a gesture.
                    resizing = false
                    gesturing = false
                    settingsPending = false
                    setActiveBorder(false)
                    applySettings(store.current)
                }
                MotionEvent.ACTION_UP -> if (!resizing) {
                    endGesture() // a tap on the grip changes nothing
                } else {
                    resizing = false
                    val landscape = isLandscape(b)
                    // Same floor as during the drag (minWidthPx), so the box doesn't jump on release.
                    val fraction = (width.toFloat() / b.width()).coerceIn(0.05f, AppSettings.MAX_WIDTH)
                    val fx = params.x.toFloat() / b.width()
                    val fy = params.y.toFloat() / b.height()
                    val finalLines = lines
                    settings = settings.withOverlayWidth(landscape, fraction)
                        .withOverlayPosition(landscape, fx, fy)
                        .copy(displayCount = finalLines)
                    store.update {
                        it.withOverlayWidth(landscape, fraction)
                            .withOverlayPosition(landscape, fx, fy)
                            .copy(displayCount = finalLines)
                    }
                    endGesture()
                }
            }
            true
        }
    }

    private fun savePosition() {
        val b = screen()
        val fx = params.x.toFloat() / b.width()
        val fy = params.y.toFloat() / b.height()
        val landscape = isLandscape(b)
        settings = settings.withOverlayPosition(landscape, fx, fy)
        store.update { it.withOverlayPosition(landscape, fx, fy) }
    }

    private fun dp(v: Float) = v * density

    private companion object {
        const val DEFAULT_Y = 0.70f
        const val SOURCE_SCALE = 0.72f
        const val NOTE_SCALE = 0.78f
        const val TOOLBAR_HIDE_MS = 3500L
        val IDLE_STROKE = Color.argb(32, 255, 255, 255)
        val ACTIVE_STROKE = Color.argb(150, 148, 163, 255)
        val ACTIVE_TINT = Color.rgb(169, 180, 255)
        val MUTED_TINT = Color.argb(165, 255, 255, 255)
        val STOP_TINT = Color.rgb(255, 138, 128)
        val SOURCE_COLOR = Color.argb(200, 205, 210, 220)
        val ERROR_COLOR = Color.rgb(255, 196, 92)
    }
}
