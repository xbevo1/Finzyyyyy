package com.naveenapps.expensemanager.automation

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class ParsedTransactionKind {
    INCOME,
    EXPENSE,
    TRANSFER_OUT,
    REFUND,
}

data class ParsedBankNotification(
    val kind: ParsedTransactionKind,
    val amount: Double,
    val currencyCode: String,
    val merchant: String,
    val occurredAt: Date,
    val foreignFeePercent: Double? = null,
    val isPending: Boolean = false,
)

/**
 * Strict, local-only parser for ADCB-style transaction alerts.
 *
 * It intentionally rejects OTPs, promotions, balance-only notices and ambiguous text. Unmatched
 * notifications are discarded immediately and never written to storage.
 */
object BankNotificationParser {

    private val salaryPattern = Regex(
        "(?i)\\bsalary\\s+([A-Z]{3})\\s*([0-9][0-9,]*(?:\\.[0-9]+)?)\\s+has been credited",
    )
    private val cardUsedCurrencyFirstPattern = Regex(
        "(?i)\\bwas used for\\s+([A-Z]{3})\\s*([0-9][0-9,]*(?:\\.[0-9]+)?)",
    )
    private val cardUsedAmountFirstPattern = Regex(
        "(?i)\\bwas used for\\s+([0-9][0-9,]*(?:\\.[0-9]+)?)\\s*([A-Z]{3})\\b",
    )
    private val creditDebitPattern = Regex(
        "(?i)\\b(Cr|Dr)\\.?\\s+transaction of\\s+([A-Z]{3})\\s*([0-9][0-9,]*(?:\\.[0-9]+)?)",
    )
    private val transferPattern = Regex(
        "(?i)\\b([A-Z]{3})\\s*([0-9][0-9,]*(?:\\.[0-9]+)?)\\s+transferred\\b",
    )
    private val refundPattern = Regex(
        "(?i)\\b([A-Z]{3})\\s*([0-9][0-9,]*(?:\\.[0-9]+)?)\\s+has been refunded\\b",
    )
    private val genericCreditedPattern = Regex(
        "(?i)\\b([A-Z]{3})\\s*([0-9][0-9,]*(?:\\.[0-9]+)?)\\b.{0,100}\\bcredited\\b",
    )
    private val genericDeductedPattern = Regex(
        "(?i)\\b([A-Z]{3})\\s*([0-9][0-9,]*(?:\\.[0-9]+)?)\\b.{0,100}\\b(?:deducted|debited)\\b",
    )
    private val feePercentPattern = Regex(
        "(?i)(?:foreign (?:currency|transaction) fee.{0,20}?([0-9]+(?:\\.[0-9]+)?)\\s*%|([0-9]+(?:\\.[0-9]+)?)\\s*%.{0,20}?foreign (?:currency|transaction) fee)",
    )

    private val blockedTerms = listOf(
        "one time password",
        "one-time password",
        "verification code",
        "security code",
        "otp",
        "login attempt",
        "special offer",
        "win ",
    )

