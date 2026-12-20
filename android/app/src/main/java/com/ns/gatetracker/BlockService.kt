package com.ns.gatetracker

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.view.accessibility.AccessibilityEvent

/**
 * Watches which app comes to the front. If it is one of the blocked apps and
 * today's check-in isn't done, it sends you home and shows the block screen.
 */
class BlockService : AccessibilityService() {
    private var lastShown = 0L

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event?.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        val pkg = event.packageName?.toString() ?: return
        if (pkg == packageName) return
        if (Essential.isEssential(this, pkg)) return   // payments, calls, maps... never blocked
        val lim = Store.limitFor(this, pkg)
        if (pkg !in Store.blockedApps(this) && lim == 0) return
        var used = -1
        val usedMin = { if (used < 0) used = Usage.minutesToday(this, pkg); used }
        if (lim > 0 && !Store.parachuteOn(this, pkg)) warnLimit(pkg, lim, usedMin())
        val reason = Store.blockReason(this, pkg, usedMin) ?: return

        val now = System.currentTimeMillis()
        if (now - lastShown < 1200) return
        lastShown = now

        performGlobalAction(GLOBAL_ACTION_HOME)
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

    override fun onInterrupt() {}

    companion object {
        fun isOn(c: android.content.Context): Boolean {
            val list = android.provider.Settings.Secure.getString(c.contentResolver,
                android.provider.Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES) ?: return false
            return list.split(":").any { it.startsWith(c.packageName + "/") }
        }
    }
}
