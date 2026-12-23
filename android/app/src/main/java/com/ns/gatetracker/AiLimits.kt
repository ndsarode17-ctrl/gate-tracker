package com.ns.gatetracker

import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import org.json.JSONObject
import java.util.Calendar

/**
 * Limits suggested by the app from screen time patterns.
 * Kept in prefs (not state.json) so the web UI can't overwrite them. A manual limit in
 * settings.limits always wins, and setting one by hand removes the AI limit.
 */
object AiLimits {
    private const val OFFER_ID = 950
    private fun p(c: Context) = c.getSharedPreferences("ai", Context.MODE_PRIVATE)

    fun all(c: Context): JSONObject = try { JSONObject(p(c).getString("limits", "{}")!!) } catch (e: Exception) { JSONObject() }
    private fun saveAll(c: Context, o: JSONObject) = p(c).edit().putString("limits", o.toString()).apply()
    fun get(c: Context, pkg: String): Int = all(c).optJSONObject(pkg)?.optInt("min", 0) ?: 0
    fun forget(c: Context, pkg: String) { val o = all(c); o.remove(pkg); saveAll(c, o) }

    /** Undo in Ask: put back the limits as they were. */
    fun restore(c: Context, json: String) { try { saveAll(c, JSONObject(json)) } catch (e: Exception) {} }

    private fun round5(x: Double) = (Math.round(x / 5.0) * 5).toInt()
    private fun label(c: Context, pkg: String) = try {
        c.packageManager.getApplicationLabel(c.packageManager.getApplicationInfo(pkg, 0)).toString()
    } catch (e: Exception) { pkg }

