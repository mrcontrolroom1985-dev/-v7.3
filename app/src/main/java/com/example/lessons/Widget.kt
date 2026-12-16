package com.example.lessons

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import android.widget.RemoteViewsService
import java.util.*

object WidgetUtil {
    const val REFRESH = "com.example.lessons.REFRESH"

    fun views(c: Context, id: Int): RemoteViews {
        val now = cal(System.currentTimeMillis())
        val rv = RemoteViews(c.packageName, R.layout.widget)
        rv.setTextViewText(R.id.w_date, "${DAYS[now[Calendar.DAY_OF_WEEK] - 1]} ${fmtLong(now.timeInMillis)}")
        rv.setRemoteAdapter(R.id.w_list, Intent(c, WidgetService::class.java).putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id))
        rv.setEmptyView(R.id.w_list, R.id.w_empty)
        val open = Intent(c, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        rv.setPendingIntentTemplate(R.id.w_list,
            PendingIntent.getActivity(c, 0, open, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE))
        rv.setOnClickPendingIntent(R.id.w_head,
            PendingIntent.getActivity(c, 1, Intent(open), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE))
        return rv
    }

    fun refresh(c: Context) {
        val m = AppWidgetManager.getInstance(c)
        val ids = m.getAppWidgetIds(ComponentName(c, WidgetProvider::class.java))
        if (ids.isEmpty()) return
        ids.forEach { m.updateAppWidget(it, views(c, it)) }
        m.notifyAppWidgetViewDataChanged(ids, R.id.w_list)
    }

    // تحديث الويدجت بعد منتصف الليل لينتقل لدروس اليوم الجديد
    fun scheduleMidnight(c: Context) {
        val t = Calendar.getInstance().apply {
            add(Calendar.DAY_OF_YEAR, 1)
            set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 5); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
        }
        val p = PendingIntent.getBroadcast(c, 4242, Intent(c, WidgetProvider::class.java).setAction(REFRESH),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        c.getSystemService(AlarmManager::class.java).setAndAllowWhileIdle(AlarmManager.RTC, t.timeInMillis, p)
    }
}

class WidgetProvider : AppWidgetProvider() {
    override fun onUpdate(c: Context, m: AppWidgetManager, ids: IntArray) {
        ids.forEach { m.updateAppWidget(it, WidgetUtil.views(c, it)) }
        m.notifyAppWidgetViewDataChanged(ids, R.id.w_list)
        WidgetUtil.scheduleMidnight(c)
    }

    override fun onReceive(c: Context, i: Intent) {
        super.onReceive(c, i)
        if (i.action == WidgetUtil.REFRESH) { WidgetUtil.refresh(c); WidgetUtil.scheduleMidnight(c) }
    }
}

class WidgetService : RemoteViewsService() {
    override fun onGetViewFactory(intent: Intent): RemoteViewsFactory = LessonsFactory(applicationContext)
}

// دروس اليوم بالترتيب: المحددة بالساعة أولاً حسب الوقت، ثم الدروس بدون ساعة
class LessonsFactory(private val c: Context) : RemoteViewsService.RemoteViewsFactory {
    private var items = listOf<Lesson>()

    override fun onCreate() {}
    override fun onDestroy() {}

    override fun onDataSetChanged() {
        val day = dayStartOf(System.currentTimeMillis())
        items = Store.load(c).filter { dayStartOf(it.start) == day }
            .sortedWith(compareBy<Lesson>({ !it.hasTime }, { it.start }))
    }

    override fun getCount() = items.size

    override fun getViewAt(p: Int): RemoteViews {
        val l = items[p]
        val past = l.hasTime && l.start + l.durMin * 60000L < System.currentTimeMillis()
        val rv = RemoteViews(c.packageName, R.layout.widget_item)
        rv.setTextViewText(R.id.w_name, l.student)
        rv.setTextViewText(R.id.w_sub, "${l.subject} · ${l.durMin} دقيقة")
        rv.setTextViewText(R.id.w_time, if (l.hasTime) fmtTime(l.start) else "غير محدد")
        rv.setInt(R.id.w_strip, "setBackgroundColor",
            if (past) 0xFFE53935.toInt() else if (!l.hasTime) 0xFF1E88E5.toInt() else 0xFFFB8C00.toInt())
        rv.setTextColor(R.id.w_name, if (past) 0xFF6B7686.toInt() else 0xFF1B2430.toInt())
        rv.setOnClickFillInIntent(R.id.w_item, Intent().putExtra("open", l.id))
        return rv
    }

    override fun getLoadingView(): RemoteViews? = null
    override fun getViewTypeCount() = 1
    override fun getItemId(p: Int) = items[p].id
    override fun hasStableIds() = true
}
