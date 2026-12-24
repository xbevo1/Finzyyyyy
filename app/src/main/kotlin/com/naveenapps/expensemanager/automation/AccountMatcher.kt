package com.naveenapps.expensemanager.automation

import com.naveenapps.expensemanager.core.banking.BankParser
import com.naveenapps.expensemanager.core.model.Account
import com.naveenapps.expensemanager.core.model.AccountType

sealed interface AccountMatch {
    /** [isCertain] is false when several accounts fit. Such an alert must not change a balance. */
    data class Found(val account: Account, val isCertain: Boolean = true) : AccountMatch

    /** An existing account to link to the bank; [account] already carries the new details. */
    data class Link(val account: Account) : AccountMatch
    data object Create : AccountMatch
}

/** Finds which account a bank alert belongs to. Each bank, currency and number is its own account. */
object AccountMatcher {

    fun match(
        accounts: List<Account>,
        bank: BankParser,
        currencyCode: String,
        accountHint: String?,
        isCreditCard: Boolean,
        mainCurrencyCode: String,
        preferredAccountId: String?,
    ): AccountMatch {
        val type = if (isCreditCard) AccountType.CREDIT else AccountType.REGULAR
        val linked = accounts.filter {
            it.bankId == bank.id && it.type == type &&
                (it.currencyCode ?: mainCurrencyCode).equals(currencyCode, ignoreCase = true)
        }
        fun List<Account>.preferred() = firstOrNull { it.id == preferredAccountId } ?: firstOrNull()

        if (accountHint != null) {
            linked.firstOrNull { it.accountNumberHint?.matchesNumber(accountHint) == true }
                ?.let { return AccountMatch.Found(it) }
            linked.filter { it.accountNumberHint == null }.preferred()
                ?.let { return AccountMatch.Link(it.copy(accountNumberHint = accountHint, currencyCode = currencyCode)) }
        } else if (linked.isNotEmpty()) {
            return AccountMatch.Found(linked.preferred()!!, isCertain = linked.size == 1)
        }

        // First alert from this bank: use the account that older versions saved into.
        if (!isCreditCard && accounts.none { it.bankId == bank.id }) {
            val free = accounts.filter {
                it.bankId == null && it.type == type &&
                    (it.currencyCode == null || it.currencyCode.equals(currencyCode, ignoreCase = true))
            }
            val candidate = free.firstOrNull { it.id == preferredAccountId }
                ?: free.firstOrNull { it.name.contains("bank", ignoreCase = true) }
            if (candidate != null) {
                return AccountMatch.Link(
                    candidate.copy(bankId = bank.id, currencyCode = currencyCode, accountNumberHint = accountHint),
                )
            }
        }
        return AccountMatch.Create
    }

    /** Banks show a different number of digits in different messages. */
    private fun String.matchesNumber(other: String) = endsWith(other) || other.endsWith(this)
}
