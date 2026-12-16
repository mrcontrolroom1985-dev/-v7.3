package com.example.lessons

import android.app.Activity
import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextClock
import java.util.*

// شاشة التنبيه الكاملة: تظهر فوق القفل وتشغّل الشاشة
class ReminderActivity : Activity() {
    private fun col(h: String) = Color.parseColor(h)

    private fun btn(t: String, bg: Int, fg: Int, click: () -> Unit) = tv(t, 16f, fg, true).apply {
        gravity = Gravity.CENTER; background = shape(bg, 14); setOnClickListener { click() }
    }

    @Suppress("DEPRECATION")
    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        if (Build.VERSION.SDK_INT >= 27) { setShowWhenLocked(true); setTurnScreenOn(true) }
        else window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        val title = intent.getStringExtra("title") ?: ""
        val text = intent.getStringExtra("text") ?: ""
        val big = intent.getStringExtra("big")
        val lid = intent.getLongExtra("lid", -1L)
        val n = intent.getIntExtra("n", 0)
        val kind = intent.getStringExtra("kind") ?: "lesson"
        val l = Store.load(this).firstOrNull { it.id == lid }
        val nm = getSystemService(NotificationManager::class.java)
        fun done() { nm.cancel(n); finish() }

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; layoutDirection = View.LAYOUT_DIRECTION_RTL
            gravity = Gravity.CENTER_HORIZONTAL; setPadding(dp(20), dp(56), dp(20), dp(24))
            background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(col("#0B1F3A"), col("#12408A")))
        }
        val now = cal(System.currentTimeMillis())
        root.addView(TextClock(this).apply {
            format12Hour = "h:mm"; format24Hour = "h:mm"; textSize = 72f; setTextColor(Color.WHITE); gravity = Gravity.CENTER
        }, lp(-1, -2))
        root.addView(tv("${DAYS[now[Calendar.DAY_OF_WEEK] - 1]} ${fmtLong(now.timeInMillis)}", 17f, col("#D6E4F7")).apply {
            gravity = Gravity.CENTER
        }, lp(-1, -2))

        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; background = shape(Color.WHITE, 28); setPadding(dp(20), dp(20), dp(20), dp(20))
        }
        card.addView(tv(title, 14f, if (kind == "digest") col("#0B5FA8") else col("#8A4B00"), true))
        if (kind == "digest") {
            card.addView(tv(big ?: text, 17f, C.INK).apply { setLineSpacing(0f, 1.35f) }, lp(-1, -2).apply { topMargin = dp(12) })
        } else if (l != null) {
            val cl = cal(l.start)
            val diff = Math.round((dayStartOf(l.start) - dayStartOf(System.currentTimeMillis())) / 86400000.0)
            val (solid, tint, dark) = when {
                diff <= 0L -> Triple(col("#FB8C00"), col("#FFF1DD"), col("#8A4B00"))
                diff == 1L -> Triple(col("#FDD835"), col("#FFF8D6"), col("#6B5700"))
                else -> Triple(col("#1E88E5"), col("#E3F1FE"), col("#0B5FA8"))
            }
            val tile = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL; background = shape(tint, 14); clipToOutline = true
                addView(View(this@ReminderActivity).apply { setBackgroundColor(solid) }, lp(-1, dp(16)))
                addView(LinearLayout(this@ReminderActivity).apply {
                    orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER
                    addView(tv("${cl[Calendar.DAY_OF_MONTH]}", 26f, dark, true).apply { gravity = Gravity.CENTER })
                    addView(tv(MONTHS[cl[Calendar.MONTH]], 12f, dark, true).apply { gravity = Gravity.CENTER })
                }, lp(-1, dp(56)))
            }
            val whenLine = if (l.hasTime) "${fmtTime(l.start)} · ${l.durMin} دقيقة" else "الوقت لم يُحدَّد بعد"
            val info = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                addView(tv(l.student, 24f, C.INK, true))
                addView(tv(l.subject, 15f, C.GRAY))
                addView(tv(whenLine, 14f, col("#1B3A63"), true).apply {
                    background = shape(col("#EEF3FA"), 12); setPadding(dp(12), dp(6), dp(12), dp(6))
                }, lp(-2, -2).apply { topMargin = dp(8) })
            }
            card.addView(LinearLayout(this).apply {
                gravity = Gravity.CENTER_VERTICAL
                addView(tile, lp(dp(64), -2)); addView(info, lp(0, -2, 1f).apply { marginStart = dp(14) })
            }, lp(-1, -2).apply { topMargin = dp(12) })
        } else {
            card.addView(tv(text, 20f, C.INK, true), lp(-1, -2).apply { topMargin = dp(12) })
        }

        val acts = LinearLayout(this)
        acts.addView(btn("تأجيل 10 دقائق", C.FILL, C.INK) {
            Alarms.snooze(this, n, title, text, big, lid, kind); done()
        }, lp(0, dp(48), 1f).apply { marginEnd = dp(10) })
        acts.addView(btn("تم", C.FILL, C.INK) { done() }, lp(0, dp(48), 1f))
        card.addView(acts, lp(-1, -2).apply { topMargin = dp(20) })
        val openText = when (kind) { "notime" -> "تحديد الوقت الآن"; "digest" -> "فتح التطبيق"; else -> "فتح الموعد" }
        card.addView(btn(openText, C.BLUE, Color.WHITE) {
            startActivity(Intent(this, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP).putExtra("open", lid))
            done()
        }, lp(-1, dp(54)).apply { topMargin = dp(10) })

        root.addView(ScrollView(this).apply { addView(card) }, lp(-1, -2).apply { topMargin = dp(36) })
        setContentView(root)
    }
}

class SnoozeReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        val n = i.getIntExtra("n", 0)
        c.getSystemService(NotificationManager::class.java).cancel(n)
        Alarms.snooze(c, n, i.getStringExtra("title") ?: "", i.getStringExtra("text") ?: "",
            i.getStringExtra("big"), i.getLongExtra("lid", -1L), i.getStringExtra("kind") ?: "lesson")
    }
}
