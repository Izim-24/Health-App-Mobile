package com.healthapp.domain.usecase

/** Phone numbers on the emergency card: digits with optional leading "+", spaces, dots or dashes; 3–15 digits. */
object EmergencyPhone {
    private val ALLOWED = Regex("""^\+?[0-9 .\-]+$""")

    fun isValid(phone: String): Boolean {
        val t = phone.trim()
        return ALLOWED.matches(t) && t.count { it.isDigit() } in 3..15
    }

    /** What the dialer gets ("+84912345678"), or null when [phone] is not valid. */
    fun dialNumber(phone: String): String? =
        phone.trim().takeIf(::isValid)?.let { t -> (if (t.startsWith("+")) "+" else "") + t.filter { it.isDigit() } }
}
