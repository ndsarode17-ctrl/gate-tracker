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
        return minutesByApp(c, dayStart(0), System.currentTimeMillis())[pkg] ?: 0
    }

    /**
     * Minutes each app was really in use between two times, like Digital Wellbeing:
     * only while the screen is on AND unlocked. So an alarm ringing on the lock screen,
     * or an app left "open" when the screen turned off, no longer counts for hours.
     */
    fun minutesByApp(c: Context, start: Long, end: Long): Map<String, Int> {
        if (!hasAccess(c)) return emptyMap()
        val usm = c.getSystemService(UsageStatsManager::class.java)
        val ON = 15; val OFF = 16; val LOCK = 17; val UNLOCK = 18   // UsageEvents.Event SCREEN_* / KEYGUARD_* (API 28)
        val RES = UsageEvents.Event.ACTIVITY_RESUMED; val PAU = UsageEvents.Event.ACTIVITY_PAUSED; val STO = UsageEvents.Event.ACTIVITY_STOPPED

        // pass 1: state at `start` (screen on? unlocked?) and apps already in front at `start`
        var screenOn: Boolean? = null; var unlocked: Boolean? = null
        val firstSeen = HashSet<String>(); val openAtStart = HashSet<String>()
        run {
            val ev = usm.queryEvents(start, end); val e = UsageEvents.Event()
            while (ev.hasNextEvent()) {
                ev.getNextEvent(e)
                when (e.eventType) {
                    ON -> if (screenOn == null) screenOn = false
                    OFF -> if (screenOn == null) screenOn = true
                    LOCK -> if (unlocked == null) unlocked = true
                    UNLOCK -> if (unlocked == null) unlocked = false
                    RES, PAU, STO -> { val p = e.packageName ?: continue
                        if (firstSeen.add(p) && e.eventType == PAU) openAtStart.add(p) }
                }
            }
        }
        var active = (screenOn ?: true) && (unlocked ?: true)
        var isOn = screenOn ?: true; var isUnlocked = unlocked ?: true

        // pass 2: sessions = app in front while active
        val front = HashMap<String, HashSet<String>>()       // pkg -> resumed activity classes
        for (p in openAtStart) front[p] = hashSetOf("?")
        val since = HashMap<String, Long>()                  // pkg -> counting since
        val total = HashMap<String, Long>()
        fun credit(p: String, t: Long) { val f = since.remove(p) ?: return; if (t > f) total[p] = (total[p] ?: 0L) + (t - f) }
        if (active) for (p in openAtStart) since[p] = start
        val ev = usm.queryEvents(start, end); val e = UsageEvents.Event()
        while (ev.hasNextEvent()) {
            ev.getNextEvent(e)
            val t = e.timeStamp
            when (e.eventType) {
                RES -> { val p = e.packageName ?: continue
                    front.getOrPut(p) { HashSet() }.add(e.className ?: "?")
                    if (active && p !in since) since[p] = t }
                PAU, STO -> { val p = e.packageName ?: continue
                    val set = front[p] ?: continue
                    if (!set.remove(e.className ?: "?")) set.remove("?")
                    if (set.isEmpty()) { front.remove(p); credit(p, t) } }
                ON, OFF, LOCK, UNLOCK -> {
                    when (e.eventType) { ON -> isOn = true; OFF -> isOn = false; LOCK -> isUnlocked = false; UNLOCK -> isUnlocked = true }
                    val now = isOn && isUnlocked
                    if (active && !now) for (p in since.keys.toList()) credit(p, t)
                    if (!active && now) for (p in front.keys) since[p] = t
                    active = now
                }
            }
        }
        for (p in since.keys.toList()) credit(p, end)
        return total.mapValues { (it.value / 60000).toInt() }.filterValues { it > 0 }
    }

    /** Home screens, system UI and background bits: never shown as "apps" in screen time. */
    fun notApps(c: Context): Set<String> {
        val pm = c.packageManager
        val homes = pm.queryIntentActivities(android.content.Intent(android.content.Intent.ACTION_MAIN)
            .addCategory(android.content.Intent.CATEGORY_HOME), 0).map { it.activityInfo.packageName }
        return (homes + listOf(c.packageName, "com.android.systemui", "android", "com.android.permissioncontroller",
            "com.google.android.permissioncontroller", "com.android.intentresolver")).toSet()
    }

    fun dayStart(daysAgo: Int): Long = Calendar.getInstance().apply {
        set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
        add(Calendar.DAY_OF_YEAR, -daysAgo)
    }.timeInMillis
}
