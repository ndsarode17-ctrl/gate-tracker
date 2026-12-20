package com.ns.gatetracker

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.AlarmClock
import android.provider.MediaStore
import android.provider.Telephony
import android.telecom.TelecomManager

/**
 * Apps that are never blocked or limited: payments, banking, calls, messages,
 * maps, camera, clock and your own apps. Found automatically, nothing to set up.
 * Any app that can pay a UPI link (GPay, PhonePe, Paytm, YONO, bank apps...) counts.
 */
object Essential {
    private val FIXED = setOf(
        // payments and banking
        "com.google.android.apps.nbu.paisa.user",   // Google Pay
        "com.sbi.lotusintouch",                      // SBI YONO
        "com.sbi.upi",                               // BHIM SBI Pay
        "com.sbi.SBIFreedomPlus",                    // YONO Lite
        "com.phonepe.app", "net.one97.paytm", "in.org.npci.upiapp",
        "com.csam.icici.bank.imobile", "com.snapwork.hdfc", "com.msf.kbank.mobile", "com.axis.mobile",
        // calls, messages (other system ones found below; WhatsApp etc. are not included), maps, camera, clock
        "com.google.android.dialer", "com.android.phone", "com.samsung.android.dialer", "com.nothing.dialer",
        "com.google.android.apps.messaging", "com.android.mms", "com.samsung.android.messaging",
        "com.google.android.apps.maps", "com.google.android.deskclock", "com.nothing.camera",
        "com.android.settings", "com.anthropic.claude",
    )

    @Volatile private var cache: Set<String>? = null
    @Volatile private var cachedAt = 0L

    fun isEssential(c: Context, pkg: String): Boolean =
        pkg.startsWith("com.ns.") || pkg in all(c)

    fun all(c: Context): Set<String> {
        val now = System.currentTimeMillis()
        cache?.let { if (now - cachedAt < 10 * 60_000) return it }
        val out = HashSet(FIXED)
        val pm = c.packageManager
        fun handlers(i: Intent, systemOnly: Boolean = true) = try {
            pm.queryIntentActivities(i, 0)
                .filter { !systemOnly || (it.activityInfo.applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_SYSTEM) != 0 }
                .map { it.activityInfo.packageName }
        } catch (e: Exception) { emptyList() }
        // every UPI app on the phone
        out += handlers(Intent(Intent.ACTION_VIEW, Uri.parse("upi://pay?pa=test@upi")), systemOnly = false)
        out += handlers(Intent(Intent.ACTION_DIAL, Uri.parse("tel:100")))
        out += handlers(Intent(MediaStore.ACTION_IMAGE_CAPTURE))
        out += handlers(Intent(AlarmClock.ACTION_SHOW_ALARMS))
        out += handlers(Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=college")))
        try { (c.getSystemService(Context.TELECOM_SERVICE) as TelecomManager).defaultDialerPackage?.let { out += it } } catch (e: Exception) {}
        try { Telephony.Sms.getDefaultSmsPackage(c)?.let { out += it } } catch (e: Exception) {}
        cache = out; cachedAt = now
        return out
    }
}
