package com.example.lessons

import android.Manifest
import android.app.*
import android.content.*
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.text.Editable
import android.text.InputType
import android.text.TextUtils
import android.text.TextWatcher
import android.view.*
import android.widget.*
import java.text.SimpleDateFormat
import java.util.*

class MainActivity : Activity() {
    private lateinit var list: ListView
    private lateinit var chips: LinearLayout
    private lateinit var dateBtn: LinearLayout
    private lateinit var dateTxt: TextView
    private var filter = "الكل"
    private var query = ""
    private var dateFilter: Long? = null
    private var data = listOf<Lesson>()
    private val PRIMARY = Color.parseColor("#1565C0")

    private class St(val solid: Int, val tint: Int, val dark: Int, val label: String)

    private fun c(h: String) = Color.parseColor(h)
    private fun endOf(l: Lesson) = if (l.hasTime) l.start + l.durMin * 60000L else dayStartOf(l.start) + 86400000L - 1
    private fun whenText(l: Lesson) = fmtDate(l.start) + " · " + (if (l.hasTime) fmtTime(l.start) else "تحديد لاحقاً")

    // أحمر: انتهى | برتقالي: اليوم | أصفر: غداً | أزرق: بعد ذلك
    private fun stat(l: Lesson): St {
        val now = System.currentTimeMillis()
        if (endOf(l) < now) return St(c("#E53935"), c("#FDECEA"), c("#B71C1C"), "انتهى")
        val diff = Math.round((dayStartOf(l.start) - dayStartOf(now)) / 86400000.0)
        return when {
            diff <= 0L -> St(c("#FB8C00"), c("#FFF1DD"), c("#8A4B00"), "اليوم")
            diff == 1L -> St(c("#FDD835"), c("#FFF8D6"), c("#6B5700"), "غداً")
            else -> St(c("#1E88E5"), c("#E3F1FE"), c("#0B5FA8"), "قادم")
        }
    }

