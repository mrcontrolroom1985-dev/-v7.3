package com.example.lessons

import android.app.*
import android.content.*
import android.os.Build
import java.util.*

object Alarms {
    private const val NOTIME_MIN = 600          // تنبيهات "الساعة غير محددة": 10:00 ص تلقائياً
    private const val DIGEST_CODE = Int.MAX_VALUE
    private const val DAY = 86400000L

    private fun code(l: Lesson, k: Int) = (l.id % 1000000).toInt() * 5 + k

    private fun pi(c: Context, code: Int, title: String, text: String, lid: Long, kind: String, big: String? = null) =
        PendingIntent.getBroadcast(c, code,
            Intent(c, AlarmReceiver::class.java).putExtra("title", title).putExtra("text", text)
                .putExtra("big", big).putExtra("n", code).putExtra("lid", lid).putExtra("kind", kind),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

    private fun fire(c: Context, t: Long, p: PendingIntent) {
        val am = c.getSystemService(AlarmManager::class.java)
        if (Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms())
            am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, t, p)
        else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, t, p)
    }

    private fun dayWord(d: Int) = when (d) { 1 -> "يوم"; 2 -> "يومين"; else -> "$d أيام" }

    fun set(c: Context, l: Lesson) {
        val now = System.currentTimeMillis()
        if (l.hasTime) {
            if (l.rem > 0) {
                val t = l.start - l.rem * 60000L
                if (t > now) fire(c, t, pi(c, code(l, 0), "تذكير: درس بعد ${human(l.rem)}",
                    "${l.subject} - ${l.student} الساعة ${fmtTime(l.start)}", l.id, "lesson"))
            }
        } else {
            val ds = dayStartOf(l.start)
            for (d in 1..3) {
                val t = ds - d * DAY + NOTIME_MIN * 60000L
                if (t > now) fire(c, t, pi(c, code(l, d), "درس بعد ${dayWord(d)} ولم تُحدَّد الساعة",
                    "${l.student} - ${l.subject}: تواصل مع ولي الأمر وحدد الوقت", l.id, "notime"))
            }
        }
    }

    fun cancel(c: Context, l: Lesson) {
        val am = c.getSystemService(AlarmManager::class.java)
        for (k in 0..3) am.cancel(pi(c, code(l, k), "", "", l.id, "lesson"))
    }

    // إلغاء تنبيهات النسخ القديمة (مرة واحدة فقط)
    fun cancelOld(c: Context, l: Lesson) {
        val am = c.getSystemService(AlarmManager::class.java)
        for (k in 0..1) am.cancel(pi(c, (l.id % 1000000).toInt() * 2 + k, "", "", l.id, "lesson"))
    }

    // تأجيل التنبيه 10 دقائق
    fun snooze(c: Context, n: Int, title: String, text: String, big: String?, lid: Long, kind: String) {
        fire(c, System.currentTimeMillis() + 10 * 60000L, pi(c, n xor 0x40000000, title, text, lid, kind, big))
    }

    private fun digestPi(c: Context) = PendingIntent.getBroadcast(c, DIGEST_CODE,
        Intent(c, DigestReceiver::class.java), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

    fun scheduleDigest(c: Context) {
        val p = digestPi(c)
        c.getSystemService(AlarmManager::class.java).cancel(p)
        if (!Prefs.digestOn(c)) return
        val m = Prefs.digestMin(c)
        val t = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, m / 60); set(Calendar.MINUTE, m % 60)
            set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
        }
        if (t.timeInMillis <= System.currentTimeMillis()) t.add(Calendar.DAY_OF_YEAR, 1)
        fire(c, t.timeInMillis, p)
    }

    fun rescheduleAll(c: Context) {
        Store.load(c).forEach { set(c, it) }
        scheduleDigest(c)
        WidgetUtil.scheduleMidnight(c)
        WidgetUtil.refresh(c)
    }
}

