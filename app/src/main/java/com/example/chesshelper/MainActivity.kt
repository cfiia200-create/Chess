package com.example.chesshelper

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.text.InputType
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast

class MainActivity : Activity() {

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private fun label(t: String, size: Float = 14f, bold: Boolean = false) = TextView(this).apply {
        text = t
        textSize = size
        setTextColor(Color.parseColor("#212121"))
        if (bold) setTypeface(typeface, android.graphics.Typeface.BOLD)
        setPadding(0, dp(8), 0, dp(4))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(32), dp(20), dp(20))
        }
        root.addView(label("♟ Chess Helper", 24f, true))
        root.addView(
            label(
                "Шахматный помощник поверх экрана. Повторяй ходы партии на доске оверлея " +
                    "(например, при просмотре матча профессионалов) — программа покажет " +
                    "лучший ход стрелкой и оценку позиции."
            )
        )

        root.addView(label("Уровень сложности", 14f, true))
        val spinner = Spinner(this)
        spinner.adapter = ArrayAdapter(
            this, android.R.layout.simple_spinner_dropdown_item, Engine.LEVELS.map { it.name }
        )
        spinner.setSelection(3)
        root.addView(spinner)

        root.addView(label("Стартовая позиция (FEN, пусто = начальная)", 14f, true))
        val fen = EditText(this).apply {
            hint = Position.START_FEN
            textSize = 12f
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE
        }
        root.addView(fen)

        val start = Button(this).apply {
            text = "Запустить оверлей"
            setOnClickListener {
                if (!Settings.canDrawOverlays(this@MainActivity)) {
                    Toast.makeText(
                        this@MainActivity,
                        "Разреши показ поверх других приложений и нажми кнопку ещё раз",
                        Toast.LENGTH_LONG
                    ).show()
                    startActivity(
                        Intent(
                            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                            Uri.parse("package:$packageName")
                        )
                    )
                    return@setOnClickListener
                }
                val f = fen.text.toString().trim()
                if (f.isNotEmpty() && Position.fromFen(f) == null) {
                    Toast.makeText(this@MainActivity, "Некорректный FEN", Toast.LENGTH_LONG).show()
                    return@setOnClickListener
                }
                startForegroundService(
                    Intent(this@MainActivity, OverlayService::class.java)
                        .putExtra("fen", f)
                        .putExtra("level", spinner.selectedItemPosition)
                )
                Toast.makeText(this@MainActivity, "Оверлей запущен", Toast.LENGTH_SHORT).show()
            }
        }
        val stop = Button(this).apply {
            text = "Остановить оверлей"
            setOnClickListener { stopService(Intent(this@MainActivity, OverlayService::class.java)) }
        }
        root.addView(start)
        root.addView(stop)

        root.addView(
            label(
                "Это инструмент для разбора партий и тренировки. Не используй его " +
                    "для подсказок в живых играх против людей — это нарушает правила " +
                    "платформ и fair play.",
                12f
            )
        )
        root.layoutParams = ViewGroup.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        )
        setContentView(ScrollView(this).apply { addView(root) })
    }
}
