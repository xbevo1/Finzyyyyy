package com.naveenapps.expensemanager.automation

import android.content.Context
import com.naveenapps.expensemanager.core.banking.BankNotification
import com.naveenapps.expensemanager.core.banking.BankParser
import com.naveenapps.expensemanager.core.banking.BankParsers
import com.naveenapps.expensemanager.core.banking.BankText
import com.naveenapps.expensemanager.core.banking.CapturedAlert
import com.naveenapps.expensemanager.core.banking.MerchantNormalizer
import com.naveenapps.expensemanager.core.banking.NotificationOutcome
import com.naveenapps.expensemanager.core.banking.ParseResult
import com.naveenapps.expensemanager.core.banking.ParsedTransaction
import com.naveenapps.expensemanager.core.banking.ParsedTransactionKind
import com.naveenapps.expensemanager.core.model.Amount
import com.naveenapps.expensemanager.core.model.Resource
import com.naveenapps.expensemanager.core.model.Transaction
import com.naveenapps.expensemanager.core.model.UnmatchedNotification
import com.naveenapps.expensemanager.core.repository.AccountRepository
import com.naveenapps.expensemanager.core.repository.BankCaptureRepository
import com.naveenapps.expensemanager.core.repository.TransactionRepository
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.koin.core.context.GlobalContext
import java.security.MessageDigest
import java.util.Date
import java.util.Locale
import kotlin.math.abs

sealed class AutomationSaveResult {
    data class Saved(
        val transactionId: String,
        val amount: Double,
        val currencyCode: String,
        val category: String,
        val isVerified: Boolean,
    ) : AutomationSaveResult()

    data class QueuedForRate(val id: String, val amount: Double, val currencyCode: String) : AutomationSaveResult()
    data class PendingRefund(val amount: Double, val currencyCode: String, val merchant: String) : AutomationSaveResult()
    data class Failed(val reason: String) : AutomationSaveResult()

    /** Nothing to tell the user: a duplicate, a balance update, or a message stored for review. */
    data object Quiet : AutomationSaveResult()
}

/** Everything needed to save a captured transaction, now or once an exchange rate is available. */
data class CaptureRequest(
    val id: String,
    val bankName: String,
    val accountId: String,
    val accountCurrency: String,
    val transaction: ParsedTransaction,
    val isVerified: Boolean,
    /** When the alert was sent, for ordering balances. */
    val statedOn: Date,
)

class AutomationTransactionWriter(private val context: Context) {
    private val koin get() = GlobalContext.get()
    private val captures: BankCaptureRepository get() = koin.get()
    private val transactions: TransactionRepository get() = koin.get()
    private val bankAccounts by lazy { BankAccounts(koin.get<AccountRepository>(), koin.get(), koin.get()) }
    private val autoCategories by lazy { AutoCategories(koin.get(), koin.get()) }

    /** One alert at a time: two copies arriving together must not both pass the duplicate check. */
    suspend fun process(message: VisibleMessage): AutomationSaveResult = lock.withLock {
        val active = bankAccounts.activeBankIds()
        val outcomes = message.wordings.map { it to BankParsers.read(it, active) }

        outcomes.forEach { (wording, outcome) ->
            if (outcome is NotificationOutcome.Read) return@withLock save(wording, outcome.bank, outcome.result)
        }
        // A one-time code in any wording means none of them may be stored.
        val isSensitive = message.wordings.any { BankText.isOneTimeCode(BankText.normalize(it.text)) }
        if (!message.isGroupSummary && !isSensitive) {
            outcomes.firstOrNull { it.second is NotificationOutcome.Unmatched }?.let { (wording, outcome) ->
                storeUnmatched(wording, (outcome as NotificationOutcome.Unmatched).bank)
            }
        }
        AutomationSaveResult.Quiet
    }

    private suspend fun storeUnmatched(message: BankNotification, bank: BankParser?) {
        captures.addUnmatched(
            UnmatchedNotification(
                id = hash(BankText.normalize(message.text)),
                bankId = bank?.id,
                sourcePackage = message.sourcePackage,
                sender = message.sender,
                text = message.text,
                postedAt = message.postedAt,
            ),
        )
    }

