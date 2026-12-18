package com.ns.gatetracker

import android.app.AppOpsManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.os.Process
import java.util.Calendar

/** How long an app (the lecture app) has been open today. */
object Usage {
    fun hasAccess(c: Context): Boolean {
        val ops = c.getSystemService(AppOpsManager::class.java)
        val mode = if (android.os.Build.VERSION.SDK_INT >= 29)
            ops.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), c.packageName)
        else @Suppress("DEPRECATION")
            ops.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), c.packageName)
        return mode == AppOpsManager.MODE_ALLOWED
    }

    fun minutesToday(c: Context, pkg: String): Int {
        if (!hasAccess(c)) return -1
        val usm = c.getSystemService(UsageStatsManager::class.java)
        val cal = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
        }
        val start = cal.timeInMillis
        val now = System.currentTimeMillis()
        val events = usm.queryEvents(start, now)
        val e = UsageEvents.Event()
        var openedAt = -1L
        var total = 0L
        var seen = false
        while (events.hasNextEvent()) {
            events.getNextEvent(e)
            if (e.packageName != pkg) continue
            when (e.eventType) {
                UsageEvents.Event.ACTIVITY_RESUMED -> if (openedAt < 0) openedAt = e.timeStamp
                UsageEvents.Event.ACTIVITY_PAUSED, UsageEvents.Event.ACTIVITY_STOPPED -> {
                    // App was already open at midnight
                    if (openedAt < 0 && !seen) openedAt = start
                    if (openedAt >= 0) { total += e.timeStamp - openedAt; openedAt = -1 }
                }
            }
            seen = true
        }
        if (openedAt >= 0) total += now - openedAt
        return (total / 60000).toInt()
    }

    /** Minutes in each app between two times. Uses foreground events, like minutesToday. */
    fun minutesByApp(c: Context, start: Long, end: Long): Map<String, Int> {
        if (!hasAccess(c)) return emptyMap()
        val usm = c.getSystemService(UsageStatsManager::class.java)
        val events = usm.queryEvents(start, end)
        val e = UsageEvents.Event()
        val open = HashMap<String, Long>()
        val total = HashMap<String, Long>()
        val seen = HashSet<String>()
        while (events.hasNextEvent()) {
            events.getNextEvent(e)
            val p = e.packageName ?: continue
            when (e.eventType) {
                UsageEvents.Event.ACTIVITY_RESUMED -> if (p !in open) open[p] = e.timeStamp
                UsageEvents.Event.ACTIVITY_PAUSED, UsageEvents.Event.ACTIVITY_STOPPED -> {
                    val from = open.remove(p) ?: (if (p !in seen) start else null)
                    if (from != null) total[p] = (total[p] ?: 0L) + (e.timeStamp - from)
                }
            }
            seen.add(p)
        }
        for ((p, from) in open) total[p] = (total[p] ?: 0L) + (end - from)
        return total.mapValues { (it.value / 60000).toInt() }.filterValues { it > 0 }
    }

    fun dayStart(daysAgo: Int): Long = Calendar.getInstance().apply {
        set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
        add(Calendar.DAY_OF_YEAR, -daysAgo)
    }.timeInMillis
}
