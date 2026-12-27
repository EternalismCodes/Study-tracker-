package com.eternal.studystreak

import android.accessibilityservice.AccessibilityService
import android.animation.ObjectAnimator
import android.animation.PropertyValuesHolder
import android.animation.ValueAnimator
import android.content.Context
import android.content.res.Configuration
import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.view.animation.DecelerateInterpolator
import android.view.animation.LinearInterpolator
import android.view.animation.OvershootInterpolator
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView

/**
 * The app's frosted glass for everything drawn over other apps: it follows the chosen colour theme and
 * light or dark, and every card arrives and leaves with the same motion.
 */
class Glass(private val c: Context) {
    val dark: Boolean
    private val theme: Palette

    init {
        C.load()
        dark = when (C.mode) {
            1 -> false
            2 -> true
            else -> c.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
        }
        theme = PALETTES[C.accent.coerceIn(0, PALETTES.lastIndex)]
    }

    private fun pick(light: Long, night: Long) = (if (dark) night else light).toInt()

    val accent = pick(theme.accent, theme.accentDark)
    val page = pick(theme.page, theme.pageDark)
    val card = pick(theme.card, theme.cardDark)
    val ink = pick(0xFF23302E, 0xFFE4ECE9)
    val muted = pick(0xFF65726F, 0xFF97A5A2)
    val onAccent = pick(0xFFFFFFFF, 0xFF0E1615)
    val coral = pick(0xFFC4675B, 0xFFE8A097)
    val apricot = pick(0xFFC9844A, 0xFFE9B684)
    val blue = pick(0xFF5E86A8, 0xFF9BBEDA)

    fun dp(v: Int) = (v * c.resources.displayMetrics.density).toInt()

    fun alpha(color: Int, a: Float) = (color and 0x00FFFFFF) or ((a.coerceIn(0f, 1f) * 255).toInt() shl 24)

    /** A pane of glass: tinted body, two soft colour pools, a shine along the top and a lit rim. */
    fun pane(radius: Int, opacity: Float = 0.88f, pool: Int = accent): Drawable =
        Pane(dp(radius).toFloat(), alpha(card, opacity), pool, apricot, dp(1).toFloat() * 1.2f)

    /** The full screen version, laid over a blurred page where the phone can blur. */
    fun sheet(blurred: Boolean, pool: Int = accent): Drawable =
        Pane(0f, alpha(page, if (blurred) 0.72f else 0.96f), pool, blue, 0f)

    private inner class Pane(
        private val r: Float, private val body: Int, private val first: Int, private val second: Int,
        private val rim: Float
    ) : Drawable() {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val box = RectF()
        private val clip = Path()

        override fun draw(canvas: Canvas) {
            box.set(bounds)
            val w = box.width()
            val h = box.height()
            if (w <= 0 || h <= 0) return
            clip.reset()
            clip.addRoundRect(box, r, r, Path.Direction.CW)
            val save = canvas.save()
            canvas.clipPath(clip)
            paint.style = Paint.Style.FILL
            paint.shader = null
            paint.color = body
            canvas.drawRect(box, paint)
            paint.color = -0x1000000
            val reach = maxOf(minOf(w, h) * 1.1f, w * 0.55f)
            val strength = if (dark) 0.30f else 0.26f
            fun pool(x: Float, y: Float, color: Int) {
                paint.shader = RadialGradient(x, y, reach, alpha(color, strength), alpha(color, 0f), Shader.TileMode.CLAMP)
                canvas.drawRect(box, paint)
            }
            pool(box.left + w * 0.08f, box.top, first)
            pool(box.right, box.bottom, second)
            paint.shader = LinearGradient(
                0f, box.top, 0f, box.top + h * 0.35f,
                alpha(-1, if (dark) 0.10f else 0.42f), alpha(-1, 0f), Shader.TileMode.CLAMP
            )
            canvas.drawRect(box, paint)
            canvas.restoreToCount(save)
            if (rim > 0f) {
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = rim
                paint.shader = LinearGradient(
                    box.left, box.top, box.right, box.bottom,
                    intArrayOf(alpha(-1, if (dark) 0.34f else 0.95f), alpha(-1, 0.06f), alpha(first, 0.45f)),
                    floatArrayOf(0f, 0.55f, 1f), Shader.TileMode.CLAMP
                )
                box.inset(rim / 2, rim / 2)
                canvas.drawRoundRect(box, r, r, paint)
            }
        }

        override fun setAlpha(alpha: Int) {}
        override fun setColorFilter(colorFilter: ColorFilter?) {}

        @Deprecated("Deprecated in Java")
        override fun getOpacity() = PixelFormat.TRANSLUCENT
    }

