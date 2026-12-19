package com.example.chesshelper

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.view.MotionEvent
import android.view.View
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

class BoardView(ctx: Context) : View(ctx) {
    var pos: Position = Position.start()
    var flipped = false
    var selected = -1
    var targets: List<Int> = emptyList()
    var hint: Move? = null
    var lastMove: Move? = null
    var onMove: ((Move) -> Unit)? = null

    private val light = Color.parseColor("#EEEED2")
    private val dark = Color.parseColor("#769656")
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val text = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Typeface.DEFAULT_BOLD
    }
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        color = Color.parseColor("#E53935")
    }

    override fun onMeasure(w: Int, h: Int) {
        val s = MeasureSpec.getSize(w)
        setMeasuredDimension(s, s)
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
        val cell = width / 8f
        for (sq in 0 until 64) {
            val x = cx(sq, cell)
            val y = cy(sq, cell)
            val isDark = (sq / 8 + sq % 8) % 2 == 1
            fill.color = if (isDark) dark else light
            c.drawRect(x - cell / 2, y - cell / 2, x + cell / 2, y + cell / 2, fill)
            val lm = lastMove
            if (lm != null && (sq == lm.from || sq == lm.to)) {
                fill.color = Color.argb(110, 255, 235, 59)
                c.drawRect(x - cell / 2, y - cell / 2, x + cell / 2, y + cell / 2, fill)
            }
            if (sq == selected) {
                fill.color = Color.argb(130, 33, 150, 243)
                c.drawRect(x - cell / 2, y - cell / 2, x + cell / 2, y + cell / 2, fill)
            }
        }
        // подписи координат
        text.textSize = cell * 0.2f
        text.color = Color.argb(160, 0, 0, 0)
        for (i in 0 until 8) {
            val fileSq = 56 + i
            c.drawText("${'a' + i}", cx(fileSq, cell) + cell * 0.38f, cy(fileSq, cell) + cell * 0.46f, text)
            val rankSq = i * 8
            c.drawText("${8 - i}", cx(rankSq, cell) - cell * 0.4f, cy(rankSq, cell) - cell * 0.3f, text)
        }
        // фигуры
        for (sq in 0 until 64) {
            val pc = pos.b[sq]
            if (pc == 0) continue
            val x = cx(sq, cell)
            val y = cy(sq, cell)
            val white = pc > 0
            fill.color = if (white) Color.WHITE else Color.parseColor("#212121")
            c.drawCircle(x, y, cell * 0.38f, fill)
            line.strokeWidth = cell * 0.04f
            val old = line.color
            line.color = if (white) Color.parseColor("#212121") else Color.WHITE
            c.drawCircle(x, y, cell * 0.38f, line)
            line.color = old
            text.textSize = cell * 0.5f
            text.color = if (white) Color.parseColor("#212121") else Color.WHITE
            c.drawText("?PNBRQK"[abs(pc)].toString(), x, y + cell * 0.18f, text)
        }
        // возможные ходы выбранной фигуры
        for (t in targets) {
            fill.color = Color.argb(150, 33, 150, 243)
            c.drawCircle(cx(t, cell), cy(t, cell), cell * 0.11f, fill)
        }
        // стрелка подсказки
        val h = hint
        if (h != null) {
            val x1 = cx(h.from, cell)
            val y1 = cy(h.from, cell)
            val x2 = cx(h.to, cell)
            val y2 = cy(h.to, cell)
            line.strokeWidth = cell * 0.13f
            line.color = Color.argb(210, 229, 57, 53)
            c.drawLine(x1, y1, x2, y2, line)
            val ang = atan2((y2 - y1).toDouble(), (x2 - x1).toDouble())
            val len = cell * 0.35f
            for (da in doubleArrayOf(2.6, -2.6)) {
                c.drawLine(
                    x2, y2,
                    x2 + (len * cos(ang + da)).toFloat(),
                    y2 + (len * sin(ang + da)).toFloat(), line
                )
            }
        }
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        if (e.action == MotionEvent.ACTION_DOWN) return true
        if (e.action == MotionEvent.ACTION_UP) {
            val cell = width / 8f
            val x = (e.x / cell).toInt().coerceIn(0, 7)
            val y = (e.y / cell).toInt().coerceIn(0, 7)
            val col = if (flipped) 7 - x else x
            val row = if (flipped) 7 - y else y
            click(row * 8 + col)
            performClick()
        }
        return true
    }

    override fun performClick(): Boolean = super.performClick()

    private fun click(sq: Int) {
        val legal = Rules.legal(pos)
        if (selected >= 0) {
            val mv = legal.filter { it.from == selected && it.to == sq }
            if (mv.isNotEmpty()) {
                val m = mv.firstOrNull { it.promo == Q } ?: mv[0]
                selected = -1
                targets = emptyList()
                onMove?.invoke(m)
                return
            }
        }
        val pc = pos.b[sq]
        if (pc != 0 && (pc > 0) == pos.white) {
            selected = sq
            targets = legal.filter { it.from == sq }.map { it.to }.distinct()
        } else {
            selected = -1
            targets = emptyList()
        }
        invalidate()
    }
}
