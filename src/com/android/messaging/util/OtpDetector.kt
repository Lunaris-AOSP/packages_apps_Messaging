/*
 * Copyright (C) 2026 Lunaris AOSP
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.messaging.util

/**
 * High-precision local detector for one-time password (OTP) / verification code SMS messages.
 */
object OtpDetector {
    private const val MAX_OTP_MESSAGE_LENGTH = 420

    private val STRONG_OTP_KEYWORDS =
        Regex(
            """\b(?:otp|one[\s-]?time\s+(?:password|passcode|code|pin)|verification\s+code|security\s+code|auth(?:entication)?\s+code|2fa\s+code|login\s+code|sign[\s-]?in\s+code|confirmation\s+code)\b""",
            RegexOption.IGNORE_CASE,
        )

    private val WEAK_OTP_KEYWORDS =
        Regex(
            """\b(?:passcode|verify\s+your|use\s+code|your\s+code\s+is|code\s+is|enter\s+(?:the\s+)?code|do\s+not\s+share\s+this\s+code)\b""",
            RegexOption.IGNORE_CASE,
        )

    private val TRANSACTION_EXCLUSION =
        Regex(
            """\b(?:debited|credited|account\s+balance|avail(?:able)?\s+bal|statement|invoice|order\s+#|shipped|out\s+for\s+delivery)\b""",
            RegexOption.IGNORE_CASE,
        )

    // Matches 4-8 digit codes (optionally split as 123-456 or G-123456) not preceded by currency
    // symbols or part of a longer number/decimal/date/phone string, while still allowing trailing
    // sentence punctuation (e.g., "Your verification code is 482910.").
    private val CODE_PATTERN =
        Regex("""(?<![\d$€£₹¥/\-+])(?<!\d[.,])(?:G-\d{6}|\d{3}-\d{3}|\d{4,8})(?![\d/\-]|[.,]\d)""")

    private val YEAR_RANGE = 1990..2099

    @JvmStatic
    fun isOtpMessage(text: String?): Boolean {
        if (text.isNullOrBlank() || text.length > MAX_OTP_MESSAGE_LENGTH) return false
        val hasStrong = STRONG_OTP_KEYWORDS.containsMatchIn(text)
        if (!hasStrong) {
            if (!WEAK_OTP_KEYWORDS.containsMatchIn(text)) return false
            if (TRANSACTION_EXCLUSION.containsMatchIn(text)) return false
        }
        return CODE_PATTERN.findAll(text).any { match ->
            val digits = match.value.filter { it.isDigit() }
            if (digits.length == 4) {
                val asInt = digits.toIntOrNull()
                // Avoid mistaking standalone calendar years (e.g., 2026) as OTPs unless other
                // digits exist, while still allowing 4-digit codes outside typical year range.
                asInt == null || asInt !in YEAR_RANGE
            } else {
                digits.length in 4..8
            }
        }
    }
}