    fun text(s: CharSequence, size: Float, color: Int = ink, bold: Boolean = false) = TextView(c).apply {
        text = s
        textSize = size
        setTextColor(color)
        typeface = Typeface.create(if (bold) "sans-serif-medium" else "sans-serif", if (bold) Typeface.BOLD else Typeface.NORMAL)
        setLineSpacing(0f, 1.12f)
    }

    fun button(label: String, primary: Boolean, color: Int = accent, onClick: () -> Unit) =
        text(label, 14f, if (primary) onAccent else ink, bold = true).apply {
            gravity = Gravity.CENTER
            minHeight = dp(48)
            minWidth = dp(64)
            setPadding(dp(18), dp(10), dp(18), dp(10))
            background = GradientDrawable().apply {
                cornerRadius = dp(18).toFloat()
                setColor(if (primary) color else alpha(if (dark) -1 else ink, 0.08f))
                if (!primary) setStroke(dp(1), alpha(-1, if (dark) 0.14f else 0.70f))
            }
            setOnClickListener { onClick() }
            // sinks a little under the finger and springs back
            setOnTouchListener { v, e ->
                when (e.actionMasked) {
                    MotionEvent.ACTION_DOWN -> v.animate().scaleX(0.95f).scaleY(0.95f).setDuration(90).start()
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL ->
                        v.animate().scaleX(1f).scaleY(1f).setDuration(220).setInterpolator(OvershootInterpolator(3f)).start()
                }
                false
            }
        }

    fun input(hint: String) = EditText(c).apply {
        this.hint = hint
        textSize = 15f
        setTextColor(ink)
        setHintTextColor(muted)
        maxLines = 3
        setPadding(dp(14), dp(12), dp(14), dp(12))
        background = GradientDrawable().apply {
            cornerRadius = dp(16).toFloat()
            setColor(alpha(if (dark) -1 else card, if (dark) 0.08f else 0.85f))
            setStroke(dp(1), alpha(accent, 0.45f))
        }
    }

    /** A dot that breathes while it is on screen. */
    fun dot(color: Int = accent): View {
        val v = View(c)
        v.background = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(color)
        }
        val beat = ObjectAnimator.ofPropertyValuesHolder(
            v, PropertyValuesHolder.ofFloat(View.SCALE_X, 1f, 1.45f),
            PropertyValuesHolder.ofFloat(View.SCALE_Y, 1f, 1.45f), PropertyValuesHolder.ofFloat(View.ALPHA, 1f, 0.55f)
        ).apply {
            duration = 850
            repeatCount = ValueAnimator.INFINITE
            repeatMode = ValueAnimator.REVERSE
        }
        v.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(view: View) = beat.start()
            override fun onViewDetachedFromWindow(view: View) = beat.cancel()
        })
        return v
    }

    /** A hair line that drains over [ms], so you can see how long a card will stay. */
    fun drain(ms: Long, color: Int = accent): View {
        val v = View(c)
        v.background = GradientDrawable().apply {
            cornerRadius = dp(2).toFloat()
            setColor(alpha(color, 0.75f))
        }
        v.addOnLayoutChangeListener { view, _, _, _, _, _, _, _, _ -> view.pivotX = 0f }
        v.animate().scaleX(0f).setDuration(ms).setInterpolator(LinearInterpolator()).start()
        return v
    }

    fun row(vararg views: View) = LinearLayout(c).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        views.forEach { addView(it) }
    }

    fun column() = LinearLayout(c).apply { orientation = LinearLayout.VERTICAL }

    /** Lets the children of a card rise into place one after another. */
    fun stagger(group: LinearLayout) {
        for (i in 0 until group.childCount) {
            val child = group.getChildAt(i)
            child.alpha = 0f
            child.translationY = dp(14).toFloat()
            child.animate().alpha(1f).translationY(0f).setStartDelay(70L + i * 55L).setDuration(260)
                .setInterpolator(DecelerateInterpolator()).start()
        }
    }
}

