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
        if (pkg !in Store.blockedApps(this)) return
        if (!Store.isLocked(this)) return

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
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP))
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
