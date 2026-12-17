package com.ns.gatetracker

import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

/**
 * Daily unlock code. The Claude study page makes the same 6 digits from the
 * same secret and the date, so the code only works on the day it was given.
 */
object Codes {
    fun forDate(secret: String, date: String): String {
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(secret.toByteArray(), "HmacSHA256"))
        val h = mac.doFinal(date.toByteArray())
        val n = ((h[0].toInt() and 0x7f) shl 24) or ((h[1].toInt() and 0xff) shl 16) or
                ((h[2].toInt() and 0xff) shl 8) or (h[3].toInt() and 0xff)
        return (n % 1_000_000).toString().padStart(6, '0')
    }
}