    private suspend fun save(message: BankNotification, bank: BankParser, result: ParseResult): AutomationSaveResult {
        val parsed = when (result) {
            ParseResult.Sensitive -> return AutomationSaveResult.Quiet
            is ParseResult.BalanceOnly -> {
                val account = bankAccounts.resolve(bank, result.balance.currencyCode, result.accountHint, false)
                if (account?.isCertain == true) {
                    captures.confirmBalance(account.account.id, result.balance.amount, message.postedAt)
                }
                return AutomationSaveResult.Quiet
            }
            is ParseResult.Transaction -> result.value.notAfter(message.postedAt)
        }
        val alert = parsed.toAlert(message, bank)

        if (parsed.kind == ParsedTransactionKind.REFUND && parsed.isPending) {
            // The bank has not paid this out yet. Its record is kept apart from real credits, so
            // the credit that follows is not taken for a copy of this notice.
            val notice = alert.copy(bankId = "${bank.id}/pending")
            if (captures.isDuplicate(notice)) return AutomationSaveResult.Quiet
            PendingRefundStore(context).add(parsed)
            captures.rememberAlert(notice)
            return AutomationSaveResult.PendingRefund(parsed.amount, parsed.currencyCode, parsed.label)
        }

        val accountCurrency = parsed.balance?.currencyCode ?: bankAccounts.currencyFor(bank, parsed.currencyCode)
        val match = bankAccounts.resolve(bank, accountCurrency, parsed.accountHint, parsed.isCreditCard)
            ?: return AutomationSaveResult.Failed("No account is available")
        // Without knowing which account it is, a balance could overwrite the wrong one.
        val balance = parsed.balance?.amount?.takeIf { match.isCertain }
        val statedOn = parsed.statedOn(message.postedAt)

        val isKnown = captures.isDuplicate(alert) ||
            transactions.findTransactionById(legacyId(parsed)) is Resource.Success
        if (isKnown) {
            // The second copy can still carry the balance that the first one lacked.
            balance?.let { captures.confirmBalance(match.account.id, it, statedOn) }
            return AutomationSaveResult.Quiet
        }

        val refund = parsed.takeIf { it.kind == ParsedTransactionKind.INCOME && it.merchant == null }
            ?.let { PendingRefundStore(context).takeMatch(it.amount, it.currencyCode, it.occurredAt) }
        val request = CaptureRequest(
            id = "notification-" + hash("${alert.textHash}|${message.postedAt.time}"),
            bankName = bank.displayName.substringBefore(" ("),
            accountId = match.account.id,
            accountCurrency = accountCurrency,
            transaction = if (refund == null) {
                parsed
            } else {
                parsed.copy(kind = ParsedTransactionKind.REFUND, merchant = refund.merchant, label = refund.label)
            },
            isVerified = parsed.isVerified && match.isCertain,
            statedOn = statedOn,
        )
        return persist(request, alert, balance) ?: run {
            PendingTransactionQueue(context).add(request)
            captures.rememberAlert(alert)
            // The balance is already in the right currency, so it does not wait for the rate.
            balance?.let { captures.confirmBalance(match.account.id, it, statedOn) }
            ForeignRateRetryWorker.enqueue(context)
            AutomationSaveResult.QueuedForRate(request.id, parsed.amount, parsed.currencyCode)
        }
    }

    /** Older versions queued ADCB purchases without an account. */
    suspend fun assignAccount(request: CaptureRequest): CaptureRequest? {
        val bank = BankParsers.find("adcb") ?: return null
        return bankAccounts.resolve(bank, request.accountCurrency, accountHint = null, isCreditCard = false)
            ?.let { request.copy(accountId = it.account.id) }
    }

