package com.naveenapps.expensemanager.core.banking

import java.text.SimpleDateFormat
import java.util.Currency
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/** Text helpers shared by the bank parsers. */
object BankText {
    private val invisible = Regex("[\\u200B-\\u200F\\u202A-\\u202E\\u2066-\\u2069\\u0640\\u064B-\\u065F\\uFEFF]")
    private val whitespace = Regex("[\\s\\u00A0\\u202F]+")
    private val truncatedTail = Regex("\\S*(?:\\u2026|\\.{3})\\s*$")
    private val isoCurrencies: Set<String> =
        Currency.getAvailableCurrencies().mapTo(HashSet()) { it.currencyCode }

    // Whole words only: a plain "otp" search also matches the merchant "HOTPOT".
    private val oneTimeCode = Regex(
        "(?i)\\b(?:otp|one[- ]time (?:password|passcode|pin|code)|verification code|security code|" +
            "activation code|login attempt)\\b|\\b[0-9]{4,8} is your\\b|\\bcode(?: is)?:? ?[0-9]{4,8}\\b|" +
            "رمز التحقق|رمز الت[أا]كيد|كلم[ةه] المرور|رمز سري|الرمز السري",
    )

    // "Never share your OTP" is a footer on ordinary alerts, not a password message.
    private val codeWarning = Regex("(?i)\\b(?:never|do not|don't|will not|won't)\\b[^.]*|(?:لا تشارك|لا تفصح)[^.]*")

    /**
     * Collapses spaces, converts Arabic digits and drops a cut-off last word. A shortened
     * preview such as "Avl.Bal AED 118…" must not be read as a balance of 118.
     */
    fun normalize(text: String): String = text
        .replace(invisible, "")
        .map(::asciiDigit).joinToString("")
        .replace(whitespace, " ")
        .trim()
        .replace(truncatedTail, "")
        .trim()

    private fun asciiDigit(char: Char): Char = when (char) {
        in '\u0660'..'\u0669' -> '0' + (char - '\u0660')
        in '\u06F0'..'\u06F9' -> '0' + (char - '\u06F0')
        '\u066B' -> '.'
        '\u066C' -> ','
        else -> char
    }

    fun isOneTimeCode(normalized: String): Boolean =
        oneTimeCode.containsMatchIn(normalized.replace(codeWarning, " "))

    fun isCurrency(code: String): Boolean = code.uppercase(Locale.ENGLISH) in isoCurrencies

    /** Reads "1,234.56", "1234.5", "1.234,56" and "12,50". */
    fun amount(raw: String): Double? {
        val value = raw.trim()
        val dot = value.lastIndexOf('.')
        val comma = value.lastIndexOf(',')
        val plain = when {
            dot >= 0 && comma > dot -> value.replace(".", "").replace(',', '.')
            comma >= 0 && dot < 0 && value.count { it == ',' } == 1 && value.length - comma - 1 in 1..2 ->
                value.replace(',', '.')
            else -> value.replace(",", "")
        }
        return plain.toDoubleOrNull()?.takeIf { it.isFinite() }
    }

    /** Parses [raw] with the first pattern that fits. */
    fun date(raw: String, patterns: List<String>, timeZone: TimeZone): Date? =
        patterns.firstNotNullOfOrNull { pattern ->
            val position = java.text.ParsePosition(0)
            SimpleDateFormat(pattern, Locale.ENGLISH).apply {
                isLenient = false
                this.timeZone = timeZone
            }.parse(raw, position)?.takeIf { position.index == raw.length }
        }
}
