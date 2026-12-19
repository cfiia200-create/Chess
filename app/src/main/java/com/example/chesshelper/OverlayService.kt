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
    private lateinit var body: LinearLayout
    private val handler = Handler(Looper.getMainLooper())

    private val history = ArrayList<Position>()
    private val moves = ArrayList<Move?>()
    private var levelIdx = 3
    private var auto = false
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
        textSize = 11f
        isAllCaps = false
        minWidth = 0
        minimumWidth = 0
        minHeight = 0
        minimumHeight = 0
        setPadding(dp(4), dp(6), dp(4), dp(6))
        setOnClickListener { onClick() }
        layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
    }

    private fun buildOverlay(start: Position) {
        history.clear(); moves.clear()
        history.add(start); moves.add(null)

        val dm = resources.displayMetrics
        val size = (minOf(dm.widthPixels, dm.heightPixels) * 0.85f).toInt()

        val bg = GradientDrawable().apply {
            setColor(Color.parseColor("#EE263238"))
            cornerRadius = dp(12).toFloat()
        }
        val r = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = bg
            setPadding(dp(6), dp(6), dp(6), dp(6))
        }

        // шапка: перетаскивание, свернуть, закрыть
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val title = TextView(this).apply {
            text = "♟ Chess Helper (тяни за заголовок)"
            setTextColor(Color.WHITE)
            textSize = 12f
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        val minBtn = smallBtn("–") {
            body.visibility = if (body.visibility == View.VISIBLE) View.GONE else View.VISIBLE
        }
        val closeBtn = smallBtn("✕") { stopSelf() }
        minBtn.layoutParams = LinearLayout.LayoutParams(dp(40), LinearLayout.LayoutParams.WRAP_CONTENT)
        closeBtn.layoutParams = LinearLayout.LayoutParams(dp(40), LinearLayout.LayoutParams.WRAP_CONTENT)
        header.addView(title); header.addView(minBtn); header.addView(closeBtn)
        r.addView(header)

        body = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        board = BoardView(this).apply {
            pos = start
            layoutParams = LinearLayout.LayoutParams(size, size)
            onMove = { m -> applyMove(m) }
        }
        status = TextView(this).apply {
            setTextColor(Color.WHITE)
            textSize = 12f
            setPadding(0, dp(4), 0, dp(4))
            layoutParams = LinearLayout.LayoutParams(size, LinearLayout.LayoutParams.WRAP_CONTENT)
        }
        val row1 = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(size, LinearLayout.LayoutParams.WRAP_CONTENT)
        }
        row1.addView(smallBtn("Подсказка") { analyze() })
        row1.addView(smallBtn("← Ход") { undo() })
        row1.addView(smallBtn("Сброс") { resetBoard() })
        row1.addView(smallBtn("Перевернуть") { board.flipped = !board.flipped; board.invalidate() })
        val row2 = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(size, LinearLayout.LayoutParams.WRAP_CONTENT)
        }
        levelBtn = smallBtn("") { levelIdx = (levelIdx + 1) % Engine.LEVELS.size; updateButtons(); clearHint() }
        autoBtn = smallBtn("") { auto = !auto; updateButtons(); if (auto) analyze() else clearHint() }
        row2.addView(levelBtn); row2.addView(autoBtn)

        body.addView(board); body.addView(status); body.addView(row1); body.addView(row2)
        r.addView(body)

        params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = dp(8)
            y = dp(80)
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
        wm.addView(r, params)
        updateButtons()
        refreshStatus(null)
    }

    private fun removeOverlay() {
        root?.let { try { wm.removeView(it) } catch (_: Exception) {} }
        root = null
    }

    private fun updateButtons() {
        levelBtn.text = "Уровень: " + Engine.LEVELS[levelIdx].name
        autoBtn.text = if (auto) "Авто: вкл" else "Авто: выкл"
    }

    private fun clearHint() {
        gen++
        board.hint = null
        board.invalidate()
        refreshStatus(null)
    }

    private fun applyMove(m: Move) {
        val next = Rules.make(board.pos, m)
        history.add(next); moves.add(m)
        board.pos = next
        board.lastMove = m
        clearHint()
        if (auto) analyze()
    }

    private fun undo() {
        if (history.size <= 1) return
        history.removeAt(history.size - 1); moves.removeAt(moves.size - 1)
        board.pos = history.last()
        board.lastMove = moves.last()
        board.selected = -1; board.targets = emptyList()
        clearHint()
        if (auto) analyze()
    }

    private fun resetBoard() {
        val first = history[0]
        history.clear(); moves.clear()
        history.add(first); moves.add(null)
        board.pos = first
        board.lastMove = null
        board.selected = -1; board.targets = emptyList()
        clearHint()
        if (auto) analyze()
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
                    val name = pieceName(snapshot.b[r.move.from])
                    refreshStatus(
                        "Лучший ход: $name ${Sq.name(r.move.from)}→${Sq.name(r.move.to)}\n" +
                            "Оценка: ${r.scoreText()} · глубина ${r.depth}"
                    )
                }
            }
        }.start()
    }
}
