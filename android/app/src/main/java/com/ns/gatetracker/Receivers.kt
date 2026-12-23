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
        Triple("summary", "remindSummary", "21:45"),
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
        scheduleCustom(c)
    }

    /** Reminders the user added (via the assistant): once, daily, weekdays or on chosen days. */
    fun scheduleCustom(c: Context) {
        val am = c.getSystemService(AlarmManager::class.java)
        val prefs = c.getSharedPreferences("phone", Context.MODE_PRIVATE)
        // cancel what was scheduled before
        for (code in (prefs.getString("customCodes", "") ?: "").split(",").filter { it.isNotEmpty() }) {
            am.cancel(PendingIntent.getBroadcast(c, code.toInt(), Intent(c, ReminderReceiver::class.java),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
        }
        val list = Store.read(c).optJSONArray("reminders") ?: org.json.JSONArray()
        val codes = mutableListOf<String>()
        for (i in 0 until list.length()) {
            val r = list.optJSONObject(i) ?: continue
            val next = nextFire(r) ?: continue
            val code = 5000 + (r.optString("id").hashCode() and 0x3fff)
            val pi = PendingIntent.getBroadcast(c, code,
                Intent(c, ReminderReceiver::class.java).putExtra("kind", "custom")
                    .putExtra("text", r.optString("text")).putExtra("code", code),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next, pi)
            codes.add(code.toString())
        }
        prefs.edit().putString("customCodes", codes.joinToString(",")).apply()
    }

    private fun nextFire(r: org.json.JSONObject): Long? {
        val (h, m) = try { r.optString("time").split(":").map { it.toInt() } } catch (e: Exception) { return null }
        val repeat = r.optString("repeat", "once")
        val days = r.optJSONArray("days")?.let { a -> (0 until a.length()).map { a.optInt(it) }.toSet() } ?: emptySet()
        val now = System.currentTimeMillis()
        if (repeat == "once") {
            val d = r.optString("date")
            val cal = Calendar.getInstance()
            try {
                val (y, mo, dd) = d.split("-").map { it.toInt() }
                cal.set(y, mo - 1, dd, h, m, 0); cal.set(Calendar.MILLISECOND, 0)
            } catch (e: Exception) { return null }
            return if (cal.timeInMillis > now) cal.timeInMillis else null
        }
        val cal = Calendar.getInstance().apply { set(Calendar.HOUR_OF_DAY, h); set(Calendar.MINUTE, m); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0) }
        for (k in 0..7) {
            if (k > 0) cal.add(Calendar.DAY_OF_YEAR, 1)
            if (cal.timeInMillis <= now) continue
            val dow = cal.get(Calendar.DAY_OF_WEEK) - 1   // 0 = Sunday
            val ok = when (repeat) { "daily" -> true; "weekdays" -> dow in 1..5; "days" -> dow in days; else -> false }
            if (ok) return cal.timeInMillis
        }
        return null
    }
}

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        val s = Store.settings(c)
        val today = Store.today()
        if (i.getStringExtra("kind") != "custom") {
            if (!s.optBoolean("remindersOn", true)) return
            if (today < s.optString("startDate", Store.DEFAULT_START)) return
        }
        val due = Store.dueCount(c)
        val bee = today <= s.optString("beeExam", "2027-01-07")   // BEE steps replace the notes check-in
        val checkedIn = Store.day(c, today).optString("unlocked", "").isNotEmpty()
        if (i.getStringExtra("kind") == "custom") {
            Notif.remind(c, 10 + (i.getIntExtra("code", 0) % 1000), "Reminder", i.getStringExtra("text") ?: "", "today")
            Reminders.scheduleCustom(c)   // set up the next one for repeating reminders
            return
        }
        when (i.getStringExtra("kind")) {
            "morning" -> {
                Store.deadlinesSoon(c).takeIf { it.isNotEmpty() }?.let {
                    Notif.remind(c, 3, "Deadlines coming up", it, "deadlines")
                }
                val plan = Store.planText(c, today).ifEmpty { "Open the app to see today's plan." }
                val extra = if (due > 0) " · $due revision${if (due == 1) "" else "s"} due" else ""
                Notif.remind(c, 0, "Today: $plan", (if (bee) "One BEE step, study time, maths practice" else "Lecture, notes, maths practice") + "$extra.", "today")
            }
            "revision" -> if (due > 0) Notif.remind(c, 1,
                "$due revision${if (due == 1) "" else "s"} due today",
                "Close the book, write it from memory, then check.", "notes")
            "checkin" -> if (!checkedIn) Notif.remind(c, 2, if (bee) "BEE step left today" else "Check in before you sleep",
                if (bee) "Finish one BEE step to unlock your apps and keep the streak." else "Upload today's notes photos to unlock your apps and keep the streak.", "today")
            "summary" -> {
                val w = Store.read(c).optJSONObject("widget") ?: org.json.JSONObject()
                val blocked = Store.blockedApps(c)
                val used = Usage.minutesByApp(c, Usage.dayStart(0), System.currentTimeMillis())
                val distract = used.filterKeys { it in blocked }.values.sum()
                val study = w.optInt("studyMin", 0)
                val chutes = Store.read(c).optJSONArray("parachutes")
                val chuteTxt = (0 until (chutes?.length() ?: 0)).mapNotNull { chutes!!.optJSONObject(it) }
                    .filter { it.optString("date") == today }
                    .joinToString(", ") { it.optString("app") + " (" + it.optString("reason") + ")" }
                val text = "Targets ${w.optInt("done")}/${w.optInt("total", 4)} · study ${study} min · distracting apps ${distract} min" +
                    (if (chuteTxt.isNotEmpty()) "\nParachute used: $chuteTxt" else "") +
                    (w.optString("tomorrow").let { if (it.isNotEmpty()) "\nTomorrow: $it" else "" })
                Notif.remind(c, 4, if (w.optInt("done") >= w.optInt("total", 4)) "Great day. Sleep by 10" else "Today's summary", text, "today")
                try { AiLimits.nightly(c) } catch (e: Exception) {}
            }
        }
    }
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        if (i.action == Intent.ACTION_BOOT_COMPLETED) { Reminders.schedule(c); BlockService.start(c) }
    }
}

class TimerReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) { TimerService.stop(c) }
}