object Digest {
    // نص ملخص اليوم: عدد الدروس من وقت الملخص حتى الساعة المحددة
    fun build(c: Context, from: Int, to: Int): Pair<String, String>? {
        val day = dayStartOf(System.currentTimeMillis())
        val all = Store.load(c)
        val today = all.filter { it.hasTime && it.start in (day + from * 60000L)..(day + to * 60000L) }.sortedBy { it.start }
        val noTime = all.count { !it.hasTime && dayStartOf(it.start) == day }
        if (today.isEmpty() && noTime == 0) return null
        val n = today.size
        val title = when {
            n == 0 -> "لا دروس بساعة محددة اليوم"
            n == 1 -> "عندك درس واحد اليوم"
            n == 2 -> "عندك درسان اليوم"
            n <= 10 -> "عندك $n دروس اليوم"
            else -> "عندك $n درساً اليوم"
        }
        val lines = today.map { "${fmtTime(it.start)} — ${it.student} (${it.subject})" }.toMutableList()
        if (noTime > 0) lines.add("و$noTime درس بدون ساعة محددة")
        return title to lines.joinToString("\n")
    }
}

object Notifs {
    private const val CH = "lessons_popup"

    // إشعار منبثق (Heads-up) + شاشة كاملة فوق القفل عندما يكون الجوال مقفلاً
    @Suppress("DEPRECATION")
    fun show(c: Context, id: Int, title: String, text: String, big: String?, lid: Long, kind: String) {
        val nm = c.getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= 26) {
            nm.createNotificationChannel(NotificationChannel(CH, "تنبيهات الدروس (منبثقة)", NotificationManager.IMPORTANCE_HIGH).apply {
                enableVibration(true); lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                description = "تنبيهات تظهر على الشاشة وفوق القفل"
            })
        }
        val fl = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        val open = PendingIntent.getActivity(c, id,
            Intent(c, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                .putExtra("open", lid), fl)
        val popup = PendingIntent.getActivity(c, id xor 0x20000000,
            Intent(c, ReminderActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                .putExtra("title", title).putExtra("text", text).putExtra("big", big)
                .putExtra("lid", lid).putExtra("n", id).putExtra("kind", kind), fl)
        val snooze = PendingIntent.getBroadcast(c, id xor 0x10000000,
            Intent(c, SnoozeReceiver::class.java).putExtra("title", title).putExtra("text", text)
                .putExtra("big", big).putExtra("lid", lid).putExtra("n", id).putExtra("kind", kind), fl)
        val b = Notification.Builder(c, CH).setSmallIcon(android.R.drawable.ic_popup_reminder)
            .setContentTitle(title).setContentText(text).setContentIntent(open).setAutoCancel(true)
            .setCategory(Notification.CATEGORY_REMINDER).setVisibility(Notification.VISIBILITY_PUBLIC)
            .setFullScreenIntent(popup, true)
            .addAction(Notification.Action.Builder(0, "تأجيل 10 دقائق", snooze).build())
        if (big != null) b.setStyle(Notification.BigTextStyle().bigText(big))
        nm.notify(id, b.build())
    }
}

class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        Notifs.show(c, i.getIntExtra("n", 0), i.getStringExtra("title") ?: "", i.getStringExtra("text") ?: "",
            i.getStringExtra("big"), i.getLongExtra("lid", -1L), i.getStringExtra("kind") ?: "lesson")
        WidgetUtil.refresh(c)
    }
}

class DigestReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        if (Prefs.digestOn(c)) {
            Digest.build(c, Prefs.digestMin(c), Prefs.digestEnd(c))?.let {
                Notifs.show(c, 7777, it.first, it.second.lines().first(), it.second, -1L, "digest")
            }
        }
        Alarms.scheduleDigest(c)   // جدولة اليوم التالي
        WidgetUtil.refresh(c)
    }
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) { Alarms.rescheduleAll(c) }
}
