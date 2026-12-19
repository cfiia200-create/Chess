package com.example.chesshelper

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.view.Gravity
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import kotlin.math.abs

class OverlayService : Service() {
    private lateinit var wm: WindowManager
    private var root: LinearLayout? = null
    private lateinit var params: WindowManager.LayoutParams
    private lateinit var board: BoardView
    private lateinit var status: TextView
    private lateinit var levelBtn: Button
    private lateinit var autoBtn: Button
    private lateinit var ghostBtn: Button
    private lateinit var setupBtn: Button
    private lateinit var orientBtn: Button
    private lateinit var body: LinearLayout
    private val rows = ArrayList<LinearLayout>()
    private var panelSize = 0
    private val handler = Handler(Looper.getMainLooper())

    private var ghost: GhostView? = null
    private lateinit var ghostParams: WindowManager.LayoutParams
    private var ghostSize = 0
    private var ghostSetup = false
    private var ghostFlip = false

    private val history = ArrayList<Position>()
    private val moves = ArrayList<Move?>()
    private var levelIdx = 3
    private var auto = true
    private var gen = 0

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        startAsForeground()
        wm = getSystemService(WINDOW_SERVICE) as WindowManager
        val fen = intent?.getStringExtra("fen") ?: ""
        levelIdx = (intent?.getIntExtra("level", 3) ?: 3).coerceIn(0, Engine.LEVELS.size - 1)
        removeOverlay()
        buildOverlay(Position.fromFen(fen) ?: Position.start())
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        Engine.cancel()
        removeOverlay()
        super.onDestroy()
    }

    private fun startAsForeground() {
        val nm = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
        nm.createNotificationChannel(
            NotificationChannel("overlay", "Chess Helper", NotificationManager.IMPORTANCE_LOW)
        )
        val pi = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE
        )
        val n = Notification.Builder(this, "overlay")
            .setContentTitle("Chess Helper работает")
            .setContentText("Оверлей с анализом поверх экрана")
            .setSmallIcon(android.R.drawable.ic_menu_compass)
            .setContentIntent(pi)
            .build()
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(1, n)
        }
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private fun smallBtn(label: String, onClick: () -> Unit): Button = Button(this).apply {
        text = label
        textSize = 10f
        isAllCaps = false
        minWidth = 0
        minimumWidth = 0
        minHeight = 0
        minimumHeight = 0
        setPadding(dp(3), dp(5), dp(3), dp(5))
        setOnClickListener { onClick() }
        layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
    }

    private fun makeRow(vararg btns: Button): LinearLayout {
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        for (b in btns) row.addView(b)
        rows.add(row)
        return row
    }

    private fun shortSide(): Int {
        val dm = resources.displayMetrics
        return minOf(dm.widthPixels, dm.heightPixels)
    }

    private fun buildOverlay(start: Position) {
        history.clear(); moves.clear(); rows.clear()
        history.add(start); moves.add(null)
        panelSize = (shortSide() * 0.58f).toInt()

        val bg = GradientDrawable().apply {
            setColor(Color.parseColor("#D9263238"))
            cornerRadius = dp(10).toFloat()
        }
        val r = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = bg
            setPadding(dp(4), dp(4), dp(4), dp(4))
        }

        // шапка: перетаскивание, размер, свернуть, закрыть
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val title = TextView(this).apply {
            text = "♟ тяни"
            setTextColor(Color.WHITE)
            textSize = 11f
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        val smaller = smallBtn("A−") { resizePanel(0.85f) }
        val bigger = smallBtn("A+") { resizePanel(1.18f) }
        val minBtn = smallBtn("–") {
            body.visibility = if (body.visibility == View.VISIBLE) View.GONE else View.VISIBLE
        }
        val closeBtn = smallBtn("✕") { stopSelf() }
        for (b in listOf(smaller, bigger, minBtn, closeBtn)) {
            b.layoutParams = LinearLayout.LayoutParams(dp(34), LinearLayout.LayoutParams.WRAP_CONTENT)
        }
        header.addView(title)
        header.addView(smaller); header.addView(bigger); header.addView(minBtn); header.addView(closeBtn)
        r.addView(header)

        body = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        board = BoardView(this).apply {
            pos = start
            onMove = { m -> applyMove(m) }
        }
        status = TextView(this).apply {
            setTextColor(Color.WHITE)
            textSize = 11f
            setPadding(0, dp(3), 0, dp(3))
        }
        levelBtn = smallBtn("") { levelIdx = (levelIdx + 1) % Engine.LEVELS.size; updateButtons(); onPositionChanged() }
        autoBtn = smallBtn("") { auto = !auto; updateButtons(); onPositionChanged() }
        ghostBtn = smallBtn("") { toggleGhost() }
        setupBtn = smallBtn("") { toggleSetup() }
        orientBtn = smallBtn("") {
            ghostFlip = !ghostFlip
            ghost?.let { it.flipped = ghostFlip; it.invalidate() }
            updateButtons()
        }

        body.addView(board)
        body.addView(status)
        body.addView(makeRow(
            smallBtn("Подсказка") { analyze() },
            smallBtn("← Ход") { undo() },
            smallBtn("Сброс") { resetBoard() },
            smallBtn("⇅") { board.flipped = !board.flipped; board.invalidate() }
        ))
        body.addView(makeRow(levelBtn, autoBtn, smallBtn("▶ Сыграть") { playHint() }))
        body.addView(makeRow(ghostBtn, setupBtn, orientBtn))
        r.addView(body)

        params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = dp(4)
            y = dp(60)
        }

        var startX = 0; var startY = 0; var touchX = 0f; var touchY = 0f
        header.setOnTouchListener { _, e ->
            when (e.action) {
                MotionEvent.ACTION_DOWN -> {
                    startX = params.x; startY = params.y; touchX = e.rawX; touchY = e.rawY
                }
                MotionEvent.ACTION_MOVE -> {
                    params.x = startX + (e.rawX - touchX).toInt()
                    params.y = startY + (e.rawY - touchY).toInt()
                    root?.let { wm.updateViewLayout(it, params) }
                }
            }
            true
        }

        root = r
        applySize()
        wm.addView(r, params)
        updateButtons()
        refreshStatus(null)
        if (auto) analyze()
    }

    private fun applySize() {
        board.layoutParams = LinearLayout.LayoutParams(panelSize, panelSize)
        status.layoutParams = LinearLayout.LayoutParams(panelSize, LinearLayout.LayoutParams.WRAP_CONTENT)
        for (row in rows) {
            row.layoutParams = LinearLayout.LayoutParams(panelSize, LinearLayout.LayoutParams.WRAP_CONTENT)
        }
        root?.let { try { wm.updateViewLayout(it, params) } catch (_: Exception) {} }
    }

    private fun resizePanel(f: Float) {
        panelSize = (panelSize * f).toInt().coerceIn(dp(150), (shortSide() * 0.95f).toInt())
        applySize()
    }

    private fun removeOverlay() {
        hideGhost()
        root?.let { try { wm.removeView(it) } catch (_: Exception) {} }
        root = null
    }

    // ---------- слой поверх игры ----------

    private fun ghostFlags(touchable: Boolean): Int {
        var f = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS
        if (!touchable) f = f or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
        return f
    }

    private fun showGhost() {
        if (ghost != null) return
        val dm = resources.displayMetrics
        ghostSize = shortSide()
        val g = GhostView(this)
        g.flipped = ghostFlip
        g.hint = board.hint
        ghostParams = WindowManager.LayoutParams(
            ghostSize, ghostSize,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            ghostFlags(false),
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = 0
            y = (dm.heightPixels - ghostSize) / 2
        }
        wm.addView(g, ghostParams)
        ghost = g
        attachGhostTouch(g)
        // панель должна оставаться поверх слоя, иначе её кнопки не нажать
        root?.let {
            try { wm.removeView(it); wm.addView(it, params) } catch (_: Exception) {}
        }
    }

    private fun hideGhost() {
        ghost?.let { try { wm.removeView(it) } catch (_: Exception) {} }
        ghost = null
        ghostSetup = false
    }

    private fun setGhostSetup(on: Boolean) {
        val g = ghost ?: return
        ghostSetup = on
        g.setup = on
        ghostParams.flags = ghostFlags(on)
        try { wm.updateViewLayout(g, ghostParams) } catch (_: Exception) {}
        g.invalidate()
    }

    private fun toggleGhost() {
        if (ghost == null) {
            showGhost()
            setGhostSetup(true) // сразу режим настройки, чтобы совместить сетку с доской
        } else {
            hideGhost()
        }
        updateButtons()
    }

    private fun toggleSetup() {
        if (ghost == null) {
            showGhost()
            setGhostSetup(true)
        } else {
            setGhostSetup(!ghostSetup)
        }
        updateButtons()
    }

    private fun attachGhostTouch(g: GhostView) {
        var sx = 0; var sy = 0; var tx = 0f; var ty = 0f
        val sd = ScaleGestureDetector(this, object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
            override fun onScale(d: ScaleGestureDetector): Boolean {
                val dm = resources.displayMetrics
                val maxSize = maxOf(dm.widthPixels, dm.heightPixels) * 2
                ghostSize = (ghostSize * d.scaleFactor).toInt().coerceIn(dp(120), maxSize)
                ghostParams.width = ghostSize
                ghostParams.height = ghostSize
                try { wm.updateViewLayout(g, ghostParams) } catch (_: Exception) {}
                return true
            }
        })
        g.setOnTouchListener { _, e ->
            sd.onTouchEvent(e)
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN, MotionEvent.ACTION_POINTER_UP -> {
                    sx = ghostParams.x; sy = ghostParams.y; tx = e.rawX; ty = e.rawY
                }
                MotionEvent.ACTION_MOVE -> {
                    if (!sd.isInProgress && e.pointerCount == 1) {
                        ghostParams.x = sx + (e.rawX - tx).toInt()
                        ghostParams.y = sy + (e.rawY - ty).toInt()
                        try { wm.updateViewLayout(g, ghostParams) } catch (_: Exception) {}
                    }
                }
            }
            true
        }
    }

    private fun syncGhost() {
        ghost?.let { it.hint = board.hint; it.invalidate() }
    }

    // ---------- логика ----------

    private fun updateButtons() {
        levelBtn.text = "Ур.: " + Engine.LEVELS[levelIdx].name
        autoBtn.text = if (auto) "Авто: вкл" else "Авто: выкл"
        ghostBtn.text = if (ghost != null) "На экране: вкл" else "На экране: выкл"
        setupBtn.text = if (ghostSetup) "Готово" else "Настроить"
        orientBtn.text = "Внизу: " + (if (ghostFlip) "чёрные" else "белые")
    }

    private fun clearHint() {
        gen++
        Engine.cancel()
        board.hint = null
        board.invalidate()
        syncGhost()
        refreshStatus(null)
    }

    private fun onPositionChanged() {
        clearHint()
        if (auto) analyze()
    }

    private fun applyMove(m: Move) {
        val next = Rules.make(board.pos, m)
        history.add(next); moves.add(m)
        board.pos = next
        board.lastMove = m
        onPositionChanged()
    }

        private fun playHint() {
        val h = board.hint
        if (h == null) {
            refreshStatus("Подсказки пока нет — подожди расчёт или нажми «Подсказка»")
            return
        }
        applyMove(h)
    }

    private fun undo() {
        if (history.size <= 1) return
        history.removeAt(history.size - 1); moves.removeAt(moves.size - 1)
        board.pos = history.last()
        board.lastMove = moves.last()
        board.selected = -1; board.targets = emptyList()
        onPositionChanged()
    }
    private fun resetBoard() {
        val first = history[0]
        history.clear(); moves.clear()
        history.add(first); moves.add(null)
        board.pos = first
        board.lastMove = null
        board.selected = -1; board.targets = emptyList()
        onPositionChanged()
    }

    private fun pieceName(pc: Int) = arrayOf("", "пешка", "конь", "слон", "ладья", "ферзь", "король")[abs(pc)]

    private fun refreshStatus(extra: String?) {
        val p = board.pos
        val legal = Rules.legal(p)
        val base = when {
            legal.isEmpty() && p.inCheck() -> "Мат. Победили " + (if (p.white) "чёрные" else "белые")
            legal.isEmpty() -> "Пат — ничья"
            p.half >= 100 -> "Правило 50 ходов: можно требовать ничью"
            else -> "Ходят " + (if (p.white) "белые" else "чёрные") + (if (p.inCheck()) " (шах!)" else "")
        }
        status.text = if (extra == null) base else "$base\n$extra"
    }

    private fun analyze() {
        val snapshot = board.pos
        val lv = Engine.LEVELS[levelIdx]
        Engine.cancel()
        val myGen = ++gen
        status.text = "Думаю…"
        Thread {
            val r = Engine.analyze(snapshot, lv)
            handler.post {
                if (myGen != gen || root == null) return@post
                if (r == null) {
                    refreshStatus(null)
                } else {
                    board.hint = r.move
                    board.invalidate()
                    syncGhost()
                    val name = pieceName(snapshot.b[r.move.from])
                    refreshStatus(
                        "Лучший: $name ${Sq.name(r.move.from)}→${Sq.name(r.move.to)}\n" +
                            "Оценка: ${r.scoreText()} · глубина ${r.depth}"
                    )
                }
            }
        }.start()
    }
}
