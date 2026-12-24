package com.naveenapps.expensemanager.core.banking

import java.util.Date
import java.util.TimeZone

/** One visible message, taken from a notification. */
data class BankNotification(
    val sourcePackage: String,
    val sender: String?,
    val text: String,
    val postedAt: Date,
)

enum class ParsedTransactionKind {
    INCOME,
    EXPENSE,
    TRANSFER_OUT,
    REFUND,
    ;

    val isCredit: Boolean get() = this == INCOME || this == REFUND
}

/** A balance the bank stated in its own words. It is never calculated. */
data class ParsedBalance(val amount: Double, val currencyCode: String)

data class ParsedTransaction(
    val kind: ParsedTransactionKind,
    val amount: Double,
    val currencyCode: String,
    /** The merchant name, or null when the bank did not name one. */
    val merchant: String?,
    /** What to show the user: the merchant, or a description such as "Account credit". */
    val label: String,
    val occurredAt: Date,
    /** False when the text had no date and [occurredAt] is only the delivery time. */
    val hasExplicitTime: Boolean = false,
    val foreignFeePercent: Double? = null,
    /** The bank says the money will arrive later. */
    val isPending: Boolean = false,
    val balance: ParsedBalance? = null,
    /** Visible trailing digits of the account (or of the credit card). */
    val accountHint: String? = null,
    val isCreditCard: Boolean = false,
    /** False for anything read by the generic parser. */
    val isVerified: Boolean = true,
)

sealed interface ParseResult {
    data class Transaction(val value: ParsedTransaction) : ParseResult

    /** The bank reported a balance without any money moving. */
    data class BalanceOnly(val balance: ParsedBalance, val accountHint: String?) : ParseResult

    /** One-time passwords. These are dropped on purpose and must never be stored. */
    data object Sensitive : ParseResult
}

/**
 * Everything the app knows about one bank.
 *
 * To add a bank, add one `object XyzParser : BankParser` in `banks/XyzParser.kt`. The build
 * registers it and it appears in the bank list. Nothing else needs to change.
 */
interface BankParser {
    /** Stored on accounts. Never change it after release. */
    val id: String
    val displayName: String

    /** Currency of the bank's ordinary accounts, or null when it is not known. */
    val homeCurrency: String?

    /** Time zone of the dates written in the bank's messages. */
    val timeZone: TimeZone get() = TimeZone.getDefault()

    /** Package names of the bank's own apps. */
    val packages: Set<String>

    /** SMS sender names, compared without case, spaces or punctuation. */
    val senders: Set<String>

    fun matchesSender(sender: String): Boolean {
        val normalized = sender.normalizedSender()
        return senders.any { it.normalizedSender() == normalized }
    }

    /** True when the notification comes from this bank. */
    fun matches(notification: BankNotification): Boolean =
        notification.sourcePackage in packages ||
            (MessagingApps.isMessagingApp(notification.sourcePackage) &&
                notification.sender?.let(::matchesSender) == true)

    /** Reads the message, or returns null when the format is not recognised. */
    fun parse(notification: BankNotification): ParseResult?
}

internal fun String.normalizedSender(): String = filter(Char::isLetterOrDigit).uppercase()

/** SMS apps whose visible notifications can carry bank messages. */
object MessagingApps {
    private val packages = setOf(
        "com.google.android.apps.messaging",
        "com.samsung.android.messaging",
    )

    fun isMessagingApp(packageName: String): Boolean = packageName in packages
}
