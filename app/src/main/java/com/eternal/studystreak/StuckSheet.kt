package com.eternal.studystreak

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.view.Gravity
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.view.inputmethod.InputMethodManager
import android.widget.LinearLayout

/**
 * "Where exactly are you stuck?" The screen is frozen as a picture; drag a box over the trouble, type the
 * question, or both. Without a picture (old Android) only the question box is shown.
 */
class StuckSheet(
    private val service: AccessibilityService,
    private val shot: Bitmap?,
    private val onAsk: (marked: Bitmap?, question: String) -> Unit,
    private val onClose: () -> Unit
) {
    private val g = Glass(service)
    private var root: View? = null
    private var mark: MarkView? = null
    private val note = g.text(
        if (shot != null) "Drag a box over it, type your question, or both." else "Type your question below.",
        13f, g.muted
    )
    private val input = g.input(if (shot != null) "What's confusing? (optional)" else "What's confusing?")
    private val go = g.button("Show me", true) { submit() }

    fun open(): Boolean {
        val outer = object : LinearLayout(service) {
            override fun dispatchKeyEvent(event: KeyEvent): Boolean {
                if (event.keyCode == KeyEvent.KEYCODE_BACK) {
                    if (event.action == KeyEvent.ACTION_UP) close()
                    return true
                }
                return super.dispatchKeyEvent(event)
            }
        }
        outer.orientation = LinearLayout.VERTICAL
        outer.setPadding(g.dp(14), g.dp(40), g.dp(14), g.dp(20))

        val head = g.column()
        head.setPadding(g.dp(18), g.dp(16), g.dp(18), g.dp(14))
        head.background = g.pane(28)
        head.addView(g.text("Where are you stuck?", 20f, bold = true))
        note.setPadding(0, g.dp(2), 0, g.dp(10))
        head.addView(note)
        head.addView(input, LinearLayout.LayoutParams(MATCH, WRAP))
        val cancel = g.button("Cancel", false) { close() }
        val buttons = g.row(cancel, go)
        buttons.gravity = Gravity.END
        buttons.setPadding(0, g.dp(10), 0, 0)
        (go.layoutParams as LinearLayout.LayoutParams).marginStart = g.dp(8)
        head.addView(buttons, LinearLayout.LayoutParams(MATCH, WRAP))
        outer.addView(head, LinearLayout.LayoutParams(MATCH, WRAP))

        if (shot != null) {
            val m = MarkView(service, shot, g) { note.text = "Got that part. Add a question if you like." }
            mark = m
            val lp = LinearLayout.LayoutParams(MATCH, 0, 1f)
            lp.topMargin = g.dp(14)
            outer.addView(m, lp)
        }

        val height = if (shot != null) MATCH else WRAP
        // this window takes focus, so the keyboard works
        val params = Overlays.params(MATCH, height, WindowManager.LayoutParams.FLAG_DIM_BEHIND, Gravity.TOP)
        params.dimAmount = 0.25f
        params.softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_PAN or
            WindowManager.LayoutParams.SOFT_INPUT_STATE_HIDDEN
        val blurred = Overlays.blur(service, params)
        if (shot != null) outer.background = g.sheet(blurred)
        if (!Overlays.show(service, outer, params, 30)) return false
        root = outer
        g.stagger(head)
        return true
    }

    private fun submit() {
        val question = input.text.toString().trim()
        val cut = mark?.crop()
        if (cut == null && question.isEmpty()) {
            note.text = if (shot != null) "Draw a box or type a question first." else "Type a question first."
            note.setTextColor(g.coral)
            input.animate().translationX(g.dp(8).toFloat()).setDuration(60).withEndAction {
                input.animate().translationX(-g.dp(8).toFloat()).setDuration(80).withEndAction {
                    input.animate().translationX(0f).setDuration(60).start()
                }.start()
            }.start()
            return
        }
        close()
        onAsk(cut, question)
    }

    fun close() {
        val v = root ?: return
        root = null
        service.getSystemService(Context.INPUT_METHOD_SERVICE).let {
            (it as InputMethodManager).hideSoftInputFromWindow(v.windowToken, 0)
        }
        Overlays.hide(service, v, 30)
        onClose()
    }

    private companion object {
        const val MATCH = WindowManager.LayoutParams.MATCH_PARENT
        const val WRAP = WindowManager.LayoutParams.WRAP_CONTENT
    }
}

