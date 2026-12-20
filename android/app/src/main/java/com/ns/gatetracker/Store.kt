package com.ns.gatetracker

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/**
 * All study data lives in one JSON file (state.json) that the screens write.
 * The phone side only reads what it needs: blocking rules, today's check-in,
 * the plan text and due revisions for reminders.
 */
object Store {
    const val DEFAULT_START = "2026-12-21"
    const val DEFAULT_LECTURE_APP = "com.unacademyapp"

    private var cache: JSONObject? = null
    private var cacheStamp = -1L

    private fun file(c: Context) = File(c.filesDir, "state.json")

    @Synchronized
    fun read(c: Context): JSONObject {
        val f = file(c)
        if (!f.exists()) return JSONObject()
        val stamp = f.lastModified() * 31 + f.length()
        cache?.let { if (stamp == cacheStamp) return it }
        val o = try { JSONObject(f.readText()) } catch (e: Exception) { JSONObject() }
        cache = o; cacheStamp = stamp
        return o
    }

    @Synchronized
    fun raw(c: Context): String {
        val f = file(c)
        return if (f.exists()) f.readText() else "{}"
    }

    @Synchronized
    fun write(c: Context, json: String) {
        // Write to a temp file first so a crash can never leave half a file
        val tmp = File(c.filesDir, "state.tmp")
        tmp.writeText(json)
        tmp.renameTo(file(c))
        cache = null
    }

    fun settings(c: Context): JSONObject = read(c).optJSONObject("settings") ?: JSONObject()

    fun day(c: Context, date: String): JSONObject =
        read(c).optJSONObject("days")?.optJSONObject(date) ?: JSONObject()