    private fun iconBtn(res: Int, click: () -> Unit) = LinearLayout(this).apply {
        gravity = Gravity.CENTER; background = shape(Color.WHITE, 14); elevation = dp(2).toFloat()
        addView(icon(res, PRIMARY, 20)); setOnClickListener { click() }
    }

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        if (Build.VERSION.SDK_INT >= 33)
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
        window.statusBarColor = c("#F4F6FA"); window.navigationBarColor = c("#F4F6FA")
        window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; layoutDirection = View.LAYOUT_DIRECTION_RTL
            setBackgroundColor(c("#F4F6FA")); setPadding(dp(16), dp(20), dp(16), 0)
        }
        val now = cal(System.currentTimeMillis())
        val titles = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(tv("المواعيد", 30f, C.INK, true))
            addView(tv("${DAYS[now[Calendar.DAY_OF_WEEK] - 1]} ${fmtLong(now.timeInMillis)}", 14f, c("#5A6472")))
        }
        val add = LinearLayout(this).apply {
            gravity = Gravity.CENTER; background = shape(PRIMARY, 14); setPadding(dp(16), 0, dp(16), 0)
            addView(icon(R.drawable.ic_plus, Color.WHITE, 18))
            addView(tv("موعد جديد", 15f, Color.WHITE, true), lp(-2, -2).apply { marginStart = dp(6) })
            setOnClickListener { showForm() }
        }
        val head = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
        head.addView(titles, lp(0, -2, 1f))
        head.addView(iconBtn(R.drawable.ic_bell) { showSettings() }, lp(dp(44), dp(44)).apply { marginEnd = dp(8) })
        head.addView(iconBtn(R.drawable.ic_dl) { backupMenu() }, lp(dp(44), dp(44)).apply { marginEnd = dp(8) })
        head.addView(add, lp(-2, dp(44)))
        root.addView(head)

        val field = LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL; background = shape(Color.WHITE, 16)
            elevation = dp(2).toFloat(); setPadding(dp(14), 0, dp(14), 0)
            addView(icon(R.drawable.ic_search, c("#6B7686"), 18))
        }
        val et = EditText(this).apply {
            hint = "ابحث باسم الطالب أو الرقم"; background = null; textSize = 15f; setSingleLine()
            addTextChangedListener(object : TextWatcher {
                override fun afterTextChanged(s: Editable?) { query = s.toString().trim(); refresh() }
                override fun beforeTextChanged(s: CharSequence?, a: Int, x: Int, y: Int) {}
                override fun onTextChanged(s: CharSequence?, a: Int, x: Int, y: Int) {}
            })
        }
        field.addView(et, lp(0, -1, 1f).apply { marginStart = dp(10) })
        dateTxt = tv("التاريخ", 14f, PRIMARY, true)
        dateBtn = LinearLayout(this).apply {
            gravity = Gravity.CENTER; elevation = dp(2).toFloat(); setPadding(dp(14), 0, dp(14), 0)
            addView(icon(R.drawable.ic_cal, PRIMARY, 18))
            addView(dateTxt, lp(-2, -2).apply { marginStart = dp(6) })
            setOnClickListener { filterDate() }
        }
        updDateBtn()
        val sRow = LinearLayout(this)
        sRow.addView(field, lp(0, dp(48), 1f))
        sRow.addView(dateBtn, lp(-2, dp(48)).apply { marginStart = dp(8) })
        root.addView(sRow, lp(-1, -2).apply { topMargin = dp(14) })

        chips = LinearLayout(this)
        root.addView(HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false; addView(chips)
        }, lp(-1, -2).apply { topMargin = dp(14); bottomMargin = dp(4) })

        list = ListView(this).apply {
            divider = null; clipToPadding = false; isVerticalScrollBarEnabled = false
            setPadding(0, dp(4), 0, dp(24)); selector = android.graphics.drawable.ColorDrawable(Color.TRANSPARENT)
        }
        root.addView(list, lp(-1, 0, 1f))
        val empty = tv("لا توجد مواعيد", 16f, c("#8A94A3")).apply { gravity = Gravity.CENTER; setPadding(0, dp(48), 0, 0) }
        root.addView(empty, lp(-1, -2))
        list.emptyView = empty
        setContentView(root)
        buildChips()

        if (!Prefs.migrated(this)) {
            Store.load(this).forEach { Alarms.cancelOld(this, it) }
            Prefs.setMigrated(this)
        }
        Alarms.rescheduleAll(this)
        handleOpen(intent)
        handleShared(intent)
        firstRunPermissions()
    }

    override fun onResume() { super.onResume(); refresh(); Cloud.retryIfDirty(this) }

    override fun onNewIntent(i: Intent?) { super.onNewIntent(i); setIntent(i); handleOpen(i); handleShared(i) }

    // الضغط على تنبيه: الموعد بدون ساعة يفتح التعديل، والباقي يفتح التفاصيل
    private fun handleOpen(i: Intent?) {
        val id = i?.getLongExtra("open", -1L) ?: -1L
        if (i == null || id < 0) return
        i.removeExtra("open")
        Store.load(this).firstOrNull { it.id == id }?.let { if (it.hasTime) details(it) else showForm(it, true) }
    }

    private fun filterDate() {
        val marks = Store.load(this).map { dayStartOf(it.start) }.toSet()
        pickDate("بحث بتاريخ", dateFilter, marks, true) { dateFilter = it; updDateBtn(); refresh() }
    }

    private fun updDateBtn() {
        val f = dateFilter
        dateTxt.text = if (f == null) "التاريخ" else fmtDate(f).substringBeforeLast("/")
        dateBtn.background = shape(if (f == null) Color.WHITE else c("#DCEBFB"), 16)
    }

    private fun buildChips() {
        chips.removeAllViews()
        listOf("الكل", "اليوم", "غداً", "قادم", "انتهى").forEach { n ->
            val sel = n == filter
            chips.addView(tv(n, 14f, if (sel) Color.WHITE else c("#33404F"), true).apply {
                gravity = Gravity.CENTER; background = shape(if (sel) PRIMARY else Color.WHITE, 20)
                setPadding(dp(18), 0, dp(18), 0); elevation = dp(1).toFloat()
                setOnClickListener { filter = n; buildChips(); refresh() }
            }, lp(-2, dp(40)).apply { marginEnd = dp(8) })
        }
    }

    private fun refresh() {
        val now = System.currentTimeMillis()
        val (past, up) = Store.load(this).partition { endOf(it) < now }
        data = (up.sortedBy { it.start } + past.sortedByDescending { it.start }).filter { l ->
            (filter == "الكل" || stat(l).label == filter) &&
                (dateFilter == null || dayStartOf(l.start) == dateFilter) &&
                (query.isEmpty() || l.student.contains(query, true) || l.phone.contains(query) || l.phone2.contains(query))
        }
        list.adapter = object : BaseAdapter() {
            override fun getCount() = data.size
            override fun getItem(p: Int) = data[p]
            override fun getItemId(p: Int) = data[p].id
            override fun getView(p: Int, v: View?, g: ViewGroup?): View {
                val l = data[p]
                val st = stat(l)
                val cl = cal(l.start)
                val tile = LinearLayout(this@MainActivity).apply {
                    orientation = LinearLayout.VERTICAL
                    background = shape(st.tint, 14); clipToOutline = true
                    addView(View(this@MainActivity).apply { setBackgroundColor(st.solid) }, lp(-1, dp(16)))
                    addView(LinearLayout(this@MainActivity).apply {
                        orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER
                        addView(tv("${cl[Calendar.DAY_OF_MONTH]}", 26f, st.dark, true).apply { gravity = Gravity.CENTER })
                        addView(tv(MONTHS[cl[Calendar.MONTH]], 12f, st.dark, true).apply { gravity = Gravity.CENTER })
                    }, lp(-1, dp(56)))
                }
                val phone = LinearLayout(this@MainActivity).apply {
                    layoutDirection = View.LAYOUT_DIRECTION_LTR; gravity = Gravity.CENTER_VERTICAL
                    background = shape(c("#EEF3FA"), 10); setPadding(dp(9), dp(4), dp(9), dp(4))
                    visibility = if (l.phone.isBlank()) View.GONE else View.VISIBLE
                    addView(icon(R.drawable.ic_phone, c("#1B3A63"), 13))
                    addView(tv(l.phone, 13f, c("#1B3A63"), true), lp(-2, -2).apply { marginStart = dp(5) })
                }
                val row1 = LinearLayout(this@MainActivity).apply {
                    gravity = Gravity.CENTER_VERTICAL
                    addView(tv(l.student, 18f, C.INK, true).apply { maxLines = 1; ellipsize = TextUtils.TruncateAt.END },
                        lp(0, -2, 1f).apply { marginEnd = dp(8) })
                    addView(phone)
                }
                val row2 = LinearLayout(this@MainActivity).apply {
                    gravity = Gravity.CENTER_VERTICAL
                    addView(icon(R.drawable.ic_clock, c("#46505E"), 16))
                    addView(tv(whenText(l), 14f, c("#46505E")), lp(-2, -2).apply { marginStart = dp(6) })
                }
                val dot = View(this@MainActivity).apply {
                    background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(st.solid) }
                }
                val badge = LinearLayout(this@MainActivity).apply {
                    gravity = Gravity.CENTER_VERTICAL; background = shape(st.tint, 12)
                    setPadding(dp(10), dp(4), dp(10), dp(4))
                    addView(dot, lp(dp(8), dp(8)))
                    addView(tv(st.label, 13f, st.dark, true), lp(-2, -2).apply { marginStart = dp(6) })
                }
                val row3 = LinearLayout(this@MainActivity).apply {
                    gravity = Gravity.CENTER_VERTICAL
                    addView(tv("${l.subject} · ${l.durMin} دقيقة", 13f, c("#5A6472")).apply { maxLines = 1; ellipsize = TextUtils.TruncateAt.END },
                        lp(0, -2, 1f).apply { marginEnd = dp(8) })
                    addView(badge)
                }
                val body = LinearLayout(this@MainActivity).apply {
                    orientation = LinearLayout.VERTICAL
                    addView(row1)
                    addView(row2, lp(-1, -2).apply { topMargin = dp(6) })
                    addView(row3, lp(-1, -2).apply { topMargin = dp(8) })
                }
                val card = LinearLayout(this@MainActivity).apply {
                    background = shape(Color.WHITE, 22); elevation = dp(2).toFloat(); setPadding(dp(14), dp(14), dp(14), dp(14))
                    addView(tile, lp(dp(64), -2))
                    addView(body, lp(0, -2, 1f).apply { marginStart = dp(12) })
                    setOnClickListener { details(l) }
                }
                return FrameLayout(this@MainActivity).apply {
                    clipChildren = false; clipToPadding = false; setPadding(dp(2), dp(6), dp(2), dp(6)); addView(card)
                }
            }
        }
    }

    // ---------- تفاصيل الموعد ----------
    private fun waNumber(p: String): String {
        var d = p.filter { it.isDigit() }
        if (d.startsWith("00")) d = d.substring(2)
        return if (d.length == 8) "965$d" else d
    }

    private fun openWhatsApp(phone: String) {
        try { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/${waNumber(phone)}"))) }
        catch (e: Exception) { Toast.makeText(this, "تعذّر فتح واتساب", Toast.LENGTH_LONG).show() }
    }

    private fun openMap(l: Lesson) {
        val m = l.map.trim()
        val uri = when {
            m.startsWith("http") -> Uri.parse(m)
            m.isNotEmpty() -> Uri.parse("geo:0,0?q=" + Uri.encode(m))
            l.address.isNotBlank() -> Uri.parse("geo:0,0?q=" + Uri.encode(AddrParser.parse(l.address).query()))
            else -> { Toast.makeText(this, "ما في موقع مسجل لهذا الموعد", Toast.LENGTH_LONG).show(); return }
        }
        try { startActivity(Intent(Intent.ACTION_VIEW, uri)) }
        catch (e: Exception) { Toast.makeText(this, "تعذّر فتح الخرائط", Toast.LENGTH_LONG).show() }
    }

    private fun details(l: Lesson) {
        val phones = listOf(l.phone, l.phone2).filter { it.isNotBlank() }.joinToString("، ")
        val info = "المادة: ${l.subject}\nالموعد: ${whenText(l)}\nالمدة: ${l.durMin} دقيقة\nالهاتف: $phones\nالعنوان: ${l.address}" +
            (if (l.hasTime && l.rem > 0) "\nالتنبيه: قبل ${human(l.rem)}" else "") +
            (if (l.map.isNotBlank()) "\nالموقع: محفوظ على الخريطة" else "")
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; layoutDirection = View.LAYOUT_DIRECTION_RTL
            setPadding(dp(20), dp(8), dp(20), 0)
        }
        box.addView(tv(info, 16f))
        lateinit var dlg: AlertDialog
        fun act(t: String, f: () -> Unit) {
            val danger = t == "حذف"
            box.addView(tv(t, 15f, if (danger) C.RED else PRIMARY, true).apply {
                gravity = Gravity.CENTER
                background = shape(if (danger) c("#FDECEA") else c("#E8F1FB"), 14)
                setOnClickListener { dlg.dismiss(); f() }
            }, lp(-1, dp(48)).apply { topMargin = dp(8) })
        }
        for (p in listOf(l.phone, l.phone2)) if (p.isNotBlank()) {
            act("اتصال بـ $p") { startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:$p"))) }
            act("واتساب $p") { openWhatsApp(p) }
        }
        val lvl = AddrParser.parse(l.address).level
        act(if (l.map.isBlank() && lvl.isNotEmpty()) "الموقع على الخريطة ($lvl)" else "الموقع على خرائط جوجل") { openMap(l) }
        act("تعديل") { showForm(l, true) }
        act("مشاركة الموعد (واتساب، تيليجرام، فيسبوك...)") { shareLesson(l) }
        act("نسخ الموعد (بعد أسبوع)") { showForm(l, false) }
        act("حذف") {
            AlertDialog.Builder(this).setMessage("حذف موعد ${l.student}؟")
                .setPositiveButton("حذف") { _, _ ->
                    Alarms.cancel(this, l)
                    Store.save(this, Store.load(this).filter { it.id != l.id })
                    refresh()
                }.setNegativeButton("إلغاء", null).show()
        }
        dlg = AlertDialog.Builder(this).setTitle(l.student)
            .setView(ScrollView(this).apply { addView(box) }).setNegativeButton("إغلاق", null).create()
        dlg.show()
    }

    // ---------- نموذج الموعد (إضافة / تعديل / نسخ) ----------
    private fun askRem(cur: Int, done: (Int) -> Unit) {
        val n = EditText(this).apply { inputType = InputType.TYPE_CLASS_NUMBER; hint = "الرقم" }
        val u = Spinner(this).apply {
            adapter = ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_dropdown_item, listOf("دقيقة", "ساعة", "يوم"))
        }
        when {
            cur <= 0 -> u.setSelection(1)
            cur % 1440 == 0 -> { n.setText("${cur / 1440}"); u.setSelection(2) }
            cur % 60 == 0 -> { n.setText("${cur / 60}"); u.setSelection(1) }
            else -> { n.setText("$cur"); u.setSelection(0) }
        }
        val box = LinearLayout(this).apply {
            layoutDirection = View.LAYOUT_DIRECTION_RTL; setPadding(dp(24), dp(8), dp(24), 0)
            addView(n, lp(0, -2, 1f)); addView(u, lp(0, -2, 1f))
        }
        AlertDialog.Builder(this).setTitle("التنبيه قبل الدرس بـ").setView(box)
            .setPositiveButton("حفظ") { _, _ ->
                done((n.text.toString().toIntOrNull() ?: 0) * intArrayOf(1, 60, 1440)[u.selectedItemPosition])
            }
            .setNeutralButton("بدون تنبيه") { _, _ -> done(0) }.setNegativeButton("إلغاء", null).show()
    }

    private fun showForm(src: Lesson? = null, edit: Boolean = false) {
        var dateMs = dayStartOf(System.currentTimeMillis() + 86400000L)
        var timeMin = 16 * 60          // الافتراضي 4:00 م
        var later = false; var dur = 60; var rem = 60
        if (src != null) {
            val cc = cal(src.start).apply { if (!edit) add(Calendar.DAY_OF_YEAR, 7) }
            dateMs = dayStartOf(cc.timeInMillis); later = !src.hasTime; dur = src.durMin; rem = src.rem
            if (src.hasTime) timeMin = minutesOf(src.start)
        }
        val dlg = Dialog(this, android.R.style.Theme_Material_Light_NoActionBar)
        val name = field("الاسم الكامل", src?.student ?: "")
        val subj = field("مثال: رياضيات", src?.subject ?: "")
        val ph1 = field("55123456", src?.phone ?: "", InputType.TYPE_CLASS_PHONE)
        val ph2 = field("الأم أو الأب (اختياري)", src?.phone2 ?: "", InputType.TYPE_CLASS_PHONE)
        val addr = field("المنطقة، القطعة، الشارع", src?.address ?: "")
        val mapEt = field("رابط Google Maps", src?.map ?: "")
        val locHint = foot("")
        fun updHint() {
            val a = AddrParser.parse(addr.text.toString())
            locHint.text = if (a.level.isEmpty()) "اكتب المنطقة، وإذا أضفت القطعة والشارع تفتح الخريطة على الأدق منهم."
            else "عند فتح الخريطة سيتم الذهاب إلى ${a.level} (${a.summary()}). وإذا وضعت رابط الخريطة فهو الأولوية."
        }
        addr.addTextChangedListener(object : TextWatcher {
            override fun afterTextChanged(s: Editable?) { updHint() }
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
        })
        updHint()
        val dateP = pill(""); val timeP = pill(""); val remP = pill("")
        val durTv = tv("", 16f, C.INK, true)
        val sw = iosSwitch(later)
        val dateBox = LinearLayout(this)
        val remBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val laterNote = foot("سيصلك تنبيه تلقائي قبل 3 أيام وقبل يومين وقبل يوم يذكّرك أن الدرس بدون ساعة محددة.")

        fun upd() {
            dateP.text = fmtLong(dateMs); timeP.text = fmtMin(timeMin)
            durTv.text = "$dur دقيقة"; remP.text = if (rem == 0) "بدون تنبيه" else "قبل ${human(rem)}"
        }
        fun stepBtn(t: String, d: Int) = tv(t, 22f, C.BLUE).apply {
            gravity = Gravity.CENTER; setOnClickListener { dur = (dur + d).coerceIn(30, 600); upd() }
        }
        val stepper = LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL; background = shape(C.FILL, 9)
            addView(stepBtn("−", -30), lp(dp(46), dp(34)))
            addView(View(this@MainActivity).apply { setBackgroundColor(Color.parseColor("#D1D1D6")) }, lp(1, dp(20)))
            addView(stepBtn("+", 30), lp(dp(46), dp(34)))
        }
        val durBox = LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            addView(durTv, lp(-2, -2).apply { marginEnd = dp(12) }); addView(stepper)
        }
        fun rebuild() {
            dateBox.removeAllViews()
            val rows = mutableListOf(row("التاريخ", dateP, false))
            if (!later) rows.add(row("الوقت", timeP, false))
            rows.add(row("تحديد لاحقاً", sw, false))
            rows.add(row("مدة الحصة", durBox, false))
            dateBox.addView(group(*rows.toTypedArray()))
            laterNote.visibility = if (later) View.VISIBLE else View.GONE
            remBox.visibility = if (later) View.GONE else View.VISIBLE
        }
        remBox.addView(sec("التنبيهات")); remBox.addView(group(row("قبل الدرس", remP, false)))
        remBox.addView(foot("يصلك تنبيه قبل الدرس بالمدة اللي تختارها. وكل صباح يصلك ملخص بدروس اليوم (من إعدادات التنبيهات)."))
        upd(); rebuild()

        dateP.setOnClickListener {
            val marks = Store.load(this).map { dayStartOf(it.start) }.toSet()
            pickDate("التاريخ", dateMs, marks, false) { d -> if (d != null) { dateMs = d; upd() } }
        }
        timeP.setOnClickListener { pickTime("الوقت", timeMin) { timeMin = it; upd() } }
        remP.setOnClickListener { askRem(rem) { rem = it; upd() } }
        sw.setOnCheckedChangeListener { _, b -> later = b; sw.post { rebuild() } }

        fun save() {
            if (name.text.isBlank() || subj.text.isBlank()) {
                Toast.makeText(this, "اكتب اسم الطالب والمادة", Toast.LENGTH_SHORT).show(); return
            }
            val start = if (later) dateMs else dateMs + timeMin * 60000L
            if (!later) {
                val skip = if (edit) src!!.id else -1L
                val cf = Store.load(this).firstOrNull {
                    it.hasTime && it.id != skip && it.start < start + dur * 60000L && start < it.start + it.durMin * 60000L
                }
                if (cf != null) {
                    AlertDialog.Builder(this).setTitle("⚠️ تداخل في توقيت الدروس")
                        .setMessage("في درس بنفس الوقت أو خلاله:\n\n${cf.student} - ${cf.subject}\n${fmtDate(cf.start)} · ${fmtTime(cf.start)}\nينتهي ${fmtTime(cf.start + cf.durMin * 60000L)}\n\nغيّر وقت الدرس.")
                        .setPositiveButton("حسناً", null).show()
                    return
                }
            }
            val l = Lesson(if (edit) src!!.id else System.currentTimeMillis(), name.text.toString().trim(),
                subj.text.toString().trim(), ph1.text.toString().trim(), ph2.text.toString().trim(),
                addr.text.toString().trim(), mapEt.text.toString().trim(), start, !later, dur, rem)
            if (edit) Alarms.cancel(this, src!!)
            val all = Store.load(this)
            val idx = all.indexOfFirst { it.id == l.id }
            if (idx >= 0) all[idx] = l else all.add(l)
            Store.save(this, all); Alarms.set(this, l)
            dlg.dismiss(); refresh()
        }

        val body = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(16), 0, dp(16), dp(32)) }
        body.addView(sec("الطالب"))
        body.addView(group(row("اسم الطالب", name, true), row("المادة", subj, true),
            row("هاتف ولي الأمر", ph1, true), row("رقم آخر", ph2, true)))
        body.addView(sec("الموعد")); body.addView(dateBox); body.addView(laterNote); body.addView(remBox)
        body.addView(sec("الموقع"))
        body.addView(group(row("العنوان", addr, true), row("رابط الخريطة", mapEt, true),
            linkRow(R.drawable.ic_clip, "لصق الرابط المنسوخ") {
                val t = getSystemService(ClipboardManager::class.java).primaryClip?.getItemAt(0)?.coerceToText(this)?.toString() ?: ""
                if (t.isNotBlank()) mapEt.setText(t.trim()) else Toast.makeText(this, "ما في شي منسوخ", Toast.LENGTH_SHORT).show()
            },
            linkRow(R.drawable.ic_pin, "فتح خرائط جوجل لاختيار الموقع") {
                try { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=" + Uri.encode(if (addr.text.isBlank()) "" else AddrParser.parse(addr.text.toString()).query())))) }
                catch (e: Exception) {}
            }))
        body.addView(locHint)
        body.addView(tv("حفظ الموعد", 17f, Color.WHITE, true).apply {
            gravity = Gravity.CENTER; background = shape(C.BLUE, 14); setOnClickListener { save() }
        }, lp(-1, dp(52)).apply { topMargin = dp(24) })

        val nav = LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL; minimumHeight = dp(56); setPadding(dp(16), 0, dp(16), 0)
            addView(tv("إلغاء", 17f, C.BLUE).apply { setOnClickListener { dlg.dismiss() } }, lp(0, -2, 1f))
            addView(tv(if (src == null) "موعد جديد" else if (edit) "تعديل الموعد" else "نسخ موعد", 17f, C.INK, true))
            addView(tv("حفظ", 17f, C.BLUE, true).apply { gravity = Gravity.END; setOnClickListener { save() } }, lp(0, -2, 1f))
        }
        dlg.setContentView(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; layoutDirection = View.LAYOUT_DIRECTION_RTL; setBackgroundColor(C.BG)
            addView(nav); addView(ScrollView(this@MainActivity).apply { addView(body) }, lp(-1, 0, 1f))
        })
        dlg.window?.setLayout(-1, -1)
        dlg.window?.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        dlg.show()
    }

    // ---------- الإعدادات والحساب وعن البرنامج ----------
    private fun toast(t: String) = Toast.makeText(this, t, Toast.LENGTH_LONG).show()

    private fun doAuth(em: EditText, pw: EditText, signUp: Boolean, status: TextView, done: () -> Unit) {
        val e = em.text.toString().trim(); val p = pw.text.toString()
        if (e.isEmpty() || p.length < 6) { status.text = "اكتب الإيميل وكلمة سر من 6 أحرف على الأقل"; return }
        status.text = "جارٍ الاتصال..."
        Thread {
            val err = try { Cloud.auth(applicationContext, e, p, signUp) } catch (ex: Exception) { "تعذّر الاتصال بالإنترنت" }
            runOnUiThread {
                if (err != null) status.text = err else { status.text = ""; done(); syncNow(status) }
            }
        }.start()
    }

    private fun syncNow(status: TextView?) {
        status?.text = "جارٍ المزامنة..."
        Thread {
            try {
                val remote = Cloud.pull(applicationContext)
                val list = if (remote == null) emptyList() else Store.fromJson(remote)
                runOnUiThread { status?.text = ""; resolveSync(list) }
            } catch (ex: Exception) {
                runOnUiThread { status?.text = "تعذّرت المزامنة، تأكد من الإنترنت وحاول مرة ثانية" }
            }
        }.start()
    }

    private fun pushLocal(okMsg: String) {
        Thread {
            val ok = try { Cloud.push(applicationContext, Store.toJson(Store.load(applicationContext))); true } catch (e: Exception) { false }
            runOnUiThread { toast(if (ok) okMsg else "تعذّر الرفع، حاول لاحقاً") }
        }.start()
    }

    private fun applyRemote(remote: List<Lesson>, replace: Boolean) {
        val cur = Store.load(this)
        if (replace) cur.forEach { Alarms.cancel(this, it) }
        val merged = if (replace) remote.toMutableList()
        else (cur + remote.filter { r -> cur.none { it.id == r.id } }).toMutableList()
        Store.save(this, merged, false)
        merged.forEach { Alarms.set(this, it) }
        refresh()
    }

    private fun resolveSync(remote: List<Lesson>) {
        val local = Store.load(this)
        fun key(l: List<Lesson>) = Store.toJson(l.sortedBy { it.id })
        when {
            remote.isEmpty() && local.isEmpty() -> toast("ما في مواعيد للمزامنة بعد")
            remote.isEmpty() -> pushLocal("تم رفع مواعيدك إلى حسابك ✅")
            local.isEmpty() -> { applyRemote(remote, true); toast("تم استرجاع ${remote.size} موعد من حسابك ✅") }
            key(local) == key(remote) -> toast("كل شي متزامن ✅")
            else -> AlertDialog.Builder(this).setTitle("المواعيد على الجوال تختلف عن حسابك")
                .setMessage("اختر كيف تريد المزامنة:")
                .setPositiveButton("دمج الاثنين") { _, _ -> applyRemote(remote, false); pushLocal("تم الدمج والرفع ✅") }
                .setNegativeButton("اعتماد الحساب") { _, _ -> applyRemote(remote, true); toast("تم تحديث الجوال من حسابك ✅") }
                .setNeutralButton("اعتماد الجوال") { _, _ -> pushLocal("تم رفع مواعيد الجوال ✅") }.show()
        }
    }

    private fun showSettings() {
        val dlg = Dialog(this, android.R.style.Theme_Material_Light_NoActionBar)
        var on = Prefs.digestOn(this); var from = Prefs.digestMin(this); var to = Prefs.digestEnd(this)
        fun applyDigest() { Prefs.setDigest(this, on, from, to); Alarms.scheduleDigest(this) }
        val status = foot("")
        val accBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }

        fun buildAccount() {
            accBox.removeAllViews()
            accBox.addView(sec("الحساب والمزامنة"))
            if (!Cloud.configured()) {
                accBox.addView(foot("المزامنة غير مفعّلة بعد: أضف رابط Supabase والمفتاح في ملف Config.kt ثم ابنِ البرنامج من جديد."))
            } else if (Cloud.loggedIn(this)) {
                accBox.addView(group(
                    row("الحساب", tv(Cloud.email(this) ?: "", 14f, C.GRAY), false),
                    linkRow(R.drawable.ic_sync, "مزامنة الآن") { syncNow(status) },
                    linkRow(R.drawable.ic_out, "تسجيل الخروج") { Cloud.logout(this); status.text = ""; buildAccount() }))
            } else {
                val em = field("name@example.com", "", InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS)
                val pw = field("6 أحرف على الأقل", "", InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD)
                accBox.addView(group(row("الإيميل", em, true), row("كلمة السر", pw, true),
                    linkRow(R.drawable.ic_user, "تسجيل الدخول") { doAuth(em, pw, false, status) { buildAccount() } },
                    linkRow(R.drawable.ic_plus, "إنشاء حساب جديد") { doAuth(em, pw, true, status) { buildAccount() } }))
            }
            (status.parent as? ViewGroup)?.removeView(status)
            accBox.addView(status)
            if (Cloud.configured())
                accBox.addView(foot("بعد تسجيل الدخول تُحفظ مواعيدك تلقائياً على حسابك، وتفتحها من أي جوال بنفس الإيميل."))
        }
        buildAccount()

        val sw = iosSwitch(on).apply { setOnCheckedChangeListener { _, b -> on = b; applyDigest() } }
        val fromP = pill(fmtMin(from)); val toP = pill(fmtMin(to))
        fromP.setOnClickListener { pickTime("وقت وصول الملخص", from) { from = it; fromP.text = fmtMin(it); applyDigest() } }
        toP.setOnClickListener { pickTime("يحسب الدروس حتى", to) { to = it; toP.text = fmtMin(it); applyDigest() } }
        val prev = Digest.build(this, from, to)
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; background = shape(Color.WHITE, 14); setPadding(dp(16), dp(14), dp(16), dp(14))
            if (prev == null) addView(tv("لا توجد دروس اليوم، فلن يصلك تنبيه.", 15f, C.GRAY))
            else { addView(tv(prev.first, 16f, C.INK, true)); addView(tv(prev.second, 14f, C.GRAY), lp(-2, -2).apply { topMargin = dp(6) }) }
        }

        val body = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(16), 0, dp(16), dp(32)) }
        body.addView(accBox)
        body.addView(sec("ملخص دروس اليوم"))
        body.addView(group(row("تفعيل الملخص", sw, false), row("وقت وصوله", fromP, false), row("يحسب حتى", toP, false)))
        body.addView(foot("كل يوم يصلك تنبيه بعدد دروس اليوم من وقت وصوله حتى الساعة اللي تحددها."))
        body.addView(sec("معاينة تنبيه اليوم")); body.addView(card)

        body.addView(sec("أذونات التنبيهات المنبثقة"))
        val nmg = getSystemService(NotificationManager::class.java)
        fun goTo(i: Intent) { try { startActivity(i) } catch (e: Exception) { toast("تعذّر فتح الإعدادات") } }
        fun mark(ok: Boolean) = if (ok) " ✓" else " (غير مفعّل)"
        val pkg = Uri.parse("package:$packageName")
        body.addView(group(
            linkRow(R.drawable.ic_bell, "السماح بالمنبهات الدقيقة" +
                mark(Build.VERSION.SDK_INT < 31 || getSystemService(AlarmManager::class.java).canScheduleExactAlarms())) {
                if (Build.VERSION.SDK_INT >= 31) goTo(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, pkg))
            },
            linkRow(R.drawable.ic_bell, "السماح بالإشعارات بملء الشاشة (فوق القفل)" +
                mark(Build.VERSION.SDK_INT < 34 || nmg.canUseFullScreenIntent())) {
                if (Build.VERSION.SDK_INT >= 34) goTo(Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, pkg))
            },
            linkRow(R.drawable.ic_bell, "إعدادات إشعارات التطبيق (منبثق وصوت)") {
                goTo(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, packageName))
            },
            linkRow(R.drawable.ic_bell, "استثناء من توفير البطارية") {
                goTo(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
            }))
        body.addView(foot("فعّل الخيارات الأربعة لتظهر التنبيهات على الشاشة وفوق القفل. بعض الجوالات تحتاج أيضاً السماح بـ«الظهور فوق التطبيقات»."))

        body.addView(sec("عن البرنامج"))
        body.addView(group(
            row("الإصدار", tv(try { packageManager.getPackageInfo(packageName, 0).versionName ?: "" } catch (e: Exception) { "" }, 15f, C.GRAY), false),
            linkRow(R.drawable.ic_mail, "المطوّر: ${Config.DEV_EMAIL}") {
                try {
                    startActivity(Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:${Config.DEV_EMAIL}"))
                        .putExtra(Intent.EXTRA_SUBJECT, "مقترح لتطبيق مواعيد الدروس"))
                } catch (e: Exception) { toast("ما في تطبيق إيميل على الجوال") }
            },
            linkRow(R.drawable.ic_heart, "دعم المطوّر عبر PayPal") {
                try {
                    startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(
                        "https://www.paypal.com/cgi-bin/webscr?cmd=_donations&business=" + Uri.encode(Config.DEV_EMAIL) + "&currency_code=USD")))
                } catch (e: Exception) { toast("تعذّر فتح الرابط") }
            },
            linkRow(R.drawable.ic_clip, "نسخ إيميل PayPal") {
                getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("email", Config.DEV_EMAIL))
                toast("تم نسخ الإيميل")
            }))
        body.addView(foot("لأي مقترح أو ملاحظة راسلني على الإيميل أعلاه. التبرع اختياري تماماً، وشكراً لدعمك."))

        val nav = LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL; minimumHeight = dp(56); setPadding(dp(16), 0, dp(16), 0)
            addView(Space(this@MainActivity), lp(0, 1, 1f))
            addView(tv("الإعدادات", 17f, C.INK, true))
            addView(tv("تم", 17f, C.BLUE, true).apply { gravity = Gravity.END; setOnClickListener { dlg.dismiss() } }, lp(0, -2, 1f))
        }
        dlg.setContentView(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; layoutDirection = View.LAYOUT_DIRECTION_RTL; setBackgroundColor(C.BG)
            addView(nav); addView(ScrollView(this@MainActivity).apply { addView(body) }, lp(-1, 0, 1f))
        })
        dlg.window?.setLayout(-1, -1)
        dlg.window?.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        dlg.show()
    }

    // ---------- مشاركة موعد واستقباله ----------
    private fun shareLesson(l: Lesson) {
        startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain")
            .putExtra(Intent.EXTRA_TEXT, Share.text(l)), "مشاركة الموعد"))
    }

    // موعد وصل عبر رابط أو عبر "مشاركة" نص إلى التطبيق
    private fun handleShared(i: Intent?) {
        if (i == null) return
        val code = when (i.action) {
            Intent.ACTION_VIEW -> i.data?.let { it.getQueryParameter("d") ?: Share.find(it.toString()) }
            Intent.ACTION_SEND -> Share.find(i.getStringExtra(Intent.EXTRA_TEXT))
            else -> null
        } ?: return
        i.action = Intent.ACTION_MAIN
        askImport(code)
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) checkClipboard()
    }

    // إذا نسخ المستلم الرسالة ثم فتح التطبيق، يعرض عليه إضافة الموعد
    private fun checkClipboard() {
        val t = try {
            getSystemService(ClipboardManager::class.java).primaryClip?.getItemAt(0)?.coerceToText(this)?.toString()
        } catch (e: Exception) { null }
        val code = Share.find(t) ?: return
        if (getSharedPreferences("share", 0).getString("last", "") == code) return
        askImport(code)
    }

    private fun askImport(code: String) {
        getSharedPreferences("share", 0).edit().putString("last", code).apply()
        val l = Share.decode(code) ?: run { toast("كود الموعد غير صالح"); return }
        val all = Store.load(this)
        if (all.any { it.student == l.student && it.subject == l.subject && it.start == l.start }) {
            toast("هذا الموعد موجود عندك مسبقاً"); return
        }
        val cf = if (l.hasTime) all.firstOrNull {
            it.hasTime && it.start < l.start + l.durMin * 60000L && l.start < it.start + it.durMin * 60000L
        } else null
        val phones = listOf(l.phone, l.phone2).filter { it.isNotBlank() }.joinToString("، ")
        val msg = "الطالب: ${l.student}\nالمادة: ${l.subject}\nالموعد: ${whenText(l)}\nالمدة: ${l.durMin} دقيقة" +
            (if (phones.isNotEmpty()) "\nالهاتف: $phones" else "") +
            (if (l.address.isNotBlank()) "\nالعنوان: ${l.address}" else "") +
            (if (cf != null) "\n\n⚠️ يتداخل مع درس ${cf.student} (${fmtTime(cf.start)})" else "")
        AlertDialog.Builder(this).setTitle("موعد مُرسل إليك").setMessage(msg)
            .setPositiveButton(if (cf != null) "إضافة رغم التداخل" else "إضافة") { _, _ ->
                Store.save(this, Store.load(this).apply { add(l) })
                Alarms.set(this, l); refresh(); toast("تمت إضافة الموعد ✅")
            }.setNegativeButton("إلغاء", null).show()
    }

    private fun firstRunPermissions() {
        val sp = getSharedPreferences("settings", 0)
        if (sp.getBoolean("perm73", false)) return
        sp.edit().putBoolean("perm73", true).apply()
        AlertDialog.Builder(this).setTitle("تفعيل التنبيهات المنبثقة")
            .setMessage("لتظهر التنبيهات على الشاشة وفوق القفل، افتح الإعدادات ← «أذونات التنبيهات المنبثقة» وفعّل الخيارات الأربعة.")
            .setPositiveButton("فتح الإعدادات") { _, _ -> showSettings() }.setNegativeButton("لاحقاً", null).show()
    }

    // ---------- النسخ الاحتياطي ----------
    private fun backupMenu() {
        AlertDialog.Builder(this).setTitle("النسخ الاحتياطي").setItems(arrayOf(
            "حفظ نسخة في ملف", "مشاركة النسخة (واتساب / تيليجرام ...)", "استرجاع من ملف", "استرجاع من نص منسوخ"
        )) { _, i ->
            when (i) {
                0 -> startActivityForResult(Intent(Intent.ACTION_CREATE_DOCUMENT)
                    .addCategory(Intent.CATEGORY_OPENABLE).setType("application/json")
                    .putExtra(Intent.EXTRA_TITLE, "lessons-backup-" +
                        SimpleDateFormat("yyyyMMdd", Locale.ENGLISH).format(Date()) + ".json"), 11)
                1 -> startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain")
                    .putExtra(Intent.EXTRA_TEXT, Store.toJson(Store.load(this))), "مشاركة النسخة"))
                2 -> startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT)
                    .addCategory(Intent.CATEGORY_OPENABLE).setType("*/*"), 12)
                3 -> {
                    val cm = getSystemService(ClipboardManager::class.java)
                    importJson(cm.primaryClip?.getItemAt(0)?.coerceToText(this)?.toString() ?: "")
                }
                else -> {}
            }
        }.show()
    }

    override fun onActivityResult(req: Int, res: Int, data: Intent?) {
        super.onActivityResult(req, res, data)
        val uri = data?.data
        if (res != RESULT_OK || uri == null) return
        try {
            if (req == 11) {
                contentResolver.openOutputStream(uri)?.use { it.write(Store.toJson(Store.load(this)).toByteArray()) }
                Toast.makeText(this, "تم حفظ النسخة ✅", Toast.LENGTH_LONG).show()
            } else if (req == 12) {
                importJson(contentResolver.openInputStream(uri)?.use { String(it.readBytes()) } ?: "")
            }
        } catch (e: Exception) {
            Toast.makeText(this, "تعذّرت العملية", Toast.LENGTH_LONG).show()
        }
    }

    // يضيف المواعيد غير الموجودة فقط (لا يحذف ولا يكرر)
    private fun importJson(text: String) {
        try {
            val cur = Store.load(this)
            val ids = cur.map { it.id }.toSet()
            val add = Store.fromJson(text.trim()).filter { it.id !in ids }
            cur.addAll(add)
            Store.save(this, cur)
            add.forEach { Alarms.set(this, it) }
            refresh()
            Toast.makeText(this, "تم استرجاع ${add.size} موعد ✅", Toast.LENGTH_LONG).show()
        } catch (e: Exception) {
            Toast.makeText(this, "النص أو الملف غير صالح", Toast.LENGTH_LONG).show()
        }
    }
}
