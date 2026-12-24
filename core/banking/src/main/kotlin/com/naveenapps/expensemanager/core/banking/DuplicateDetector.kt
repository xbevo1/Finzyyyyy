package com.naveenapps.expensemanager.core.banking

import kotlin.math.abs
import kotlin.math.roundToLong

/** What is remembered about a captured alert. It holds no message text, only a hash of it. */
data class CapturedAlert(
    val textHash: String,
    val bankId: String,
    val sourcePackage: String,
    val isCredit: Boolean,
    val amount: Double,
    val currencyCode: String,
    val merchantKey: String?,
    val accountHint: String?,
    val balance: Double?,
    val occurredAt: Long,
    val hasExplicitTime: Boolean,
    val postedAt: Long,
)

/**
 * Decides whether two alerts describe the same transaction. One purchase commonly arrives as an
 * app alert and a text message, and messaging apps repeat old messages with every new one.
 */
object DuplicateDetector {
    private const val MINUTE = 60_000L
    const val LOOKBACK_MS = 24 * 60 * MINUTE
    private const val RESEND_WINDOW = 10 * MINUTE
    private const val REPOST_WINDOW = 2 * MINUTE

    fun isDuplicate(new: CapturedAlert, known: CapturedAlert): Boolean {
        if (new.bankId != known.bankId) return false
        val postedGap = abs(new.postedAt - known.postedAt)

        if (new.textHash == known.textHash) {
            return when {
                new.hasExplicitTime -> true
                postedGap == 0L -> true
                new.balance != null -> postedGap <= LOOKBACK_MS
                else -> postedGap <= RESEND_WINDOW
            }
        }

        if (new.isCredit != known.isCredit || !sameAmount(new.amount, known.amount)) return false
        if (!new.currencyCode.equals(known.currencyCode, ignoreCase = true)) return false
        if (!compatible(new.accountHint, known.accountHint) { a, b -> a.endsWith(b) || b.endsWith(a) }) return false
        if (!compatible(new.merchantKey, known.merchantKey) { a, b -> a.startsWith(b) || b.startsWith(a) }) return false

        // The balance after each purchase differs, so two equal balances mean one purchase.
        if (new.balance != null && known.balance != null) {
            return sameAmount(new.balance, known.balance) && postedGap <= LOOKBACK_MS
        }
        if (new.hasExplicitTime && known.hasExplicitTime) {
            return abs(new.occurredAt - known.occurredAt) < MINUTE
        }
        return postedGap <= if (new.sourcePackage == known.sourcePackage) REPOST_WINDOW else RESEND_WINDOW
    }

    private fun sameAmount(a: Double, b: Double) = (a * 1000).roundToLong() == (b * 1000).roundToLong()

    private fun compatible(a: String?, b: String?, same: (String, String) -> Boolean): Boolean =
        a == null || b == null || same(a, b)
}
