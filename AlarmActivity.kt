package ru.pulse.smartreminders

import android.animation.ObjectAnimator
import android.animation.PropertyValuesHolder
import android.animation.ValueAnimator
import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.Button
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class AlarmActivity : Activity() {

    private var alarm: AlarmData? = null
    private lateinit var clockView: TextView
    private lateinit var catView: TextView
    private lateinit var titleView: TextView
    private lateinit var metaView: TextView
    private lateinit var mainSnoozeBtn: Button
    private var pulseAnimator: ObjectAnimator? = null
    private val clockHandler = Handler(Looper.getMainLooper())
    private val clockTick = object : Runnable {
        override fun run() {
            updateClock()
            clockHandler.postDelayed(this, 10_000L)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        configureLockScreenFlags()

        alarm = AlarmData.fromIntent(intent) ?: AlarmService.activeAlarm
        if (alarm == null) {
            finish()
            return
        }

        setContentView(buildUi(alarm!!))
        bindAlarm(alarm!!)
        clockHandler.post(clockTick)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        val next = AlarmData.fromIntent(intent) ?: AlarmService.activeAlarm ?: return
        alarm = next
        bindAlarm(next)
    }

    override fun onDestroy() {
        clockHandler.removeCallbacks(clockTick)
        pulseAnimator?.cancel()
        super.onDestroy()
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        Toast.makeText(this, "Выберите «Отложить» или «Отключить»", Toast.LENGTH_SHORT).show()
    }

    private fun configureLockScreenFlags() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                    WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
            )
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }

    private fun dp(v: Int): Int {
        return TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            v.toFloat(),
            resources.displayMetrics
        ).toInt()
    }

    private fun updateClock() {
        clockView.text = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())
    }

    private fun buildUi(initial: AlarmData): View {
        val scroll = ScrollView(this).apply {
            isFillViewport = true
            setBackgroundColor(Color.BLACK)
        }

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(20), dp(32), dp(20), dp(32))
        }

        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setBackgroundResource(R.drawable.bg_alarm_card)
            setPadding(dp(22), dp(28), dp(22), dp(24))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        }

        // Pulsing Bell Icon Circle
        val bellWrap = FrameLayout(this).apply {
            setBackgroundResource(R.drawable.bg_alarm_circle)
            layoutParams = LinearLayout.LayoutParams(dp(88), dp(88)).apply {
                bottomMargin = dp(18)
            }
        }
        val bellIcon = ImageView(this).apply {
            setImageResource(R.drawable.ic_alarm_bell)
            layoutParams = FrameLayout.LayoutParams(dp(44), dp(44), Gravity.CENTER)
        }
        bellWrap.addView(bellIcon)
        card.addView(bellWrap)

        pulseAnimator = ObjectAnimator.ofPropertyValuesHolder(
            bellWrap,
            PropertyValuesHolder.ofFloat(View.SCALE_X, 1f, 1.12f),
            PropertyValuesHolder.ofFloat(View.SCALE_Y, 1f, 1.12f)
        ).apply {
            duration = 650L
            repeatCount = ValueAnimator.INFINITE
            repeatMode = ValueAnimator.REVERSE
            start()
        }

        // Category badge
        catView = TextView(this).apply {
            setBackgroundResource(R.drawable.bg_badge)
            setTextColor(Color.parseColor("#FF5C5C"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            typeface = Typeface.DEFAULT_BOLD
            isAllCaps = true
            letterSpacing = 0.08f
            setPadding(dp(14), dp(6), dp(14), dp(6))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = dp(12)
            }
        }
        card.addView(catView)

        // Big Clock
        clockView = TextView(this).apply {
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 52f)
            typeface = Typeface.create("sans-serif-black", Typeface.BOLD)
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = dp(8)
            }
        }
        card.addView(clockView)

        // Task Title
        titleView = TextView(this).apply {
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 24f)
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = dp(6)
            }
        }
        card.addView(titleView)

        // Meta time label
        metaView = TextView(this).apply {
            setTextColor(Color.parseColor("#9E9E9E"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = dp(24)
            }
        }
        card.addView(metaView)

        // Primary snooze button (uses task's default snooze)
        mainSnoozeBtn = Button(this).apply {
            setBackgroundResource(R.drawable.bg_btn_snooze_active)
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
            typeface = Typeface.DEFAULT_BOLD
            isAllCaps = false
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dp(52)
            ).apply {
                bottomMargin = dp(10)
            }
            setOnClickListener {
                alarm?.let { handleSnooze(it, it.snooze) }
            }
        }
        card.addView(mainSnoozeBtn)

        // Quick snooze label
        val quickLabel = TextView(this).apply {
            text = "Или добавить другое время:"
            setTextColor(Color.parseColor("#888888"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = dp(8)
            }
        }
        card.addView(quickLabel)

        // Quick snooze chips row
        val chipsRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = dp(20)
            }
        }
        val durations = listOf(5, 10, 15, 30, 60)
        durations.forEachIndexed { idx, mins ->
            val chip = Button(this).apply {
                text = "+$mins"
                setBackgroundResource(R.drawable.bg_btn_snooze)
                setTextColor(Color.WHITE)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                typeface = Typeface.DEFAULT_BOLD
                isAllCaps = false
                setPadding(dp(4), 0, dp(4), 0)
                minWidth = 0
                minimumWidth = 0
                layoutParams = LinearLayout.LayoutParams(0, dp(42), 1f).apply {
                    if (idx > 0) leftMargin = dp(6)
                }
                setOnClickListener {
                    alarm?.let { handleSnooze(it, mins) }
                }
            }
            chipsRow.addView(chip)
        }
        card.addView(chipsRow)

        // Big red Dismiss / Done button
        val dismissBtn = Button(this).apply {
            text = "✓ ОТКЛЮЧИТЬ"
            setBackgroundResource(R.drawable.bg_btn_primary)
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f)
            typeface = Typeface.DEFAULT_BOLD
            isAllCaps = false
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dp(58)
            ).apply {
                bottomMargin = dp(10)
            }
            setOnClickListener {
                alarm?.let { handleDismiss(it, markDone = true) }
            }
        }
        card.addView(dismissBtn)

        // Subtle Close without completing
        val closeOnlyBtn = TextView(this).apply {
            text = "Закрыть (оставить в списке)"
            setTextColor(Color.parseColor("#9E9E9E"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            gravity = Gravity.CENTER
            setPadding(dp(12), dp(12), dp(12), dp(6))
            setOnClickListener {
                alarm?.let { handleDismiss(it, markDone = false) }
            }
        }
        card.addView(closeOnlyBtn)

        root.addView(card)
        scroll.addView(root)
        return scroll
    }

    private fun bindAlarm(data: AlarmData) {
        updateClock()
        val label = if (data.isTest) "ТЕСТ • ${data.categoryIcon} ${data.categoryName}"
        else "${data.categoryIcon} ${data.categoryName}"
        catView.text = label
        titleView.text = data.title
        metaView.text = if (data.date.isNotBlank() && data.time.isNotBlank()) {
            "Запланировано: ${data.date} в ${data.time}"
        } else {
            "Напоминание ПУЛЬС"
        }
        mainSnoozeBtn.text = "⏰ Отложить на +${data.snooze} мин"
    }

    private fun handleSnooze(data: AlarmData, minutes: Int) {
        AlarmService.stop(this)
        AlarmScheduler.snoozeAlarm(this, data, minutes)
        MainActivity.notifyPendingEvents()
        val msg = if (data.isTest) "Тест отложен (без изменения задач)" else "Отложено на $minutes мин"
        Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
        finishAndClose()
    }

    private fun handleDismiss(data: AlarmData, markDone: Boolean) {
        AlarmService.stop(this)
        AlarmScheduler.dismissAlarm(this, data, markDone)
        MainActivity.notifyPendingEvents()
        val msg = when {
            data.isTest -> "Тестовый сигнал отключён"
            markDone -> "Выполнено ✓"
            else -> "Сигнал отключён"
        }
        Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
        finishAndClose()
    }

    private fun finishAndClose() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            finishAndRemoveTask()
        } else {
            finish()
        }
    }
}
