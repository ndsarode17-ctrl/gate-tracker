package com.ns.gatetracker

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews

/** Home screen widget: today's targets, plan and next study block. */
class TargetsWidget : AppWidgetProvider() {
    override fun onUpdate(c: Context, m: AppWidgetManager, ids: IntArray) = draw(c, m, ids)

    companion object {
        fun refresh(c: Context) {
            val m = AppWidgetManager.getInstance(c)
            val ids = m.getAppWidgetIds(ComponentName(c, TargetsWidget::class.java))
            if (ids.isNotEmpty()) draw(c, m, ids)
        }

        private fun draw(c: Context, m: AppWidgetManager, ids: IntArray) {
            val w = Store.read(c).optJSONObject("widget")
            val today = Store.today()
            val fresh = w != null && w.optString("date") == today
            val v = RemoteViews(c.packageName, R.layout.widget_targets)
            v.setTextViewText(R.id.w_targets, if (fresh) "${w!!.optInt("done")}/${w.optInt("total", 4)}" else "–")
            v.setTextViewText(R.id.w_label, if (fresh && w!!.optInt("done") >= w.optInt("total", 4)) "all targets done ✓" else "targets today")
            v.setTextViewText(R.id.w_plan, if (fresh) w!!.optString("plan") else "Open GATE Tracker")
            v.setTextViewText(R.id.w_next, if (fresh) w!!.optString("next") else "")
            val pi = PendingIntent.getActivity(c, 40, Intent(c, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            v.setOnClickPendingIntent(R.id.w_root, pi)
            m.updateAppWidget(ids, v)
        }
    }
}
