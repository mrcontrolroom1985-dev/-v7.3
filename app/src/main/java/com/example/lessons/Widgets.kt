package com.example.lessons

import android.app.Dialog
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.view.*
import android.widget.*
import java.util.*

object C {
    val BLUE = Color.parseColor("#0A6CE0")
    val INK = Color.parseColor("#1B2430")
    val GRAY = Color.parseColor("#6D6D72")
    val BG = Color.parseColor("#F2F2F7")
    val FILL = Color.parseColor("#EEEEF0")
    val SEP = Color.parseColor("#E5E5EA")
    val GREEN = Color.parseColor("#34C759")
    val RED = Color.parseColor("#B71C1C")
}

fun Context.dp(v: Int) = (v * resources.displayMetrics.density).toInt()
fun lp(w: Int, h: Int, wt: Float = 0f) = LinearLayout.LayoutParams(w, h, wt)

fun Context.shape(col: Int, r: Int, top: Boolean = false) = GradientDrawable().apply {
    setColor(col)
    val x = dp(r).toFloat()
    if (top) cornerRadii = floatArrayOf(x, x, x, x, 0f, 0f, 0f, 0f) else cornerRadius = x
}

fun Context.tv(t: String, sp: Float, col: Int = C.INK, bold: Boolean = false) = TextView(this).apply {
    text = t; textSize = sp; setTextColor(col); if (bold) setTypeface(null, Typeface.BOLD)
}

fun Context.icon(res: Int, col: Int, size: Int) = ImageView(this).apply {
    setImageDrawable(resources.getDrawable(res, theme).mutate().apply { setTint(col) })
    layoutParams = LinearLayout.LayoutParams(dp(size), dp(size))
}

fun Context.pill(t: String, click: () -> Unit = {}) = tv(t, 16f, C.BLUE, true).apply {
    background = shape(C.FILL, 9); setPadding(dp(14), dp(6), dp(14), dp(6)); setOnClickListener { click() }
}

fun Context.field(h: String, v: String, type: Int = 1) = EditText(this).apply {
    this.hint = h; setText(v); setSingleLine(); inputType = type; background = null; textSize = 16f
    setPadding(0, 0, 0, 0)
}

fun Context.sec(t: String) = tv(t, 13f, C.GRAY, true).apply { setPadding(dp(16), dp(20), dp(16), dp(8)) }
fun Context.foot(t: String) = tv(t, 13f, C.GRAY).apply { setPadding(dp(16), dp(8), dp(16), 0) }

fun Context.group(vararg rows: View) = LinearLayout(this).apply {
    orientation = LinearLayout.VERTICAL; background = shape(Color.WHITE, 14)
    rows.forEachIndexed { i, r ->
        addView(r)
        if (i < rows.size - 1)
            addView(View(this@group).apply { setBackgroundColor(C.SEP) }, lp(-1, 1).apply { marginStart = dp(16) })
    }
}

fun Context.row(label: String, content: View, fill: Boolean): View {
    (content.parent as? ViewGroup)?.removeView(content)
    return LinearLayout(this).apply {
        gravity = Gravity.CENTER_VERTICAL; minimumHeight = dp(52); setPadding(dp(16), 0, dp(16), 0)
        addView(tv(label, 16f, C.INK, true), lp(dp(112), -2))
        if (fill) addView(content, lp(0, -2, 1f))
        else { addView(Space(this@row), lp(0, 1, 1f)); addView(content) }
    }
}

fun Context.linkRow(res: Int, text: String, click: () -> Unit) = LinearLayout(this).apply {
    gravity = Gravity.CENTER_VERTICAL; minimumHeight = dp(52); setPadding(dp(16), 0, dp(16), 0)
    addView(icon(res, C.BLUE, 20))
    addView(tv(text, 16f, C.BLUE, true), lp(-2, -2).apply { marginStart = dp(10) })
    setOnClickListener { click() }
}

fun Context.iosSwitch(on: Boolean) = Switch(this).apply {
    isChecked = on
    trackTintList = android.content.res.ColorStateList(
        arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf()), intArrayOf(C.GREEN, Color.parseColor("#D1D1D6")))
    thumbTintList = android.content.res.ColorStateList.valueOf(Color.WHITE)
}