/** Adding and removing overlay windows, always animated. */
object Overlays {
    /** Set while the accessibility service is connected; only it may draw these windows. */
    @Volatile var host: AccessibilityService? = null

    fun params(width: Int, height: Int, flags: Int, gravity: Int = Gravity.CENTER, y: Int = 0) =
        WindowManager.LayoutParams(
            width, height, WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY, flags, PixelFormat.TRANSLUCENT
        ).also {
            it.gravity = gravity
            it.y = y
        }

    /** Blurs whatever is behind the window. False where the phone cannot (old Android, or blur switched off). */
    fun blur(c: Context, lp: WindowManager.LayoutParams, radius: Int = 24): Boolean {
        if (Build.VERSION.SDK_INT < 31) return false
        if (!c.getSystemService(WindowManager::class.java).isCrossWindowBlurEnabled) return false
        lp.flags = lp.flags or WindowManager.LayoutParams.FLAG_BLUR_BEHIND
        lp.blurBehindRadius = (radius * c.resources.displayMetrics.density).toInt()
        return true
    }

    fun show(c: Context, view: View, lp: WindowManager.LayoutParams, fromDp: Int): Boolean {
        try {
            c.getSystemService(WindowManager::class.java).addView(view, lp)
        } catch (e: Exception) {
            return false
        }
        view.alpha = 0f
        view.translationY = fromDp * c.resources.displayMetrics.density
        view.scaleX = 0.96f
        view.scaleY = 0.96f
        view.animate().alpha(1f).translationY(0f).scaleX(1f).scaleY(1f).setDuration(280)
            .setInterpolator(OvershootInterpolator(0.9f)).start()
        return true
    }

    fun hide(c: Context, view: View, toDp: Int) {
        var gone = false
        val remove = Runnable {
            if (!gone) {
                gone = true
                try {
                    c.getSystemService(WindowManager::class.java).removeView(view)
                } catch (e: Exception) {
                    // already gone
                }
            }
        }
        view.animate().alpha(0f).translationY(toDp * c.resources.displayMetrics.density).scaleX(0.97f).scaleY(0.97f)
            .setStartDelay(0).setDuration(150).setInterpolator(DecelerateInterpolator()).withEndAction(remove).start()
        // in case the animation is cancelled
        Handler(Looper.getMainLooper()).postDelayed(remove, 400)
    }

    /** A short glass message in place of the system toast. */
    fun say(c: Context, message: String, ms: Long = 3500L) {
        val g = Glass(c)
        val label = g.text(message, 14f, bold = true)
        label.setPadding(g.dp(10), 0, 0, 0)
        label.maxWidth = c.resources.displayMetrics.widthPixels * 7 / 10
        val box = g.row(g.dot(), label)
        // a bare view would otherwise stretch to fill the row
        box.getChildAt(0).layoutParams = LinearLayout.LayoutParams(g.dp(8), g.dp(8))
        box.setPadding(g.dp(20), g.dp(14), g.dp(20), g.dp(14))
        box.background = g.pane(24)
        val lp = params(
            WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE,
            Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL, g.dp(72)
        )
        if (show(c, box, lp, 16)) Handler(Looper.getMainLooper()).postDelayed({ hide(c, box, 10) }, ms)
    }
}
