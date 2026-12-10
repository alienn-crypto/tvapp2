package com.streamtv.app

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.util.AttributeSet
import android.view.View

/** The on-screen mouse pointer that the remote's arrow keys move around. */
class CursorView @JvmOverloads constructor(
    context: Context, attrs: AttributeSet? = null
) : View(context, attrs) {

    var cx = -1f
        private set
    var cy = -1f
        private set

    private val d = resources.displayMetrics.density
    private val path = Path()
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFFFFFFF.toInt() }
    private val outline = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFF111111.toInt(); style = Paint.Style.STROKE; strokeWidth = 2f * d
        strokeJoin = Paint.Join.ROUND
    }
    private val halo = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x553D7BFF }

    init {
        isFocusable = false
        isClickable = false
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (cx < 0f) { cx = w / 2f; cy = h / 2f }
        cx = cx.coerceIn(0f, (w - 1).toFloat().coerceAtLeast(0f))
        cy = cy.coerceIn(0f, (h - 1).toFloat().coerceAtLeast(0f))
    }

    /** Moves the pointer and returns how far it tried to go past the screen edge. */
    fun moveBy(dx: Float, dy: Float): Pair<Float, Float> {
        val maxX = (width - 1).toFloat().coerceAtLeast(0f)
        val maxY = (height - 1).toFloat().coerceAtLeast(0f)
        val nx = cx + dx
        val ny = cy + dy
        cx = nx.coerceIn(0f, maxX)
        cy = ny.coerceIn(0f, maxY)
        invalidate()
        return Pair(nx - cx, ny - cy)
    }

    override fun onDraw(canvas: Canvas) {
        if (cx < 0f) return
        canvas.drawCircle(cx, cy, 16f * d, halo)
        path.reset()
        path.moveTo(cx, cy)
        path.lineTo(cx, cy + 24f * d)
        path.lineTo(cx + 6.5f * d, cy + 18f * d)
        path.lineTo(cx + 11f * d, cy + 28f * d)
        path.lineTo(cx + 15.5f * d, cy + 26f * d)
        path.lineTo(cx + 11f * d, cy + 16.5f * d)
        path.lineTo(cx + 18f * d, cy + 16.5f * d)
        path.close()
        canvas.drawPath(path, fill)
        canvas.drawPath(path, outline)
    }
}
