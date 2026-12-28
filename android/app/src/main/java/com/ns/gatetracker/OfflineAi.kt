package com.ns.gatetracker

import android.app.ActivityManager
import android.app.DownloadManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.Message
import android.os.Messenger
import org.json.JSONObject
import java.io.File

/** App side of the offline AI: download the model once, then send questions to AiService. */
class OfflineAi(private val c: Context, private val onChunk: (String, String) -> Unit, private val onDone: (String, Int, String) -> Unit) {
    private val prefs = c.getSharedPreferences("offline_ai", Context.MODE_PRIVATE)
    private val dm = c.getSystemService(DownloadManager::class.java)
    private val main = Handler(Looper.getMainLooper())
    private fun dir() = c.getExternalFilesDir("models")
    private class Model(val key: String, val file: String, val size: Long, val url: String)
    private fun model(key: String?) = if (key == "big") BIG else SMALL
    private fun file(m: Model) = File(dir(), m.file)
    private fun whole(m: Model) = !(prefs.getLong("dl", -1) >= 0 && prefs.getString("dlModel", "small") == m.key) && file(m).let { it.exists() && it.length() == m.size }
    /** The model in use: the chosen one if its file is there, else whichever is. */
    private fun active(): Model? = listOf(model(prefs.getString("model", "small")), BIG, SMALL).firstOrNull { whole(it) }

