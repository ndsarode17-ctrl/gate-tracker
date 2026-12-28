package com.ns.gatetracker

import android.app.Service
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.HandlerThread
import android.os.IBinder
import android.os.Looper
import android.os.Message
import android.os.Messenger
import org.json.JSONObject

/** Holds the offline model in its own process (":ai"). Frees the memory 3 minutes after the last question. */
class AiService : Service() {
    private lateinit var worker: HandlerThread
    private lateinit var messenger: Messenger
    private var llm: LocalLlm? = null
    private var onGpu = false
    private var path = ""
    private val main = Handler(Looper.getMainLooper())
    private val quit = Runnable { android.os.Process.killProcess(android.os.Process.myPid()) }

    override fun onCreate() {
        super.onCreate()
        worker = HandlerThread("ai").apply { start() }
        messenger = Messenger(Handler(worker.looper) { m -> if (m.what == ASK) ask(m); true })
    }
    override fun onBind(i: Intent?): IBinder = messenger.binder

    private fun ask(m: Message) {
        main.removeCallbacks(quit)
        val d = m.data; val to = m.replyTo; val id = d.getString("id") ?: ""
        fun send(what: Int, code: Int, s: String) {
            try { to.send(Message.obtain(null, what, code, 0).apply { data = Bundle().apply { putString("id", id); putString("s", s) } }) } catch (e: Exception) {}
        }
        try {
            val gpu = d.getBoolean("gpu")
            val model = d.getString("model")!!
            if (llm == null || onGpu != gpu || path != model) {
                llm?.close(); llm = null
                llm = LocalLlm(model, gpu, cacheDir.path); onGpu = gpu; path = model
            }
            send(LOADED, 0, "")
            val out = llm!!.ask(JSONObject(d.getString("req")!!)) { send(CHUNK, 0, it) }
            send(DONE, 200, out.toString())
        } catch (e: Throwable) {
            try { llm?.close() } catch (x: Throwable) {}
            llm = null
            send(DONE, -2, e.javaClass.simpleName + ": " + (e.message ?: ""))
        }
        main.postDelayed(quit, 3 * 60_000L)
    }

    companion object { const val ASK = 1; const val LOADED = 2; const val CHUNK = 3; const val DONE = 4 }
}