    /** Called with the nightly summary. Tightens AI limits on Mondays and offers at most one new limit. */
    fun nightly(c: Context) {
        if (!Usage.hasAccess(c)) return
        val week = Usage.minutesByApp(c, Usage.dayStart(7), Usage.dayStart(0))
        val today = Store.today()

        // Monday: step each AI limit down toward its goal if last week stayed inside it
        if (Calendar.getInstance().get(Calendar.DAY_OF_WEEK) == Calendar.MONDAY && p(c).getString("tightened", "") != today) {
            val o = all(c)
            for (k in o.keys().asSequence().toList()) {
                val x = o.getJSONObject(k)
                val avg = (week[k] ?: 0) / 7.0
                val min = x.optInt("min"); val goal = x.optInt("goal", min)
                if (min > goal && avg <= min) x.put("min", maxOf(goal, round5(min * 0.85)))
            }
            saveAll(c, o)
            p(c).edit().putString("tightened", today).apply()
        }

        // Offer a limit for the heaviest app with no limit
        val manual = Store.settings(c).optJSONObject("limits") ?: JSONObject()
        val ai = all(c)
        val never = p(c).getStringSet("never", emptySet())!!
        val home = c.packageManager.resolveActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), 0)?.activityInfo?.packageName
        val skip = setOf(c.packageName, home, "com.android.systemui", "android", Store.lectureApp(c),
            "com.anthropic.claude", "com.google.android.dialer", "com.android.settings", "com.google.android.apps.messaging")
        val nowMs = System.currentTimeMillis()
        val best = week.filter { (k, m) ->
            k !in skip && !Essential.isEssential(c, k) && k !in never && !manual.has(k) && !ai.has(k) && m / 7 >= 45 &&
                nowMs - p(c).getLong("nope_$k", 0) > 14L * 86400000
        }.maxByOrNull { it.value } ?: return
        val avg = best.value / 7
        val name = label(c, best.key)
        fun act(a: String, req: Int) = PendingIntent.getBroadcast(c, req,
            Intent(c, LimitActionReceiver::class.java).putExtra("act", a).putExtra("pkg", best.key)
                .putExtra("avg", avg).putExtra("label", name),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val text = "You used $name about ${hm(avg)} a day this week. Set a limit? The app will choose it and lower it slowly."
        val n = Notif.builder(c, Notif.CH_REMIND)
            .setContentTitle("You're using $name a lot")
            .setContentText(text).setStyle(Notification.BigTextStyle().bigText(text))
            .setAutoCancel(true).setContentIntent(Notif.openApp(c, 960, "today"))
            .addAction(Notification.Action.Builder(null, "Yes, set it", act("yes", 951)).build())
            .addAction(Notification.Action.Builder(null, "Not now", act("no", 952)).build())
            .addAction(Notification.Action.Builder(null, "Never for this app", act("never", 953)).build())
            .build()
        c.getSystemService(NotificationManager::class.java).notify(OFFER_ID, n)
    }

    fun hm(m: Int) = if (m >= 60) "${m / 60}h ${m % 60}m" else "$m min"

    /** Pick the limit: Gemini if there's a key, else a simple rule. Returns start, goal, reason. */
    fun choose(c: Context, pkg: String, label: String, avg: Int): Triple<Int, Int, String> {
        var start = maxOf(15, round5(avg * 0.75)); var goal = minOf(start, maxOf(30, round5(avg * 0.4)))
        var why = "It starts at ${hm(start)} and drops a little each Monday you stay inside it, down to ${hm(goal)}."
        val s = Store.settings(c)
        val key = s.optString("geminiKey", "")
        if (key.isEmpty()) return Triple(start, goal, why)
        val days = (0 until 7).map { d ->
            Usage.minutesByApp(c, Usage.dayStart(d + 1), Usage.dayStart(d))[pkg] ?: 0 }.reversed()
        val prompt = "A college student preparing for GATE agreed to a daily limit for the phone app \"$label\". " +
            "Minutes used on each of the last 7 days (oldest first): $days. Lecture target: ${s.optInt("targetMin", 60)} min a day. " +
            "Pick a starting daily limit they can keep (not a shock, usually 60-85% of the average) and a final goal it will step down to (15% each week they keep it). " +
            "Return JSON only: {\"start\": minutes, \"goal\": minutes, \"why\": one short simple-English sentence for the notification}."
        val body = JSONObject().put("contents", org.json.JSONArray().put(JSONObject().put("parts",
            org.json.JSONArray().put(JSONObject().put("text", prompt)))))
            .put("generationConfig", JSONObject().put("responseMimeType", "application/json")
                .put("thinkingConfig", JSONObject().put("thinkingLevel", "minimal"))).toString()
        for (model in listOf(s.optString("geminiModel", "").ifEmpty { "gemini-flash-latest" }, "gemini-2.5-flash")) {
            try {
                val con = java.net.URL("https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent")
                    .openConnection() as java.net.HttpURLConnection
                con.requestMethod = "POST"; con.connectTimeout = 10000; con.readTimeout = 60000; con.doOutput = true
                con.setRequestProperty("Content-Type", "application/json"); con.setRequestProperty("x-goog-api-key", key)
                con.outputStream.use { it.write(body.toByteArray()) }
                if (con.responseCode == 404 || con.responseCode == 400) continue
                if (con.responseCode !in 200..299) break
                val txt = JSONObject(con.inputStream.bufferedReader().readText()).getJSONArray("candidates")
                    .getJSONObject(0).getJSONObject("content").getJSONArray("parts").getJSONObject(0).getString("text")
                val j = JSONObject(txt.substring(txt.indexOf('{'), txt.lastIndexOf('}') + 1))
                val st = j.optInt("start", 0); val gl = j.optInt("goal", 0)
                if (st in 10..avg.coerceAtLeast(15) && gl in 10..st) {
                    start = round5(st.toDouble()).coerceAtLeast(10); goal = round5(gl.toDouble()).coerceIn(10, start)
                    why = j.optString("why", why).take(200)
                }
                break
            } catch (e: Exception) { break }
        }
        return Triple(start, goal, why)
    }

    fun set(c: Context, pkg: String, start: Int, goal: Int) {
        val o = all(c)
        o.put(pkg, JSONObject().put("min", start).put("goal", goal).put("set", Store.today()))
        saveAll(c, o)
    }

    fun nope(c: Context, pkg: String) = p(c).edit().putLong("nope_$pkg", System.currentTimeMillis()).apply()
    fun never(c: Context, pkg: String) {
        val s = HashSet(p(c).getStringSet("never", emptySet())!!); s.add(pkg)
        p(c).edit().putStringSet("never", s).apply()
    }
}

class LimitActionReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        val pkg = i.getStringExtra("pkg") ?: return
        val label = i.getStringExtra("label") ?: pkg
        val nm = c.getSystemService(NotificationManager::class.java)
        nm.cancel(950)
        when (i.getStringExtra("act")) {
            "no" -> AiLimits.nope(c, pkg)
            "never" -> AiLimits.never(c, pkg)
            "yes" -> {
                val pending = goAsync()
                Thread {
                    try {
                        val (start, goal, why) = AiLimits.choose(c, pkg, label, i.getIntExtra("avg", 60))
                        AiLimits.set(c, pkg, start, goal)
                        Notif.remind(c, 951, "Limit set: $label ${AiLimits.hm(start)} a day", why, "settings")
                    } finally { pending.finish() }
                }.start()
            }
        }
    }
}
