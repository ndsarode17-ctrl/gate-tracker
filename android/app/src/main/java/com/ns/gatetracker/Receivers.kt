package com.ns.gatetracker

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import java.util.Calendar

/** Three daily reminders: morning plan, revisions due, evening check-in. */
object Reminders {
    private val kinds = listOf(
        Triple("morning", "remindMorning", "07:30"),
        Triple("revision", "remindRevision", "18:00"),
        Triple("checkin", "remindCheckin", "20:30"),
    )

    fun schedule(c: Context) {
        val am = c.getSystemService(AlarmManager::class.java)
        kinds.forEachIndexed { i, (kind, key, def) ->
            val pi = PendingIntent.getBroadcast(c, 200 + i,
                Intent(c, ReminderReceiver::class.java).putExtra("kind", kind),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            am.cancel(pi)
            val mins = Store.reminderTime(c, key, def)
            val cal = Calendar.getInstance().apply {
                set(Calendar.HOUR_OF_DAY, mins / 60); set(Calendar.MINUTE, mins % 60)
                set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
                if (timeInMillis <= System.currentTimeMillis()) add(Calendar.DAY_OF_YEAR, 1)
            }
            am.setInexactRepeating(AlarmManager.RTC_WAKEUP, cal.timeInMillis, AlarmManager.INTERVAL_DAY, pi)
        }
    }
}

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        val s = Store.settings(c)
        if (!s.optBoolean("remindersOn", true)) return
        val today = Store.today()
        if (today < s.optString("startDate", Store.DEFAULT_START)) return
        val due = Store.dueCount(c)
        val checkedIn = Store.day(c, today).optString("unlocked", "").isNotEmpty()
        when (i.getStringExtra("kind")) {
            "morning" -> {
                Store.deadlinesSoon(c).takeIf { it.isNotEmpty() }?.let {
                    Notif.remind(c, 3, "Deadlines coming up", it, "deadlines")
                }
                val plan = Store.planText(c, today).ifEmpty { "Open the app to see today's plan." }
                val extra = if (due > 0) " · $due revision${if (due == 1) "" else "s"} due" else ""
                Notif.remind(c, 0, "Today: $plan", "Lecture, notes, maths practice$extra.", "today")
            }
            "revision" -> if (due > 0) Notif.remind(c, 1,
                "$due revision${if (due == 1) "" else "s"} due today",
                "Close the book, write it from memory, then check.", "notes")
            "checkin" -> if (!checkedIn) Notif.remind(c, 2, "Check in before you sleep",
                "Upload today's notes photos to unlock your apps and keep the streak.", "today")
        }
    }
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        if (i.action == Intent.ACTION_BOOT_COMPLETED) Reminders.schedule(c)
    }
}

class TimerReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) { TimerService.stop(c) }
}
