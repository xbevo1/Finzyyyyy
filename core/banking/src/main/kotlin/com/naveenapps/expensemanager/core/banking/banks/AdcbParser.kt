package com.naveenapps.expensemanager.core.banking.banks

import com.naveenapps.expensemanager.core.banking.BankNotification
import com.naveenapps.expensemanager.core.banking.BankParser
import com.naveenapps.expensemanager.core.banking.BankText
import com.naveenapps.expensemanager.core.banking.ParseResult
import com.naveenapps.expensemanager.core.banking.ParsedBalance
import com.naveenapps.expensemanager.core.banking.ParsedTransaction
import com.naveenapps.expensemanager.core.banking.ParsedTransactionKind
import com.naveenapps.expensemanager.core.banking.normalizedSender
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/** Abu Dhabi Commercial Bank: app alerts, and SMS alerts shown by a messaging app. */
object AdcbParser : BankParser {
    override val id = "adcb"
    override val displayName = "ADCB"
    override val homeCurrency = "AED"
    override val timeZone: TimeZone = TimeZone.getTimeZone("Asia/Dubai")
    override val packages = setOf("com.adcb.bank", "com.adcb.nexgen")
    override val senders = setOf("ADCB")

    // ADCB uses several sender names that all contain "ADCB", such as "ADCBAlert".
    override fun matchesSender(sender: String): Boolean = "ADCB" in sender.normalizedSender()

    private const val AMOUNT = "([0-9][0-9,]*(?:\\.[0-9]+)?)"
    private const val MONEY = "([A-Z]{3})\\s*$AMOUNT"

    private val salary = Regex("(?i)\\bsalary\\s+$MONEY\\s+has been credited")
    private val refund = Regex("(?i)\\b$MONEY\\s+has been refunded\\b")
    private val creditDebit = Regex("(?i)\\b(Cr|Dr)\\.?\\s+transaction of\\s+$MONEY")
    private val transfer = Regex("(?i)\\b$MONEY\\s+transferred\\b")
    private val cardUsed = Regex("(?i)\\bwas used for\\s+$MONEY")
    private val cardUsedAmountFirst = Regex("(?i)\\bwas used for\\s+$AMOUNT\\s*([A-Z]{3})\\b")
    private val credited = Regex("(?i)\\b$MONEY\\b.{0,100}\\bcredited\\b")
    private val debited = Regex("(?i)\\b$MONEY\\b.{0,100}\\b(?:deducted|debited)\\b")
    private val feePercent = Regex(
        "(?i)(?:fee[^0-9]{0,20}([0-9]+(?:\\.[0-9]+)?)\\s*%|([0-9]+(?:\\.[0-9]+)?)\\s*%[^.]{0,20}fee)",
    )
    private val failed = Regex(
        "(?i)\\b(?:declined|unsuccessful|not successful|failed|rejected|insufficient|could not be|was not|" +
            "not been|will be (?:debited|deducted))\\b",
    )

    private val promotion = Regex("(?i)\\b(?:offer|win|eligible|apply now|up to|when you|if you)\\b")

    // ADCB always prints decimals. Requiring them rejects a balance cut short by the preview.
    private val balance = Regex(
        "(?i)\\b(?:avl\\.?|available)\\s*bal(?:ance)?\\.?\\s*(?:is|:)?\\s*([A-Z]{3})\\s*(-?[0-9][0-9,]*\\.[0-9]{2,3})(?![0-9])",
    )
    private val balanceTail = Regex("(?i)\\b(?:avl\\.?|available)\\s*bal(?:ance)?\\b.*$")
    private val account = Regex("(?i)\\bacc(?:ount|t)?\\.?\\s*(?:no\\.?|number)?\\s*[Xx*]+\\s*([0-9]{3,})")
    private val creditCard = Regex("(?i)\\bcredit card\\s*(?:no\\.?|ending(?: with| in)?)?\\s*[Xx*]*\\s*([0-9]{3,})")

    private val dates = listOf(
        Regex("(?i)\\bon\\s+([A-Z]{3}\\s+\\d{1,2},?\\s+\\d{4}\\s+\\d{1,2}:\\d{2}(?::\\d{2})?\\s*(?:AM|PM)?)"),
        Regex("(?i)\\bon\\s+(\\d{1,2}/\\d{1,2}/\\d{4}\\s+\\d{1,2}:\\d{2}(?::\\d{2})?\\s*(?:AM|PM)?)"),
    )
    private val datePatterns = listOf("MMM d yyyy", "d/M/yyyy").flatMap { day ->
        listOf("h:mma", "h:mm:ssa", "HH:mm", "HH:mm:ss").map { "$day $it" }
    }

