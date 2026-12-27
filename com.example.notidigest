package com.example.notidigest

import android.app.Notification

object OtpFilter {
    private val otpWord = Regex("""\b(otp|one[\s-]?time|verification\s+code|2fa|passcode)\b""", RegexOption.IGNORE_CASE)
    private val digits = Regex("""(?<!\d)\d{4,8}(?!\d)""")

    fun isOtpOrSensitive(title: String?, text: String?, category: String?, visibility: Int): Boolean {
        val msg = "${title.orEmpty()} ${text.orEmpty()}"
        return category == "otp" ||
            visibility == Notification.VISIBILITY_SECRET ||
            (otpWord.containsMatchIn(msg) && digits.containsMatchIn(msg))
    }
}
