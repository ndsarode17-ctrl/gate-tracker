package com.ns.gatetracker

import android.app.Notification
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager

/**
 * Pomodoro timer that keeps running with the screen off.
 * Focus ends -> logs the session and starts the break. Break ends -> done.
 */
class TimerService : Service() {
    private val handler = Handler(Looper.getMainLooper())
    private var wake: PowerManager.WakeLock? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACT_STOP -> { finish(); return START_NOT_STICKY }
            ACT_START -> {
                val p = Store.timerPrefs(this)
                p.edit()
                    .putInt("focus", intent.getIntExtra("focus", 25))
                    .putInt("brk", intent.getIntExtra("brk", 5))
                    .putString("subject", intent.getStringExtra("subject") ?: "")
                    .apply()
                begin("focus", intent.getIntExtra("focus", 25))
            }
            else -> {
                // Restarted by the system: carry on if time is left
                val p = Store.timerPrefs(this)
                val end = p.getLong("endAt", 0)
                if (end > System.currentTimeMillis()) resume() else finish()
            }
        }
        return START_STICKY
    }

    private fun begin(kind: String, minutes: Int) {
        val end = System.currentTimeMillis() + minutes * 60_000L
        Store.timerPrefs(this).edit().putString("kind", kind).putLong("endAt", end)
            .putInt("len", minutes).putBoolean("running", true).apply()
        resume()
    }

    private fun resume() {
        val p = Store.timerPrefs(this)
        val end = p.getLong("endAt", 0)
        val kind = p.getString("kind", "focus") ?: "focus"
        val subject = p.getString("subject", "") ?: ""
        startForeground(Notif.TIMER_ID, ongoing(kind, subject, end))
        wake?.let { if (it.isHeld) it.release() }
        wake = (getSystemService(Context.POWER_SERVICE) as PowerManager)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "gatetracker:timer").apply {
                acquire(end - System.currentTimeMillis() + 10_000)
            }
        handler.removeCallbacksAndMessages(null)
        handler.postDelayed({ onEnd() }, maxOf(0, end - System.currentTimeMillis()))
        handler.postDelayed(refresh, 30_000)
    }

    /** Moves the progress bar along; the countdown itself is drawn by the system. */
    private val refresh: Runnable = object : Runnable {
        override fun run() {
            val p = Store.timerPrefs(this@TimerService)
            val end = p.getLong("endAt", 0)
            if (!p.getBoolean("running", false) || end <= System.currentTimeMillis()) return
            getSystemService(android.app.NotificationManager::class.java).notify(Notif.TIMER_ID,
                ongoing(p.getString("kind", "focus") ?: "focus", p.getString("subject", "") ?: "", end))
            handler.postDelayed(this, 30_000)
        }
    }

    private fun onEnd() {
        val p = Store.timerPrefs(this)
        val kind = p.getString("kind", "focus")
        val subject = p.getString("subject", "") ?: ""
        if (kind == "focus") {
            val len = p.getInt("len", 25)
            Store.addPomo(this, subject, len)
            val brk = p.getInt("brk", 5)
            Notif.timerDone(this, "Focus done: $len min of ${subject.ifEmpty { "study" }}",
                "Take a $brk-minute break. Stand up, drink water.")
            begin("break", brk)
        } else {
            Notif.timerDone(this, "Break over", "Ready for the next focus? Open the app to start.")
            finish()
        }
    }

    private fun finish() {
        handler.removeCallbacksAndMessages(null)
        Store.timerPrefs(this).edit().putBoolean("running", false).putLong("endAt", 0).apply()
        wake?.let { if (it.isHeld) it.release() }
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun ongoing(kind: String, subject: String, end: Long): Notification {
        val stop = PendingIntent.getService(this, 31,
            Intent(this, TimerService::class.java).setAction(ACT_STOP), PendingIntent.FLAG_IMMUTABLE)
        val title = if (kind == "focus") "Focus · ${subject.ifEmpty { "Study" }}" else "Break"
        val totalSec = Store.timerPrefs(this).getInt("len", 25) * 60
        val leftSec = ((end - System.currentTimeMillis()) / 1000).toInt().coerceIn(0, totalSec)
        // Ask Android 16+ to promote this to a Live Update (status bar chip + lock screen).
        // Older phones ignore the extra and show a normal notification.
        val extras = android.os.Bundle().apply { putBoolean("android.requestPromotedOngoing", true) }
        return Notif.builder(this, Notif.CH_TIMER)
            .setContentTitle(title)
            .setContentText(if (kind == "focus") "Stay on it. Break comes by itself." else "Stand up, drink water.")
            .setProgress(totalSec, totalSec - leftSec, false)
            .addExtras(extras)
            .setCategory(Notification.CATEGORY_PROGRESS)
            .setUsesChronometer(true)
            .setChronometerCountDown(true)
            .setWhen(end)
            .setShowWhen(true)
            .setOngoing(true)
            .setContentIntent(Notif.openApp(this, 30, "focus"))
            .addAction(Notification.Action.Builder(null, "Stop", stop).build())
            .build()
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        wake?.let { if (it.isHeld) it.release() }
        super.onDestroy()
    }

    companion object {
        const val ACT_START = "start"
        const val ACT_STOP = "stop"

        fun start(c: Context, focus: Int, brk: Int, subject: String) {
            c.startForegroundService(Intent(c, TimerService::class.java).setAction(ACT_START)
                .putExtra("focus", focus).putExtra("brk", brk).putExtra("subject", subject))
        }

        fun stop(c: Context) {
            c.startService(Intent(c, TimerService::class.java).setAction(ACT_STOP))
        }
    }
}
