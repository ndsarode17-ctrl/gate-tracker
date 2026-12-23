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
    private fun file() = File(dir(), FILE)

    // ---- model file
    fun status(): String {
        val o = JSONObject().put("size", SIZE).put("gpu", !prefs.getBoolean("cpu", false))
        val mi = ActivityManager.MemoryInfo().also { c.getSystemService(ActivityManager::class.java).getMemoryInfo(it) }
        o.put("ram", mi.totalMem)
        val id = prefs.getLong("dl", -1)
        if (id >= 0) {
            dm.query(DownloadManager.Query().setFilterById(id))?.use { q ->
                if (q.moveToFirst()) {
                    val st = q.getInt(q.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS))
                    val got = q.getLong(q.getColumnIndexOrThrow(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR))
                    val why = q.getInt(q.getColumnIndexOrThrow(DownloadManager.COLUMN_REASON))
                    when (st) {
                        DownloadManager.STATUS_SUCCESSFUL -> prefs.edit().remove("dl").apply()
                        DownloadManager.STATUS_FAILED -> { dm.remove(id); prefs.edit().remove("dl").apply(); return o.put("state", "none").put("error", why).toString() }
                        else -> return o.put("state", if (st == DownloadManager.STATUS_PAUSED) "paused" else "downloading").put("got", got).put("why", why).toString()
                    }
                } else prefs.edit().remove("dl").apply()
            }
        }
        val f = file()
        if (f.exists() && f.length() == SIZE) return o.put("state", "ready").toString()
        if (f.exists() && f.length() > 0) return o.put("state", "none").put("error", "size").toString()
        return o.put("state", "none").toString()
    }
    fun ready(): Boolean = prefs.getLong("dl", -1) < 0 && file().let { it.exists() && it.length() == SIZE } ||
        JSONObject(status()).optString("state") == "ready"

    /** Returns "" when the download started, or what is wrong. */
    fun download(mobileData: Boolean): String {
        val d = dir() ?: return "Phone storage is not available"
        if (d.usableSpace < SIZE + 1_000_000_000L) return "Not enough space. Free about 4 GB first."
        remove()
        val r = DownloadManager.Request(Uri.parse(URL)).setTitle("Offline AI for GATE Tracker")
            .setDescription("One-time download, 2.6 GB").setAllowedOverMetered(mobileData).setAllowedOverRoaming(false)
            .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
            .setDestinationInExternalFilesDir(c, "models", FILE)
        prefs.edit().putLong("dl", dm.enqueue(r)).putBoolean("cpu", false).apply()
        return ""
    }
    fun remove() {
        val id = prefs.getLong("dl", -1); if (id >= 0) dm.remove(id)
        prefs.edit().remove("dl").apply()
        stop(); file().delete()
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
            AiService.DONE -> if (m.arg1 != 200 && gpu()) retryOnCpu() else { current = null; onDone(id, m.arg1, s) }
        }
        true
    })
    private val conn = object : ServiceConnection {
        override fun onServiceConnected(n: ComponentName?, b: IBinder?) { service = Messenger(b); send() }
        override fun onServiceDisconnected(n: ComponentName?) {   // the AI process ended: normal when idle, a crash when it was answering
            service = null
            stop()
            val a = current ?: return
            if (gpu()) retryOnCpu() else { current = null; onDone(a.id, -2, "The phone ran out of memory for the offline AI") }
        }
    }
    private fun gpu() = !prefs.getBoolean("cpu", false)
    private fun retryOnCpu() { prefs.edit().putBoolean("cpu", true).apply(); if (service != null) send() else main.postDelayed({ bind() }, 500) }
    private fun bind() { bound = c.bindService(Intent(c, AiService::class.java), conn, Context.BIND_AUTO_CREATE) }
    private fun send() {
        val a = current ?: return
        try {
            service?.send(Message.obtain(null, AiService.ASK).apply { replyTo = replies
                data = Bundle().apply { putString("id", a.id); putString("req", a.req); putString("model", file().path); putBoolean("gpu", gpu()) } })
        } catch (e: Exception) { service = null; stop(); main.postDelayed({ bind() }, 500) }
    }
    fun ask(id: String, req: String) = main.post {
        if (!ready()) { onDone(id, -3, "not downloaded"); return@post }
        current = Ask(id, req)
        if (service != null) send() else { stop(); bind() }
    }
    fun stop() { if (bound) { bound = false; try { c.unbindService(conn) } catch (e: Exception) {} }; service = null }

    companion object {
        const val FILE = "gemma-4-E2B-it.litertlm"
        const val SIZE = 2588147712L
        const val URL = "https://huggingface.co/litert-community/gemma-4-E2B-it-litert-lm/resolve/6e5c4f1e395deb959c494953478fa5cec4b8008f/gemma-4-E2B-it.litertlm?download=true"

        /** True only when the network really reaches the internet (not just "connected"). */
        fun online(c: Context): Boolean {
            val cm = c.getSystemService(ConnectivityManager::class.java)
            val n = cm.getNetworkCapabilities(cm.activeNetwork ?: return false) ?: return false
            return n.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) && n.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
        }
    }
}
