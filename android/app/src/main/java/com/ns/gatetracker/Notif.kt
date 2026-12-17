package com.ns.gatetracker

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent

object Notif {
    const val TIMER_ID = 1
    const val TIMER_DONE_ID = 2
    const val REMIND_ID = 3
    const val CH_REMIND = "remind"
    const val CH_TIMER = "timer"
    const val CH_DONE = "timer_done"

    private fun nm(c: Context) = c.getSystemService(NotificationManager::class.java)

    fun channels(c: Context) {
        val m = nm(c)
        m.createNotificationChannel(NotificationChannel(CH_REMIND, "Study reminders",
            NotificationManager.IMPORTANCE_HIGH).apply { description = "Today's plan, revisions due, check-in" })
        m.createNotificationChannel(NotificationChannel(CH_TIMER, "Focus timer running",
            NotificationManager.IMPORTANCE_LOW).apply { description = "Shows the time left" })
        m.createNotificationChannel(NotificationChannel(CH_DONE, "Focus timer finished",
            NotificationManager.IMPORTANCE_HIGH).apply {
            description = "When a focus or break ends"
            enableVibration(true)
            vibrationPattern = longArrayOf(0, 400, 200, 400)
        })
    }

    fun openApp(c: Context, req: Int, tab: String = ""): PendingIntent {
        val i = Intent(c, MainActivity::class.java)
            .putExtra("open", tab)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        return PendingIntent.getActivity(c, req, i,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    }

    fun builder(c: Context, ch: String) =
        Notification.Builder(c, ch).setSmallIcon(R.drawable.ic_stat).setColor(0xFFEB1C24.toInt())

    fun remind(c: Context, id: Int, title: String, text: String, tab: String) {
        val n = builder(c, CH_REMIND)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(Notification.BigTextStyle().bigText(text))
            .setAutoCancel(true)
            .setContentIntent(openApp(c, 100 + id, tab))
            .build()
        nm(c).notify(REMIND_ID + id, n)
    }

    fun timerDone(c: Context, title: String, text: String) {
        val n = builder(c, CH_DONE)
            .setContentTitle(title)
            .setContentText(text)
            .setAutoCancel(true)
            .setCategory(Notification.CATEGORY_ALARM)
            .setContentIntent(openApp(c, 20, "focus"))
            .build()
        nm(c).notify(TIMER_DONE_ID, n)
    }
}
