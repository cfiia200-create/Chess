package com.example.chesshelper

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.view.View
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

/** Прозрачный слой поверх доски в игре: рисует только подсказку (клетки и стрелку). */
class GhostView(ctx: Context) : View(ctx) {
    var hint: Move? = null
    var flipped = false
    var setup = false

    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val text = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        color = Color.WHITE
        setShadowLayer(4f, 0f, 0f, Color.BLACK)
    }

    private fun cx(sq: Int, cell: Float): Float {
        val col = sq % 8
        return ((if (flipped) 7 - col else col) + 0.5f) * cell
    }

    private fun cy(sq: Int, cell: Float): Float {
        val row = sq / 8
        return ((if (flipped) 7 - row else row) + 0.5f) * cell
    }

    override fun onDraw(c: Canvas) {
        val w = width.toFloat()
        val cell = w / 8f
        if (setup) {
            p.style = Paint.Style.FILL
            p.color = Color.argb(45, 255, 255, 255)
            c.drawRect(0f, 0f, w, height.toFloat(), p)
            p.style = Paint.Style.STROKE
            p.strokeWidth = 2f
            p.color = Color.argb(220, 255, 64, 129)
            for (i in 0..8) {
                c.drawLine(i * cell, 0f, i * cell, height.toFloat(), p)
                c.drawLine(0f, i * cell, w, i * cell, p)
            }
            p.strokeWidth = 8f
            c.drawRect(4f, 4f, w - 4f, height - 4f, p)
            text.textSize = cell * 0.3f
            c.drawText("Двигай одним пальцем,", w / 2, height / 2f - cell * 0.2f, text)
            c.drawText("меняй размер двумя пальцами", w / 2, height / 2f + cell * 0.2f, text)
            c.drawText("и совмести сетку с доской", w / 2, height / 2f + cell * 0.6f, text)
        }
        val h = hint ?: return
        p.style = Paint.Style.FILL
        p.color = Color.argb(110, 0, 200, 83)
        c.drawRect(
            cx(h.from, cell) - cell / 2, cy(h.from, cell) - cell / 2,
            cx(h.from, cell) + cell / 2, cy(h.from, cell) + cell / 2, p
        )
        p.color = Color.argb(150, 0, 200, 83)
        c.drawRect(
            cx(h.to, cell) - cell / 2, cy(h.to, cell) - cell / 2,
            cx(h.to, cell) + cell / 2, cy(h.to, cell) + cell / 2, p
        )
        val x1 = cx(h.from, cell)
        val y1 = cy(h.from, cell)
        val x2 = cx(h.to, cell)
        val y2 = cy(h.to, cell)
        p.style = Paint.Style.STROKE
        p.strokeCap = Paint.Cap.ROUND
        p.strokeWidth = cell * 0.14f
        p.color = Color.argb(235, 255, 152, 0)
        c.drawLine(x1, y1, x2, y2, p)
        val ang = atan2((y2 - y1).toDouble(), (x2 - x1).toDouble())
        val len = cell * 0.38f
        for (da in doubleArrayOf(2.6, -2.6)) {
            c.drawLine(
                x2, y2,
                x2 + (len * cos(ang + da)).toFloat(),
                y2 + (len * sin(ang + da)).toFloat(), p
            )
        }
    }
}
