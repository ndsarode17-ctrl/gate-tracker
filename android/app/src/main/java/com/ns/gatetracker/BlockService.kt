package com.ns.gatetracker

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.provider.Settings

/**
 * Watches which app is in front (using Usage access, not Accessibility, so payment and
 * bank apps like GPay and YONO don't refuse to work). If it is a blocked app and today's
 * check-in isn't done, it shows the block screen.
 * Needs: Usage access + Display over other apps.
 */
class BlockService : Service() {
    private val h = Handler(Looper.getMainLooper())
    private var lastShown = 0L
    private var lastPkg = ""
    private var lastCheck = 0L

    private val tick = object : Runnable {
        override fun run() {
            try { check() } catch (e: Exception) {}
            val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
            h.postDelayed(this, if (pm.isInteractive) 700 else 3000)
        }
    }

    override fun onBind(i: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CH, "App blocking",
            NotificationManager.IMPORTANCE_MIN).apply { description = "Keeps app blocking running" })
        val n = Notif.builder(this, CH)
            .setContentTitle("App blocking is on")
            .setContentText("Payments, calls and maps are always allowed")
            .setContentIntent(Notif.openApp(this, 960, "today"))
            .setOngoing(true).build()
        if (Build.VERSION.SDK_INT >= 34)
            startForeground(ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        else startForeground(ID, n)
        h.post(tick)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int = START_STICKY

    override fun onDestroy() { h.removeCallbacks(tick); super.onDestroy() }

    /** The app in front right now, from recent usage events (null if nothing changed). */
    private fun foreground(): String? {
        val um = getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
        val now = System.currentTimeMillis()
        val from = if (lastCheck > 0) maxOf(lastCheck - 2000, now - 10 * 60_000L) else now - 10 * 60_000L
        lastCheck = now
        val ev = um.queryEvents(from, now)
        val e = UsageEvents.Event()
        var top: String? = null
        while (ev.hasNextEvent()) {
            ev.getNextEvent(e)
            if (e.eventType == UsageEvents.Event.ACTIVITY_RESUMED) top = e.packageName
        }
        return top
    }

    private fun check() {
        val pkg = foreground() ?: lastPkg
        if (pkg.isEmpty()) return
        val changed = pkg != lastPkg
        lastPkg = pkg
        if (pkg == packageName) return
        if (Essential.isEssential(this, pkg)) return   // payments, calls, maps... never blocked
        val lim = Store.limitFor(this, pkg)
        if (pkg !in Store.blockedApps(this) && lim == 0) return
        var used = -1
        val usedMin = { if (used < 0) used = Usage.minutesToday(this, pkg); used }
        if (changed && lim > 0 && !Store.parachuteOn(this, pkg)) warnLimit(pkg, lim, usedMin())
        val reason = Store.blockReason(this, pkg, usedMin) ?: return

        val now = System.currentTimeMillis()
        if (now - lastShown < 1500) return
        lastShown = now

        val label = try {
            packageManager.getApplicationLabel(packageManager.getApplicationInfo(pkg, 0)).toString()
        } catch (e: Exception) { pkg }
        startActivity(Intent(this, MainActivity::class.java)
            .putExtra("open", "block")
            .putExtra("app", label)
            .putExtra("reason", reason)
            .putExtra("pkg", pkg)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP))
    }

    /** One warning a day per app when 80% of its limit is used. */
    private fun warnLimit(pkg: String, lim: Int, used: Int) {
        if (used < lim * 0.8 || used >= lim) return
        val p = getSharedPreferences("phone", MODE_PRIVATE)
        val key = "warned_" + pkg + "_" + Store.today()
        if (p.getBoolean(key, false)) return
        p.edit().putBoolean(key, true).apply()
        val label = try { packageManager.getApplicationLabel(packageManager.getApplicationInfo(pkg, 0)).toString() } catch (e: Exception) { pkg }
        Notif.remind(this, 900, "$label: $used of $lim min used", "${lim - used} min left today. After that it locks until tomorrow.", "today")
    }

    companion object {
        private const val CH = "blocking"
        private const val ID = 961

        fun canOverlay(c: Context) = Settings.canDrawOverlays(c)

        /** Blocking works when both permissions are given. */
        fun isOn(c: Context): Boolean = Usage.hasAccess(c) && canOverlay(c)

        /** Start the watcher if it can work. Safe to call often. */
        fun start(c: Context) {
            if (!isOn(c)) return
            try { c.startForegroundService(Intent(c, BlockService::class.java)) } catch (e: Exception) {}
        }
    }
}