// ---------- ورقة سفلية (Bottom sheet) ----------
fun Context.sheet(content: View): Dialog {
    val d = Dialog(this)
    d.requestWindowFeature(Window.FEATURE_NO_TITLE)
    d.setContentView(LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL; layoutDirection = View.LAYOUT_DIRECTION_RTL
        background = shape(Color.WHITE, 20, true); setPadding(0, 0, 0, dp(24)); addView(content)
    })
    d.window?.apply {
        setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT)); setLayout(-1, -2); setGravity(Gravity.BOTTOM)
    }
    return d
}

fun Context.sheetHeader(title: String, cancel: () -> Unit, ok: () -> Unit) = LinearLayout(this).apply {
    gravity = Gravity.CENTER_VERTICAL; minimumHeight = dp(56); setPadding(dp(20), 0, dp(20), 0)
    addView(tv("إلغاء", 17f, C.BLUE).apply { setOnClickListener { cancel() } }, lp(0, -2, 1f))
    addView(tv(title, 17f, C.INK, true))
    addView(tv("تم", 17f, C.BLUE, true).apply { gravity = Gravity.END; setOnClickListener { ok() } }, lp(0, -2, 1f))
}

// ---------- عجلة اختيار بشكل iOS ----------
class Wheel(c: Context, private val items: List<String>, start: Int) : ScrollView(c) {
    private val h = (36 * c.resources.displayMetrics.density).toInt()
    private val rows = ArrayList<TextView>()
    var index = start
    private val settle = object : Runnable {
        var last = Int.MIN_VALUE
        override fun run() { if (scrollY == last) snap() else { last = scrollY; postDelayed(this, 70) } }
    }

    init {
        isVerticalScrollBarEnabled = false; overScrollMode = OVER_SCROLL_NEVER
        val box = LinearLayout(c).apply { orientation = LinearLayout.VERTICAL }
        fun row(t: String) = TextView(c).apply {
            text = t; textSize = 22f; gravity = Gravity.CENTER; setTextColor(Color.BLACK)
            layoutParams = LinearLayout.LayoutParams(-1, h)
        }
        repeat(2) { box.addView(row("")) }
        items.forEach { val r = row(it); rows.add(r); box.addView(r) }
        repeat(2) { box.addView(row("")) }
        addView(box)
        post { scrollTo(0, index * h); style() }
    }

    private fun style() {
        val center = scrollY / h.toFloat()
        rows.forEachIndexed { i, r ->
            val d = Math.abs(i - center)
            r.alpha = if (d < 0.5f) 1f else if (d < 1.5f) 0.55f else 0.28f
            r.setTypeface(null, if (d < 0.5f) Typeface.BOLD else Typeface.NORMAL)
        }
    }

    override fun onScrollChanged(l: Int, t: Int, ol: Int, ot: Int) { super.onScrollChanged(l, t, ol, ot); style() }

    private fun snap() {
        val i = Math.round(scrollY / h.toFloat()).coerceIn(0, items.size - 1)
        index = i; smoothScrollTo(0, i * h)
    }

    override fun onTouchEvent(ev: MotionEvent): Boolean {
        val r = super.onTouchEvent(ev)
        if (ev.actionMasked == MotionEvent.ACTION_UP || ev.actionMasked == MotionEvent.ACTION_CANCEL) {
            removeCallbacks(settle); settle.last = Int.MIN_VALUE; postDelayed(settle, 70)
        }
        return r
    }

    override fun onMeasure(w: Int, hh: Int) { super.onMeasure(w, MeasureSpec.makeMeasureSpec(h * 5, MeasureSpec.EXACTLY)) }
}

// ---------- اختيار الوقت: ساعة / دقائق / ص م ----------
fun Context.pickTime(title: String, initMin: Int, onDone: (Int) -> Unit) {
    val h24 = initMin / 60
    val wH = Wheel(this, (1..12).map { "$it" }, (if (h24 % 12 == 0) 12 else h24 % 12) - 1)
    val wM = Wheel(this, (0..59).map { String.format(Locale.ENGLISH, "%02d", it) }, initMin % 60)
    val wA = Wheel(this, listOf("ص", "م"), if (h24 >= 12) 1 else 0)
    lateinit var dlg: Dialog
    val wheels = LinearLayout(this).apply {
        layoutDirection = View.LAYOUT_DIRECTION_LTR; gravity = Gravity.CENTER
        addView(wH, lp(dp(84), -2)); addView(wM, lp(dp(84), -2)); addView(wA, lp(dp(84), -2))
    }
    val area = FrameLayout(this).apply {
        addView(View(this@pickTime).apply { background = shape(C.FILL, 10) },
            FrameLayout.LayoutParams(-1, dp(36), Gravity.CENTER_VERTICAL).apply { marginStart = dp(20); marginEnd = dp(20) })
        addView(wheels, FrameLayout.LayoutParams(-1, dp(180)))
    }
    val col = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        addView(sheetHeader(title, { dlg.dismiss() }, {
            val h = ((wH.index + 1) % 12) + (if (wA.index == 1) 12 else 0)
            onDone(h * 60 + wM.index); dlg.dismiss()
        }))
        addView(area, lp(-1, dp(180)).apply { topMargin = dp(8) })
    }
    dlg = sheet(col); dlg.show()
}

