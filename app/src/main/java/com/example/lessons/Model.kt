package com.example.lessons

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.util.*

// rem: عدد الدقائق قبل الدرس للتنبيه (0 = بدون تنبيه)
data class Lesson(
    val id: Long, val student: String, val subject: String, val phone: String, val phone2: String,
    val address: String, val map: String, val start: Long, val hasTime: Boolean, val durMin: Int, val rem: Int
)

val MONTHS = arrayOf("يناير", "فبراير", "مارس", "أبريل", "مايو", "يونيو", "يوليو", "أغسطس", "سبتمبر", "أكتوبر", "نوفمبر", "ديسمبر")
val DAYS = arrayOf("الأحد", "الاثنين", "الثلاثاء", "الأربعاء", "الخميس", "الجمعة", "السبت")
val DAYS_SHORT = arrayOf("أحد", "اثنين", "ثلاثاء", "أربعاء", "خميس", "جمعة", "سبت")

fun human(m: Int) = when {
    m % 1440 == 0 -> if (m == 1440) "يوم" else "${m / 1440} أيام"
    m % 60 == 0 -> if (m == 60) "ساعة" else "${m / 60} ساعات"
    else -> "$m دقيقة"
}

fun cal(t: Long): Calendar = Calendar.getInstance().apply { timeInMillis = t }

fun dayStartOf(t: Long) = cal(t).apply {
    set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
}.timeInMillis

fun fmtDate(t: Long) = cal(t).let { "${it[Calendar.DAY_OF_MONTH]}/${it[Calendar.MONTH] + 1}/${it[Calendar.YEAR]}" }
fun fmtLong(t: Long) = cal(t).let { "${it[Calendar.DAY_OF_MONTH]} ${MONTHS[it[Calendar.MONTH]]} ${it[Calendar.YEAR]}" }
fun minutesOf(t: Long) = cal(t).let { it[Calendar.HOUR_OF_DAY] * 60 + it[Calendar.MINUTE] }
fun fmtMin(m: Int): String {
    val h = m / 60
    return String.format(Locale.ENGLISH, "%d:%02d %s", if (h % 12 == 0) 12 else h % 12, m % 60, if (h < 12) "ص" else "م")
}
fun fmtTime(t: Long) = fmtMin(minutesOf(t))

object Store {
    fun toJson(l: List<Lesson>): String {
        val a = JSONArray()
        l.forEach {
            a.put(JSONObject().put("id", it.id).put("s", it.student).put("sub", it.subject)
                .put("p", it.phone).put("p2", it.phone2).put("a", it.address).put("mp", it.map)
                .put("t", it.start).put("ht", it.hasTime).put("d", it.durMin).put("rm", it.rem))
        }
        return a.toString(2)
    }

    // يقبل ملفات النسخ الاحتياطية القديمة أيضاً
    fun fromJson(s: String): MutableList<Lesson> {
        val a = JSONArray(s)
        return MutableList(a.length()) { i ->
            a.getJSONObject(i).let {
                Lesson(it.getLong("id"), it.getString("s"), it.getString("sub"), it.getString("p"),
                    it.optString("p2", ""), it.getString("a"), it.optString("mp", ""), it.getLong("t"),
                    it.optBoolean("ht", true), it.getInt("d"),
                    it.optInt("rm", it.optInt("r2", it.optInt("m", 60))))
            }
        }
    }

    fun load(c: Context): MutableList<Lesson> = try {
        fromJson(c.getSharedPreferences("d", 0).getString("l", "[]") ?: "[]")
    } catch (e: Exception) { mutableListOf() }

    fun save(c: Context, l: List<Lesson>, sync: Boolean = true) {
        c.getSharedPreferences("d", 0).edit().putString("l", toJson(l)).apply()
        if (sync) Cloud.schedulePush(c)
        WidgetUtil.refresh(c)
    }
}

// إعدادات الملخص اليومي
object Prefs {
    private fun sp(c: Context) = c.getSharedPreferences("settings", 0)
    fun digestOn(c: Context) = sp(c).getBoolean("don", true)
    fun digestMin(c: Context) = sp(c).getInt("dmin", 180)    // 3:00 ص
    fun digestEnd(c: Context) = sp(c).getInt("dend", 1380)   // 11:00 م
    fun setDigest(c: Context, on: Boolean, from: Int, to: Int) =
        sp(c).edit().putBoolean("don", on).putInt("dmin", from).putInt("dend", to).apply()
    fun migrated(c: Context) = sp(c).getBoolean("mig6", false)
    fun setMigrated(c: Context) = sp(c).edit().putBoolean("mig6", true).apply()
}