    // ---- model files. The smaller model stays until the bigger one has answered once, so there is always one that works.
    fun status(): String {
        val o = JSONObject().put("gpu", gpu()).put("smallSize", SMALL.size).put("bigSize", BIG.size)
        val mi = ActivityManager.MemoryInfo().also { c.getSystemService(ActivityManager::class.java).getMemoryInfo(it) }
        o.put("ram", mi.totalMem).put("canBig", mi.totalMem > 10_000_000_000L)   // a "12 GB" phone reports a little less
        val id = prefs.getLong("dl", -1); val m = model(prefs.getString("dlModel", "small"))
        if (id >= 0) {
            var found = false
            dm.query(DownloadManager.Query().setFilterById(id))?.use { q ->
                if (q.moveToFirst()) {
                    found = true
                    val st = q.getInt(q.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS))
                    val got = q.getLong(q.getColumnIndexOrThrow(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR))
                    val why = q.getInt(q.getColumnIndexOrThrow(DownloadManager.COLUMN_REASON))
                    when (st) {
                        DownloadManager.STATUS_SUCCESSFUL -> {
                            prefs.edit().remove("dl").apply()
                            if (whole(m)) { prefs.edit().putString("model", m.key).putBoolean("cpu", false).remove("fell").apply(); if (current == null) stop() }
                            else { file(m).delete(); o.put("error", "size") }
                        }
                        DownloadManager.STATUS_FAILED -> { dm.remove(id); prefs.edit().remove("dl").apply(); o.put("error", why) }
                        else -> o.put("dl", JSONObject().put("model", m.key).put("size", m.size).put("got", got).put("why", why)
                            .put("state", if (st == DownloadManager.STATUS_PAUSED) "paused" else "downloading"))
                    }
                }
            }
            if (!found) prefs.edit().remove("dl").apply()
        }
        val a = active()
        o.put("state", if (a != null) "ready" else "none").put("fell", prefs.getBoolean("fell", false))
        o.put("used", listOf(SMALL, BIG).filter { whole(it) }.sumOf { it.size })
        if (a != null) o.put("model", a.key).put("size", a.size)
        return o.toString()
    }
    fun ready(): Boolean { if (prefs.getLong("dl", -1) >= 0) status(); return active() != null }

    /** Returns "" when the download started, or what is wrong. */
    fun download(key: String, mobileData: Boolean): String {
        val d = dir() ?: return "Phone storage is not available"
        val m = model(key)
        cancel()
        if (whole(m)) { prefs.edit().putString("model", m.key).putBoolean("cpu", false).remove("fell").apply(); stop(); return "" }
        file(m).delete()
        if (d.usableSpace < m.size + 1_000_000_000L) return "Not enough space. Free about ${m.size / 1_000_000_000L + 2} GB first."
        val r = DownloadManager.Request(Uri.parse(m.url)).setTitle("Offline AI for GATE Tracker")
            .setDescription("One-time download, %.1f GB".format(m.size / 1e9)).setAllowedOverMetered(mobileData).setAllowedOverRoaming(false)
            .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
            .setDestinationInExternalFilesDir(c, "models", m.file)
        prefs.edit().putLong("dl", dm.enqueue(r)).putString("dlModel", m.key).remove("fell").apply()
        return ""
    }
    /** Stops a download; a model that is already here stays. */
    fun cancel() {
        val id = prefs.getLong("dl", -1); if (id < 0) return
        status(); if (prefs.getLong("dl", -1) < 0) return   // it had just finished
        dm.remove(id); prefs.edit().remove("dl").apply(); file(model(prefs.getString("dlModel", "small"))).delete()
    }
    fun remove() {
        cancel(); stop(); file(SMALL).delete(); file(BIG).delete()
        prefs.edit().remove("model").remove("fell").apply()
    }
    /** The bigger model answered: the smaller one is no longer needed. */
    private fun worked() { if (active() === BIG && prefs.getLong("dl", -1) < 0) file(SMALL).delete() }
    /** The bigger model can't run here: go back to the smaller one if it is still there. */
    private fun fallBack(): Boolean {
        if (active() !== BIG || !whole(SMALL)) return false
        file(BIG).delete(); prefs.edit().putString("model", "small").putBoolean("cpu", false).putBoolean("fell", true).apply(); return true
    }

    // ---- questions
    private class Ask(val id: String, val req: String)
    private var current: Ask? = null
    private var service: Messenger? = null
    private var bound = false
    private val replies = Messenger(Handler(Looper.getMainLooper()) { m ->
        val id = m.data.getString("id") ?: ""; val s = m.data.getString("s") ?: ""
        if (current?.id == id) when (m.what) {
            AiService.CHUNK -> onChunk(id, s)
            AiService.DONE -> if (m.arg1 != 200 && gpu()) retryOnCpu() else if (m.arg1 != 200 && fallBack()) resend() else {
                if (m.arg1 == 200) worked(); current = null; onDone(id, m.arg1, s) }
        }
        true
    })
    private val conn = object : ServiceConnection {
        override fun onServiceConnected(n: ComponentName?, b: IBinder?) { service = Messenger(b); send() }
        override fun onServiceDisconnected(n: ComponentName?) {   // the AI process ended: normal when idle, a crash when it was answering
            service = null
            stop()
            val a = current ?: return
            if (gpu()) retryOnCpu() else if (fallBack()) resend() else { current = null; onDone(a.id, -2, "The phone ran out of memory for the offline AI") }
        }
    }
    private fun gpu() = !prefs.getBoolean("cpu", false)
    private fun retryOnCpu() { prefs.edit().putBoolean("cpu", true).apply(); resend() }
    private fun resend() { if (service != null) send() else main.postDelayed({ bind() }, 500) }
    private fun bind() { bound = c.bindService(Intent(c, AiService::class.java), conn, Context.BIND_AUTO_CREATE) }
    private fun send() {
        val a = current ?: return
        try {
            service?.send(Message.obtain(null, AiService.ASK).apply { replyTo = replies
                data = Bundle().apply { putString("id", a.id); putString("req", a.req); putString("model", file(active() ?: return).path); putBoolean("gpu", gpu()) } })
        } catch (e: Exception) { service = null; stop(); main.postDelayed({ bind() }, 500) }
    }
    fun ask(id: String, req: String) = main.post {
        if (!ready()) { onDone(id, -3, "not downloaded"); return@post }
        current = Ask(id, req)
        if (service != null) send() else { stop(); bind() }
    }
    fun stop() { if (bound) { bound = false; try { c.unbindService(conn) } catch (e: Exception) {} }; service = null }

    companion object {
        private val SMALL = Model("small", "gemma-4-E2B-it.litertlm", 2588147712L,
            "https://huggingface.co/litert-community/gemma-4-E2B-it-litert-lm/resolve/6e5c4f1e395deb959c494953478fa5cec4b8008f/gemma-4-E2B-it.litertlm?download=true")
        private val BIG = Model("big", "gemma-4-E4B-it.litertlm", 3659530240L,
            "https://huggingface.co/litert-community/gemma-4-E4B-it-litert-lm/resolve/f254b5ba6e36f7d89cc7892e268e9877bc20f0a0/gemma-4-E4B-it.litertlm?download=true")

        /** True only when the network really reaches the internet (not just "connected"). */
        fun online(c: Context): Boolean {
            val cm = c.getSystemService(ConnectivityManager::class.java)
            val n = cm.getNetworkCapabilities(cm.activeNetwork ?: return false) ?: return false
            return n.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) && n.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
        }
    }
}