    override fun parse(notification: BankNotification): ParseResult? {
        val text = BankText.normalize(notification.text)
        if (text.isBlank()) return null
        if (BankText.isOneTimeCode(text)) return ParseResult.Sensitive

        val stated = balance.find(text)?.let { match ->
            val currency = match.groupValues[1].uppercase(Locale.ENGLISH)
            BankText.amount(match.groupValues[2])
                ?.takeIf { BankText.isCurrency(currency) }
                ?.let { ParsedBalance(it, currency) }
        }
        val accountHint = account.find(text)?.groupValues?.get(1)
        // The balance is cut off first, so it can never be mistaken for the amount.
        val body = text.replace(balanceTail, "").trim()

        if (!failed.containsMatchIn(body)) {
            readTransaction(body, notification.postedAt)?.let { parsed ->
                val cardHint = creditCard.find(body)?.groupValues?.get(1)?.takeIf { accountHint == null }
                return ParseResult.Transaction(
                    parsed.copy(
                        balance = stated,
                        accountHint = accountHint ?: cardHint,
                        isCreditCard = cardHint != null,
                    ),
                )
            }
        }
        return stated?.let { ParseResult.BalanceOnly(it, accountHint) }
    }

    private fun readTransaction(text: String, postedAt: Date): ParsedTransaction? {
        val explicitTime = occurredAt(text)
        fun build(
            kind: ParsedTransactionKind,
            currency: String,
            amount: String,
            merchant: String?,
            label: String,
            fee: Double? = null,
            pending: Boolean = false,
        ): ParsedTransaction? {
            val code = currency.uppercase(Locale.ENGLISH)
            val value = BankText.amount(amount)?.takeIf { it > 0.0 } ?: return null
            if (!BankText.isCurrency(code)) return null
            return ParsedTransaction(
                kind = kind,
                amount = value,
                currencyCode = code,
                merchant = merchant,
                label = merchant ?: label,
                occurredAt = explicitTime ?: postedAt,
                hasExplicitTime = explicitTime != null,
                foreignFeePercent = fee,
                isPending = pending,
            )
        }

        salary.find(text)?.destructured?.let { (currency, amount) ->
            return build(ParsedTransactionKind.INCOME, currency, amount, "Salary", "Salary")
        }
        refund.find(text)?.destructured?.let { (currency, amount) ->
            return build(
                ParsedTransactionKind.REFUND, currency, amount, refundMerchant(text), "Refund",
                pending = text.contains("will be credited", ignoreCase = true),
            )
        }
        creditDebit.find(text)?.destructured?.let { (direction, currency, amount) ->
            return if (direction.equals("Cr", ignoreCase = true)) {
                build(ParsedTransactionKind.INCOME, currency, amount, null, "Account credit")
            } else {
                build(ParsedTransactionKind.EXPENSE, currency, amount, null, "Account debit")
            }
        }
        transfer.find(text)?.destructured?.let { (currency, amount) ->
            val outgoing = listOf(" from acc", "transfer out", "transferred via")
                .any { text.contains(it, ignoreCase = true) }
            val kind = if (outgoing) ParsedTransactionKind.TRANSFER_OUT else ParsedTransactionKind.INCOME
            return build(kind, currency, amount, null, "Bank transfer")
        }
        cardUsed.find(text)?.destructured?.let { (currency, amount) ->
            return build(
                ParsedTransactionKind.EXPENSE, currency, amount, cardMerchant(text), "Card purchase", feePercent(text),
            )
        }
        cardUsedAmountFirst.find(text)?.destructured?.let { (amount, currency) ->
            return build(
                ParsedTransactionKind.EXPENSE, currency, amount, cardMerchant(text), "Card purchase", feePercent(text),
            )
        }
        // The two loose patterns below also fit adverts, so adverts stop here.
        if (promotion.containsMatchIn(text)) return null
        credited.find(text)?.destructured?.let { (currency, amount) ->
            return build(ParsedTransactionKind.INCOME, currency, amount, null, "Account credit")
        }
        debited.find(text)?.destructured?.let { (currency, amount) ->
            return build(ParsedTransactionKind.EXPENSE, currency, amount, null, "Account debit")
        }
        return null
    }

    private fun cardMerchant(text: String): String? =
        Regex("(?i)\\bat\\s+(.+?)(?=\\.\\s*(?:Foreign|Fee|The|Your|If|For|Call|This)\\b|\\.?$)").find(text)?.groupValues?.get(1)?.let(::cleanMerchant)

    private fun refundMerchant(text: String): String? =
        Regex("(?i)\\bby\\s+(.+?)(?=\\.|$)").find(text)?.groupValues?.get(1)?.let(::cleanMerchant)

    private fun cleanMerchant(value: String): String? = value
        .replace(Regex("(?i),?\\s*\\bAE$"), "")
        .trim(' ', '.', ',')
        .take(80)
        .ifBlank { null }

    private fun feePercent(text: String): Double? =
        feePercent.find(text)?.groupValues?.drop(1)?.firstOrNull(String::isNotBlank)?.toDoubleOrNull()

    private fun occurredAt(text: String): Date? = dates.firstNotNullOfOrNull { pattern ->
        pattern.find(text)?.groupValues?.get(1)?.let { raw ->
            val cleaned = raw.replace(",", "").replace(Regex("(?i)\\s+(?=[AP]M$)"), "").trim()
            BankText.date(cleaned, datePatterns, timeZone)
        }
    }
}