// ---------- اختيار التاريخ: تقويم شهري بشكل iOS ----------
fun Context.pickDate(title: String, init: Long?, marks: Set<Long>, canClear: Boolean, onDone: (Long?) -> Unit) {
    val today = dayStartOf(System.currentTimeMillis())
    var sel: Long? = init
    val view = cal(init ?: today).apply { set(Calendar.DAY_OF_MONTH, 1) }
    lateinit var dlg: Dialog
    val monthTv = tv("", 18f, C.INK, true).apply { gravity = Gravity.CENTER }
    val grid = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(12), 0, dp(12), 0) }

    fun render() {
        monthTv.text = "${MONTHS[view[Calendar.MONTH]]} ${view[Calendar.YEAR]}"
        grid.removeAllViews()
        grid.addView(LinearLayout(this).apply {
            DAYS_SHORT.forEach { addView(tv(it, 13f, C.GRAY, true).apply { gravity = Gravity.CENTER }, lp(0, dp(32), 1f)) }
        })
        val offset = view[Calendar.DAY_OF_WEEK] - 1
        val total = view.getActualMaximum(Calendar.DAY_OF_MONTH)
        var day = 1 - offset
        repeat(6) {
            val row = LinearLayout(this)
            repeat(7) {
                val cell = FrameLayout(this)
                if (day in 1..total) {
                    val t = (view.clone() as Calendar).apply {
                        set(Calendar.DAY_OF_MONTH, day); set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0)
                        set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
                    }.timeInMillis
                    val isSel = t == sel
                    if (isSel) cell.addView(View(this).apply {
                        background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(C.BLUE) }
                    }, FrameLayout.LayoutParams(dp(42), dp(42), Gravity.CENTER))
                    val col = if (isSel) Color.WHITE else if (t == today) C.BLUE else C.INK
                    cell.addView(tv("$day", 19f, col, isSel || t == today).apply { gravity = Gravity.CENTER },
                        FrameLayout.LayoutParams(-1, -1))
                    if (!isSel && marks.contains(t)) cell.addView(View(this).apply {
                        background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(Color.parseColor("#C7C7CC")) }
                    }, FrameLayout.LayoutParams(dp(5), dp(5), Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL).apply { bottomMargin = dp(3) })
                    cell.setOnClickListener { sel = t; render() }
                }
                day++
                row.addView(cell, lp(0, dp(46), 1f))
            }
            grid.addView(row)
        }
    }

    fun arrow(res: Int, delta: Int) = icon(res, C.BLUE, 22).apply {
        setPadding(dp(8), dp(8), dp(8), dp(8))
        setOnClickListener { view.add(Calendar.MONTH, delta); render() }
    }
    val bar = LinearLayout(this).apply {
        gravity = Gravity.CENTER_VERTICAL; setPadding(dp(12), dp(10), dp(12), dp(4))
        addView(arrow(R.drawable.ic_chv_r, -1), lp(dp(40), dp(40)))
        addView(monthTv, lp(0, -2, 1f))
        addView(arrow(R.drawable.ic_chv_l, 1), lp(dp(40), dp(40)))
    }
    val col = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        addView(sheetHeader(title, { dlg.dismiss() }, { onDone(sel); dlg.dismiss() }))
        addView(bar); addView(grid)
        if (canClear) addView(tv("مسح التاريخ", 16f, C.RED, true).apply {
            gravity = Gravity.CENTER; setPadding(0, dp(12), 0, dp(4))
            setOnClickListener { onDone(null); dlg.dismiss() }
        })
    }
    render()
    dlg = sheet(col); dlg.show()
}