/** The frozen screen with a draggable box. The box is kept as fractions of the picture, so resizing is safe. */
private class MarkView(c: Context, private val shot: Bitmap, private val g: Glass, private val onMarked: () -> Unit) : View(c) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val area = RectF()
    private var sel: RectF? = null
    private var startX = 0f
    private var startY = 0f

    override fun onDraw(canvas: Canvas) {
        val scale = minOf(width.toFloat() / shot.width, height.toFloat() / shot.height)
        val w = shot.width * scale
        val h = shot.height * scale
        area.set((width - w) / 2, (height - h) / 2, (width + w) / 2, (height + h) / 2)
        val r = g.dp(18).toFloat()
        val round = Path().apply { addRoundRect(area, r, r, Path.Direction.CW) }
        canvas.save()
        canvas.clipPath(round)
        paint.style = Paint.Style.FILL
        paint.pathEffect = null
        paint.color = -0x1000000
        canvas.drawBitmap(shot, null, area, paint)
        val s = sel?.let {
            RectF(
                area.left + it.left * w, area.top + it.top * h,
                area.left + it.right * w, area.top + it.bottom * h
            )
        }
        if (s != null) {
            paint.color = g.alpha(-0x1000000, 0.55f)
            canvas.drawRect(area.left, area.top, area.right, s.top, paint)
            canvas.drawRect(area.left, s.bottom, area.right, area.bottom, paint)
            canvas.drawRect(area.left, s.top, s.left, s.bottom, paint)
            canvas.drawRect(s.right, s.top, area.right, s.bottom, paint)
            paint.style = Paint.Style.STROKE
            paint.color = g.accent
            paint.strokeWidth = g.dp(2).toFloat()
            paint.pathEffect = DashPathEffect(floatArrayOf(g.dp(8).toFloat(), g.dp(6).toFloat()), 0f)
            canvas.drawRoundRect(s, g.dp(8).toFloat(), g.dp(8).toFloat(), paint)
            paint.pathEffect = null
            paint.strokeWidth = g.dp(4).toFloat()
            paint.strokeCap = Paint.Cap.ROUND
            val n = minOf(g.dp(18).toFloat(), s.width() / 2, s.height() / 2)
            fun corner(x: Float, y: Float, dx: Float, dy: Float) {
                canvas.drawLine(x, y, x + dx * n, y, paint)
                canvas.drawLine(x, y, x, y + dy * n, paint)
            }
            corner(s.left, s.top, 1f, 1f)
            corner(s.right, s.top, -1f, 1f)
            corner(s.left, s.bottom, 1f, -1f)
            corner(s.right, s.bottom, -1f, -1f)
        }
        canvas.restore()
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = g.dp(1).toFloat()
        paint.color = g.alpha(-1, 0.5f)
        canvas.drawRoundRect(area, r, r, paint)
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        if (area.width() <= 0) return true
        val x = ((e.x - area.left) / area.width()).coerceIn(0f, 1f)
        val y = ((e.y - area.top) / area.height()).coerceIn(0f, 1f)
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                startX = x
                startY = y
                sel = null
            }
            MotionEvent.ACTION_MOVE, MotionEvent.ACTION_UP -> {
                val box = RectF(minOf(x, startX), minOf(y, startY), maxOf(x, startX), maxOf(y, startY))
                val big = box.width() * area.width() > g.dp(28) && box.height() * area.height() > g.dp(16)
                if (big) sel = box
                if (e.actionMasked == MotionEvent.ACTION_UP && sel != null) onMarked()
            }
        }
        invalidate()
        return true
    }

    fun crop(): Bitmap? {
        val s = sel ?: return null
        val left = (s.left * shot.width).toInt().coerceIn(0, shot.width - 1)
        val top = (s.top * shot.height).toInt().coerceIn(0, shot.height - 1)
        val w = (s.width() * shot.width).toInt().coerceIn(1, shot.width - left)
        val h = (s.height() * shot.height).toInt().coerceIn(1, shot.height - top)
        return Bitmap.createBitmap(shot, left, top, w, h)
    }
}