    /** Saves [request], or returns null when an exchange rate is needed and not available yet. */
    suspend fun persist(
        request: CaptureRequest,
        alert: CapturedAlert? = null,
        balance: Double? = null,
    ): AutomationSaveResult? {
        val parsed = request.transaction
        val isForeign = !parsed.currencyCode.equals(request.accountCurrency, ignoreCase = true)
        val rate = if (isForeign) {
            CurrencyRateClient(context)
                .getHistoricalRate(parsed.currencyCode, request.accountCurrency, parsed.occurredAt) ?: return null
        } else {
            1.0
        }
        val amount = parsed.amount * rate * (1 + (if (isForeign) parsed.foreignFeePercent ?: 0.0 else 0.0) / 100)
        val category = autoCategories.categoryFor(parsed.kind, parsed.merchant)
            ?: return AutomationSaveResult.Failed("Category could not be created")

        val notes = buildList {
            if (parsed.merchant == null) add(parsed.label)
            if (parsed.kind == ParsedTransactionKind.TRANSFER_OUT) {
                add("Outgoing bank transfer; change it to an internal transfer if it was between your own accounts")
            }
            if (isForeign) {
                add(
                    "Original ${parsed.currencyCode} ${money(parsed.amount)}; estimated ${request.accountCurrency} " +
                        "${money(amount)} at rate ${String.format(Locale.US, "%.6f", rate)}" +
                        (parsed.foreignFeePercent?.let { "; fee $it%" } ?: ""),
                )
            }
            add("Automatically captured from a ${request.bankName} notification")
        }.joinToString(" · ").take(500)

        val saved = captures.saveCaptured(
            transaction = Transaction(
                id = request.id,
                notes = notes,
                categoryId = category.id,
                fromAccountId = request.accountId,
                toAccountId = null,
                amount = Amount(amount),
                imagePath = "",
                type = parsed.kind.transactionType,
                // A bank clock slightly ahead must not make the balance it stated look older than this.
                createdOn = minOf(parsed.occurredAt, request.statedOn),
                updatedOn = Date(),
                merchant = parsed.merchant,
                merchantKey = MerchantNormalizer.key(parsed.merchant),
                isVerified = request.isVerified,
            ),
            alert = alert,
            balance = balance,
            on = request.statedOn,
        )
        if (!saved) return AutomationSaveResult.Quiet
        return AutomationSaveResult.Saved(
            request.id, amount, request.accountCurrency, category.name, request.isVerified,
        )
    }

    /** A date later than the delivery was misread or is in another time zone. */
    private fun ParsedTransaction.notAfter(postedAt: Date): ParsedTransaction =
        if (occurredAt.time > postedAt.time + CLOCK_TOLERANCE_MS) {
            copy(occurredAt = postedAt, hasExplicitTime = false)
        } else {
            this
        }

    /**
     * Printed times are cut to the minute, so the delivery time orders alerts better. A message
     * delivered late keeps its printed time, so it cannot replace a newer balance.
     */
    private fun ParsedTransaction.statedOn(postedAt: Date): Date =
        if (hasExplicitTime && abs(postedAt.time - occurredAt.time) > CLOCK_TOLERANCE_MS) occurredAt else postedAt

    private fun ParsedTransaction.toAlert(message: BankNotification, bank: BankParser) = CapturedAlert(
        textHash = hash(BankText.normalize(message.text)),
        bankId = bank.id,
        sourcePackage = message.sourcePackage,
        isCredit = kind.isCredit,
        amount = amount,
        currencyCode = currencyCode,
        merchantKey = MerchantNormalizer.key(merchant),
        accountHint = accountHint,
        balance = balance?.amount,
        occurredAt = occurredAt.time,
        hasExplicitTime = hasExplicitTime,
        postedAt = message.postedAt.time,
    )

    companion object {
        private const val CLOCK_TOLERANCE_MS = 10 * 60 * 1000L
        private val lock = Mutex()

        private fun money(value: Double): String = String.format(Locale.US, "%.2f", value)

        private fun hash(text: String): String = MessageDigest.getInstance("SHA-256")
            .digest(text.toByteArray()).take(16).joinToString("") { "%02x".format(it) }

        /** The id older versions gave this alert. Messaging apps still show alerts from before the update. */
        private fun legacyId(parsed: ParsedTransaction): String = "notification-" + hash(
            listOf(
                parsed.kind.name,
                money(parsed.amount),
                parsed.currencyCode.uppercase(Locale.ENGLISH),
                parsed.label.uppercase(Locale.ENGLISH).replace(Regex("\\s+"), " "),
                (parsed.occurredAt.time / (5 * 60 * 1000L)).toString(),
            ).joinToString("|"),
        )
    }
}
