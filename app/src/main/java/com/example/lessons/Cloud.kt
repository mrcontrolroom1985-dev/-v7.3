package com.example.lessons

import android.content.Context
import android.os.Handler
import android.os.Looper
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

// مزامنة المواعيد مع حساب Supabase بالإيميل وكلمة السر (نسخة كاملة واحدة لكل حساب)
object Cloud {
    fun configured() = !Config.SUPA_URL.startsWith("PUT_") && !Config.SUPA_KEY.startsWith("PUT_")
    private fun sp(c: Context) = c.getSharedPreferences("cloud", 0)
    fun email(c: Context): String? = sp(c).getString("email", null)
    fun loggedIn(c: Context) = sp(c).getString("refresh", null) != null
    fun logout(c: Context) { sp(c).edit().clear().apply() }

    private fun http(method: String, path: String, body: String?, token: String?, prefer: String? = null): Pair<Int, String> {
        val con = URL(Config.SUPA_URL.trimEnd('/') + path).openConnection() as HttpURLConnection
        try {
            con.requestMethod = method; con.connectTimeout = 15000; con.readTimeout = 20000
            con.setRequestProperty("apikey", Config.SUPA_KEY)
            con.setRequestProperty("Authorization", "Bearer " + (token ?: Config.SUPA_KEY))
            con.setRequestProperty("Content-Type", "application/json")
            if (prefer != null) con.setRequestProperty("Prefer", prefer)
            if (body != null) { con.doOutput = true; con.outputStream.use { it.write(body.toByteArray()) } }
            val code = con.responseCode
            val text = (if (code in 200..299) con.inputStream else con.errorStream)?.bufferedReader()?.use { it.readText() } ?: ""
            return code to text
        } finally { con.disconnect() }
    }

    private fun parse(t: String) = try { JSONObject(t) } catch (e: Exception) { JSONObject() }

    private fun errorOf(j: JSONObject, code: Int) = j.optString("msg", "").ifEmpty { j.optString("error_description", "") }
        .ifEmpty { j.optString("message", "خطأ $code") }

    private fun saveSession(c: Context, j: JSONObject, email: String?) {
        val e = sp(c).edit().putString("access", j.getString("access_token")).putString("refresh", j.getString("refresh_token"))
            .putLong("exp", System.currentTimeMillis() + (j.optLong("expires_in", 3600) - 60) * 1000)
        if (email != null) e.putString("email", email)
        e.apply()
    }

    // يرجع رسالة خطأ، أو null عند النجاح
    fun auth(c: Context, email: String, pw: String, signUp: Boolean): String? {
        val body = JSONObject().put("email", email).put("password", pw).toString()
        val (code, txt) = if (signUp) http("POST", "/auth/v1/signup", body, null)
        else http("POST", "/auth/v1/token?grant_type=password", body, null)
        val j = parse(txt)
        if (code !in 200..299) return errorOf(j, code)
        if (!j.has("access_token")) return "تم إنشاء الحساب. أكّد الإيميل من الرسالة اللي وصلتك ثم سجّل الدخول."
        saveSession(c, j, email)
        return null
    }

    private fun token(c: Context): String {
        val s = sp(c)
        if (System.currentTimeMillis() < s.getLong("exp", 0)) return s.getString("access", "") ?: ""
        val (code, txt) = http("POST", "/auth/v1/token?grant_type=refresh_token",
            JSONObject().put("refresh_token", s.getString("refresh", "")).toString(), null)
        if (code !in 200..299) throw IllegalStateException("session")
        val j = parse(txt); saveSession(c, j, null)
        return j.getString("access_token")
    }

    // نص المواعيد المحفوظ في السحابة، أو null إذا ما في نسخة
    fun pull(c: Context): String? {
        val (code, txt) = http("GET", "/rest/v1/backups?select=data", null, token(c))
        if (code !in 200..299) throw IllegalStateException(txt)
        val a = JSONArray(txt)
        return if (a.length() == 0) null else a.getJSONObject(0).getString("data")
    }

    fun push(c: Context, json: String) {
        val (code, txt) = http("POST", "/rest/v1/backups?on_conflict=user_id",
            JSONObject().put("data", json).toString(), token(c), "resolution=merge-duplicates,return=minimal")
        if (code !in 200..299) throw IllegalStateException(txt)
        sp(c).edit().putBoolean("dirty", false).apply()
    }

    private val handler = Handler(Looper.getMainLooper())
    private var pending: Runnable? = null

    // رفع تلقائي بعد كل تعديل (بعد ثانيتين من آخر تغيير)
    fun schedulePush(c: Context) {
        if (!configured() || !loggedIn(c)) return
        val app = c.applicationContext
        sp(app).edit().putBoolean("dirty", true).apply()
        pending?.let { handler.removeCallbacks(it) }
        val r = Runnable { Thread { try { push(app, Store.toJson(Store.load(app))) } catch (e: Exception) {} }.start() }
        pending = r
        handler.postDelayed(r, 2000)
    }

    fun retryIfDirty(c: Context) { if (sp(c).getBoolean("dirty", false)) schedulePush(c) }
}
