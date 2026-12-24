package com.naveenapps.expensemanager.core.model

import androidx.compose.runtime.Stable
import java.util.Date

@Stable
data class Account(
    val id: String,
    val name: String,
    val type: AccountType,
    val storedIcon: StoredIcon,
    val createdOn: Date,
    val updatedOn: Date,
    val sequence: Int = Int.MAX_VALUE,
    val amount: Double = 0.0,
    val creditLimit: Double = 0.0,
    val bankId: String? = null,
    /** ISO code of this account's money. Null means the app's main currency. */
    val currencyCode: String? = null,
    val accountNumberHint: String? = null,
    val balanceConfirmedOn: Date? = null,
    val isBalanceStale: Boolean = false,
)

enum class BalanceStatus {
    /** Nobody ever stated a balance, so none is shown. */
    UNKNOWN,

    /** Left over from a version that calculated balances. */
    UNCONFIRMED,
    CONFIRMED,

    /** Correct at the last confirmation, but money has moved since. */
    STALE,
}

val Account.balanceStatus: BalanceStatus
    get() = when {
        balanceConfirmedOn != null -> if (isBalanceStale) BalanceStatus.STALE else BalanceStatus.CONFIRMED
        isBalanceStale -> BalanceStatus.UNCONFIRMED
        else -> BalanceStatus.UNKNOWN
    }

/** The currency to show this account in, given the app's [main] currency. */
fun Account.currency(main: Currency): Currency = main.forCode(currencyCode)

fun Account.getAvailableCreditLimit(): Double {
    return creditLimit + amount
}