    fun parse(text: String, postedAt: Date = Date()): ParsedBankNotification? {
        val normalized = text.replace(Regex("\\s+"), " ").trim()
        if (normalized.isBlank()) return null
        val lower = normalized.lowercase(Locale.ENGLISH)
        if (blockedTerms.any(lower::contains)) return null

        salaryPattern.find(normalized)?.let { match ->
            return ParsedBankNotification(
                kind = ParsedTransactionKind.INCOME,
                amount = match.groupValues[2].toAmount(),
                currencyCode = match.groupValues[1].uppercase(Locale.ENGLISH),
                merchant = "Salary",
                occurredAt = parseOccurredAt(normalized) ?: postedAt,
            )
        }

        refundPattern.find(normalized)?.let { match ->
            return ParsedBankNotification(
                kind = ParsedTransactionKind.REFUND,
                amount = match.groupValues[2].toAmount(),
                currencyCode = match.groupValues[1].uppercase(Locale.ENGLISH),
                merchant = extractRefundMerchant(normalized),
                occurredAt = parseOccurredAt(normalized) ?: postedAt,
                isPending = lower.contains("will be credited"),
            )
        }

        creditDebitPattern.find(normalized)?.let { match ->
            return ParsedBankNotification(
                kind = if (match.groupValues[1].equals("Cr", ignoreCase = true)) {
                    ParsedTransactionKind.INCOME
                } else {
                    ParsedTransactionKind.EXPENSE
                },
                amount = match.groupValues[3].toAmount(),
                currencyCode = match.groupValues[2].uppercase(Locale.ENGLISH),
                merchant = if (match.groupValues[1].equals("Cr", ignoreCase = true)) {
                    "Account credit"
                } else {
                    "Account debit"
                },
                occurredAt = parseOccurredAt(normalized) ?: postedAt,
            )
        }

        transferPattern.find(normalized)?.let { match ->
            val isOutgoing = lower.contains(" from acc") ||
                lower.contains("transfer out") ||
                lower.contains("transferred via")
            return ParsedBankNotification(
                kind = if (isOutgoing) ParsedTransactionKind.TRANSFER_OUT else ParsedTransactionKind.INCOME,
                amount = match.groupValues[2].toAmount(),
                currencyCode = match.groupValues[1].uppercase(Locale.ENGLISH),
                merchant = "Bank transfer",
                occurredAt = parseOccurredAt(normalized) ?: postedAt,
            )
        }

        val cardMatch = cardUsedCurrencyFirstPattern.find(normalized)
        if (cardMatch != null) {
            return ParsedBankNotification(
                kind = ParsedTransactionKind.EXPENSE,
                amount = cardMatch.groupValues[2].toAmount(),
                currencyCode = cardMatch.groupValues[1].uppercase(Locale.ENGLISH),
                merchant = extractCardMerchant(normalized),
                occurredAt = parseOccurredAt(normalized) ?: postedAt,
                foreignFeePercent = extractForeignFeePercent(normalized),
            )
        }

        val amountFirstMatch = cardUsedAmountFirstPattern.find(normalized)
        if (amountFirstMatch != null) {
            return ParsedBankNotification(
                kind = ParsedTransactionKind.EXPENSE,
                amount = amountFirstMatch.groupValues[1].toAmount(),
                currencyCode = amountFirstMatch.groupValues[2].uppercase(Locale.ENGLISH),
                merchant = extractCardMerchant(normalized),
                occurredAt = parseOccurredAt(normalized) ?: postedAt,
                foreignFeePercent = extractForeignFeePercent(normalized),
            )
        }

        genericCreditedPattern.find(normalized)?.let { match ->
            return ParsedBankNotification(
                kind = ParsedTransactionKind.INCOME,
                amount = match.groupValues[2].toAmount(),
                currencyCode = match.groupValues[1].uppercase(Locale.ENGLISH),
                merchant = "Account credit",
                occurredAt = parseOccurredAt(normalized) ?: postedAt,
            )
        }

        genericDeductedPattern.find(normalized)?.let { match ->
            return ParsedBankNotification(
                kind = ParsedTransactionKind.EXPENSE,
                amount = match.groupValues[2].toAmount(),
                currencyCode = match.groupValues[1].uppercase(Locale.ENGLISH),
                merchant = "Account debit",
                occurredAt = parseOccurredAt(normalized) ?: postedAt,
            )
        }

        return null
    }

    private fun extractCardMerchant(text: String): String {
        val value = Regex(
            "(?i)\\bat\\s+(.+?)(?=\\.\\s*(?:Avl\\.?\\s*Bal|Available balance)|$)",
        ).find(text)?.groupValues?.getOrNull(1).orEmpty()
        return cleanMerchant(value.ifBlank { "Card purchase" })
    }

    private fun extractRefundMerchant(text: String): String {
        val value = Regex("(?i)\\bby\\s+(.+?)(?=\\.|$)")
            .find(text)?.groupValues?.getOrNull(1).orEmpty()
        return cleanMerchant(value.ifBlank { "Refund" })
    }

    private fun cleanMerchant(value: String): String {
        return value
            .replace(Regex("(?i),?\\s*AE$"), "")
            .replace(Regex("\\s+"), " ")
            .trim(' ', '.', ',')
            .take(80)
    }

    private fun extractForeignFeePercent(text: String): Double? {
        val match = feePercentPattern.find(text) ?: return null
        return (match.groupValues[1].ifBlank { match.groupValues[2] }).toDoubleOrNull()
    }

    private fun parseOccurredAt(text: String): Date? {
        val candidates = listOf(
            Regex("(?i)\\bon\\s+([A-Z][a-z]{2}\\s+\\d{1,2},?\\s+\\d{4}\\s+\\d{1,2}:\\d{2}(?::\\d{2})?\\s*(?:AM|PM)?)"),
            Regex("(?i)\\bon\\s+(\\d{1,2}/\\d{1,2}/\\d{4}\\s+\\d{1,2}:\\d{2}(?::\\d{2})?\\s*(?:AM|PM)?)"),
        )
        val formats = listOf(
            "MMM d yyyy h:mma",
            "MMM d, yyyy h:mma",
            "MMM d yyyy h:mm:ssa",
            "MMM d, yyyy h:mm:ssa",
            "MMM d yyyy HH:mm",
            "MMM d, yyyy HH:mm",
            "MMM d yyyy HH:mm:ss",
            "MMM d, yyyy HH:mm:ss",
            "d/M/yyyy H:mm",
            "d/M/yyyy H:mm:ss",
            "d/M/yyyy h:mma",
            "d/M/yyyy h:mm:ssa",
        )
        for (pattern in candidates) {
            val raw = pattern.find(text)?.groupValues?.getOrNull(1)?.trim() ?: continue
            for (format in formats) {
                val parsed = runCatching {
                    SimpleDateFormat(format, Locale.ENGLISH).apply { isLenient = false }.parse(raw)
                }.getOrNull()
                if (parsed != null) return parsed
            }
        }
        return null
    }

    private fun String.toAmount(): Double = replace(",", "").toDouble()
}