    fun today(): String = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())

    private fun hm(s: String, def: Int): Int = try {
        val (h, m) = s.split(":").map { it.trim().toInt() }
        h * 60 + m
    } catch (e: Exception) { def }

    fun minutesNow(): Int {
        val cal = Calendar.getInstance()
        return cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
    }

    fun lectureApp(c: Context): String =
        settings(c).optString("lectureApp", DEFAULT_LECTURE_APP).ifEmpty { DEFAULT_LECTURE_APP }

    fun blockedApps(c: Context): Set<String> {
        val a = settings(c).optJSONArray("blocked") ?: return emptySet()
        return (0 until a.length()).map { a.optString(it) }.toSet()
    }

    /** True when blocked apps should be stopped right now. */
    fun isLocked(c: Context): Boolean {
        val s = settings(c)
        if (!s.optBoolean("blockOn", true)) return false
        val t = today()
        if (t < s.optString("startDate", DEFAULT_START)) return false
        if (minutesNow() < hm(s.optString("blockFrom", "00:00"), 0)) return false
        return day(c, t).optString("unlocked", "").isEmpty()
    }

    /** Bedtime lock: distracting apps locked between bedFrom and bedTo (crosses midnight). */
    fun isBedtime(c: Context): Boolean {
        val s = settings(c)
        if (!s.optBoolean("bedtimeOn", false)) return false
        val from = hm(s.optString("bedFrom", "22:30"), 22 * 60 + 30)
        val to = hm(s.optString("bedTo", "06:00"), 6 * 60)
        val now = minutesNow()
        return if (from > to) now >= from || now < to else now in from until to
    }

    /** Daily limit in minutes for an app, or 0 for none. */
    fun limitFor(c: Context, pkg: String): Int {
        val m = settings(c).optJSONObject("limits")
        return if (m != null && m.has(pkg)) m.optInt(pkg, 0) else AiLimits.get(c, pkg)
    }

    /** A parachute turns off the limit and bedtime lock for one app until midnight
     *  (or until bedtime ends, if used the evening before). Check-in is still needed. */
    fun parachuteOn(c: Context, pkg: String): Boolean {
        val list = read(c).optJSONArray("parachutes") ?: return false
        val today = today()
        val yest = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(System.currentTimeMillis() - 86400000L))
        val morning = minutesNow() < hm(settings(c).optString("bedTo", "06:00"), 6 * 60)
        for (k in 0 until list.length()) {
            val x = list.optJSONObject(k) ?: continue
            if (x.optString("pkg") != pkg) continue
            val d = x.optString("date")
            if (d == today || (d == yest && morning)) return true
        }
        return false
    }

    /** Why this app should be stopped right now: "bed", "limit", "checkin" or null. */
    fun blockReason(c: Context, pkg: String, usedMin: () -> Int): String? {
        if (Essential.isEssential(c, pkg)) return null
        val blocked = pkg in blockedApps(c)
        val chute = parachuteOn(c, pkg)
        if (blocked && !chute && isBedtime(c)) return "bed"
        val lim = limitFor(c, pkg)
        if (!chute && lim > 0 && usedMin() >= lim) return "limit"
        if (blocked && isLocked(c)) return "checkin"
        return null
    }

    fun reminderTime(c: Context, key: String, def: String): Int = hm(settings(c).optString(key, def), hm(def, 0))

    /** Number of revisions due today or overdue. */
    fun dueCount(c: Context): Int {
        val t = today()
        val topics = read(c).optJSONArray("topics") ?: return 0
        var n = 0
        for (i in 0 until topics.length()) {
            val reviews = topics.optJSONObject(i)?.optJSONArray("reviews") ?: continue
            for (j in 0 until reviews.length()) {
                val r = reviews.optJSONObject(j) ?: continue
                if (!r.optBoolean("done") && r.optString("due") <= t) { n++; break }
            }
        }
        return n
    }

    /** Deadlines due today or in the next 2 days, as one line each. */
    fun deadlinesSoon(c: Context): String {
        val a = read(c).optJSONArray("deadlines") ?: return ""
        val t = today()
        val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val lines = mutableListOf<String>()
        for (i in 0 until a.length()) {
            val d = a.optJSONObject(i) ?: continue
            if (d.optBoolean("done")) continue
            val due = d.optString("due")
            val days = try { ((fmt.parse(due)!!.time - fmt.parse(t)!!.time) / 86_400_000L).toInt() } catch (e: Exception) { continue }
            val whenTxt = when { days < 0 -> "overdue"; days == 0 -> "today"; days == 1 -> "tomorrow"; days == 2 -> "in 2 days"; else -> continue }
            lines.add(d.optString("what") + " · " + whenTxt)
        }
        return lines.joinToString("\n")
    }

    fun planText(c: Context, date: String): String =
        read(c).optJSONObject("planCache")?.optString(date, "") ?: ""

    // ---- small phone-side values (kept out of state.json) ----
    private fun p(c: Context) = c.getSharedPreferences("phone", Context.MODE_PRIVATE)

    /** Secret shared with the Claude study page, used for daily unlock codes. */
    fun secret(c: Context): String {
        var s = p(c).getString("secret", null)
        if (s == null) {
            val chars = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
            val rnd = java.security.SecureRandom()
            s = (1..16).map { chars[rnd.nextInt(chars.length)] }.joinToString("")
            p(c).edit().putString("secret", s).apply()
        }
        return s!!
    }

    /** Finished focus sessions, handed to the screens next time they open. */
    @Synchronized
    fun addPomo(c: Context, subject: String, minutes: Int) {
        val a = JSONArray(p(c).getString("pomos", "[]"))
        a.put(JSONObject().put("date", today()).put("subject", subject).put("min", minutes)
            .put("at", System.currentTimeMillis()))
        p(c).edit().putString("pomos", a.toString()).apply()
    }

    @Synchronized
    fun takePomos(c: Context): String {
        val s = p(c).getString("pomos", "[]") ?: "[]"
        p(c).edit().putString("pomos", "[]").apply()
        return s
    }

    fun timerPrefs(c: Context) = c.getSharedPreferences("timer", Context.MODE_PRIVATE)
}
