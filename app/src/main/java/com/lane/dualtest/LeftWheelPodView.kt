package com.lane.dualtest

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.view.MotionEvent
import android.view.View

/** Vẽ cụm phím điều khiển bên trái vô lăng phổ thông: Vol+/Vol-/OK (khóa cứng) + < / > (tương tác). */
class LeftWheelPodView(context: Context) : View(context) {

    var selectedButton: String = "next"
        set(value) { field = value; invalidate() }

    var onSelectEditable: ((String) -> Unit)? = null
    var onTapLocked: ((String) -> Unit)? = null

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rect = RectF()
    private val rimPath = Path()

    private var accentColor = 0xFF3DBE8B.toInt()
    private var onAccentColor = 0xFF08130E.toInt()

    fun applyTheme(theme: VinFastTheme) {
        accentColor = theme.accent
        onAccentColor = theme.onAccent
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        val sx = width / 280f
        val sy = height / 220f
        val s = minOf(sx, sy)
        if (s <= 0f) return

        canvas.save()
        canvas.translate((width - 280f * s) / 2f, (height - 220f * s) / 2f)
        canvas.scale(s, s)

        // Left steering wheel rim arc (generic, no brand logo)
        rimPath.reset()
        rimPath.moveTo(96f, 12f)
        rimPath.cubicTo(36f, 40f, 18f, 110f, 34f, 178f)
        rimPath.cubicTo(42f, 198f, 54f, 210f, 70f, 216f)
        paint.style = Paint.Style.STROKE
        paint.strokeCap = Paint.Cap.ROUND
        paint.strokeWidth = 24f
        paint.color = 0xFF252E3F.toInt()
        canvas.drawPath(rimPath, paint)

        // Control pod body
        paint.style = Paint.Style.FILL
        paint.color = 0xFF182030.toInt()
        rect.set(44f, 50f, 256f, 170f)
        canvas.drawRoundRect(rect, 32f, 32f, paint)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 2f
        paint.color = 0xFF394863.toInt()
        canvas.drawRoundRect(rect, 32f, 32f, paint)

        // Locked: Vol +
        drawLockedPill(canvas, 116f, 60f, 184f, 86f, "Vol + 🔒")
        // Locked: Vol -
        drawLockedPill(canvas, 116f, 134f, 184f, 160f, "Vol - 🔒")
        // Locked: OK
        paint.style = Paint.Style.FILL
        paint.color = 0xFF252F42.toInt()
        canvas.drawCircle(150f, 110f, 19f, paint)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 1.5f
        paint.color = 0xFF475569.toInt()
        canvas.drawCircle(150f, 110f, 19f, paint)
        drawCenteredText(canvas, "OK 🔒", 150f, 110f, 9.5f, 0xFF94A3B8.toInt())

        // Editable: < (Prev)
        val prevActive = selectedButton == "prev"
        drawEditableCircle(canvas, 84f, 110f, 25f, "<", prevActive)
        // Editable: > (Next)
        val nextActive = selectedButton == "next"
        drawEditableCircle(canvas, 216f, 110f, 25f, ">", nextActive)

        canvas.restore()
    }

    private fun drawLockedPill(canvas: Canvas, l: Float, t: Float, r: Float, b: Float, label: String) {
        paint.style = Paint.Style.FILL
        paint.color = 0xFF252F42.toInt()
        rect.set(l, t, r, b)
        canvas.drawRoundRect(rect, 10f, 10f, paint)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 1.4f
        paint.color = 0xFF475569.toInt()
        canvas.drawRoundRect(rect, 10f, 10f, paint)
        drawCenteredText(canvas, label, (l + r) / 2f, (t + b) / 2f, 10.5f, 0xFF94A3B8.toInt())
    }

    private fun drawEditableCircle(canvas: Canvas, cx: Float, cy: Float, radius: Float, label: String, active: Boolean) {
        paint.style = Paint.Style.FILL
        paint.color = if (active) accentColor else 0x26FFFFFF
        canvas.drawCircle(cx, cy, radius, paint)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = if (active) 3f else 1.8f
        paint.color = accentColor
        canvas.drawCircle(cx, cy, radius, paint)
        drawCenteredText(canvas, label, cx, cy, 20f, if (active) onAccentColor else Color.WHITE)
    }

    private fun drawCenteredText(canvas: Canvas, text: String, x: Float, y: Float, size: Float, color: Int) {
        paint.style = Paint.Style.FILL
        paint.color = color
        paint.textSize = size
        paint.typeface = Typeface.DEFAULT_BOLD
        paint.textAlign = Paint.Align.CENTER
        val fm = paint.fontMetrics
        canvas.drawText(text, x, y - (fm.ascent + fm.descent) / 2f, paint)
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (event.action != MotionEvent.ACTION_UP) return true
        val sx = width / 280f
        val sy = height / 220f
        val s = minOf(sx, sy)
        if (s <= 0f) return true
        val tx = (event.x - (width - 280f * s) / 2f) / s
        val ty = (event.y - (height - 220f * s) / 2f) / s

        fun dist(cx: Float, cy: Float) = Math.hypot((tx - cx).toDouble(), (ty - cy).toDouble())

        when {
            dist(84f, 110f) <= 32.0 -> {
                selectedButton = "prev"
                onSelectEditable?.invoke("prev")
            }
            dist(216f, 110f) <= 32.0 -> {
                selectedButton = "next"
                onSelectEditable?.invoke("next")
            }
            tx in 110f..190f && ty in 54f..90f -> onTapLocked?.invoke("Vol +")
            tx in 110f..190f && ty in 130f..166f -> onTapLocked?.invoke("Vol -")
            dist(150f, 110f) <= 24.0 -> onTapLocked?.invoke("OK")
        }
        return true
    }
}
