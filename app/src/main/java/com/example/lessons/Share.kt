package com.example.lessons

import android.util.Base64
import org.json.JSONObject

// مشاركة موعد واحد: نص مقروء + رابط (أو كود) يضيفه تلقائياً لتطبيق المستلم
object Share {
    // رابط صفحة المشاركة بعد رفعها على Netlify (مثال: https://my-lessons.netlify.app/)
    // إذا تركته كما هو يُرسل "كود الموعد" بدل الرابط، وهو يشتغل أيضاً.
    const val SHARE_URL = "PUT_SHARE_PAGE_URL_HERE"

    private val CODE = Regex("(?:LSN1:|[#?&]d=)([A-Za-z0-9_-]{20,})")
    fun find(text: String?): String? = text?.let { CODE.find(it)?.groupValues?.get(1) }

    fun encode(l: Lesson): String {
        val j = JSONObject().put("s", l.student).put("sub", l.subject).put("p", l.phone).put("p2", l.phone2)
            .put("a", l.address).put("mp", l.map).put("t", l.start).put("ht", l.hasTime)
            .put("d", l.durMin).put("rm", l.rem)
        return Base64.encodeToString(j.toString().toByteArray(Charsets.UTF_8),
            Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
    }

    // يرجع موعداً جديداً (برقم جديد) أو null إذا الكود غير صالح
    fun decode(code: String): Lesson? = try {
        val padded = code + "=".repeat((4 - code.length % 4) % 4)
        val j = JSONObject(String(Base64.decode(padded, Base64.URL_SAFE), Charsets.UTF_8))
        Lesson(System.currentTimeMillis(), j.getString("s"), j.getString("sub"), j.optString("p", ""),
            j.optString("p2", ""), j.optString("a", ""), j.optString("mp", ""), j.getLong("t"),
            j.optBoolean("ht", true), j.optInt("d", 60), j.optInt("rm", 60))
    } catch (e: Exception) { null }

    fun text(l: Lesson): String {
        val sb = StringBuilder()
        sb.append("📚 ").append(l.subject).append("\n👤 ").append(l.student).append("\n🕒 ").append(fmtDate(l.start))
        sb.append(if (l.hasTime) " · ${fmtTime(l.start)} (${l.durMin} دقيقة)" else " · الوقت يُحدَّد لاحقاً").append("\n")
        listOf(l.phone, l.phone2).filter { it.isNotBlank() }.forEach { sb.append("📞 ").append(it).append("\n") }
        if (l.address.isNotBlank()) sb.append("📍 ").append(l.address).append("\n")
        if (l.map.startsWith("http")) sb.append("🗺 ").append(l.map).append("\n")
        sb.append("\nلإضافة الموعد لتطبيق «مواعيد الدروس» ")
        if (SHARE_URL.startsWith("PUT_")) sb.append("انسخ هذه الرسالة كاملة ثم افتح التطبيق:\nLSN1:").append(encode(l))
        else sb.append("افتح الرابط:\n").append(SHARE_URL.trimEnd('/')).append("/#d=").append(encode(l))
        return sb.toString()
    }
}
