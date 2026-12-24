package com.naveenapps.expensemanager.automation

import com.naveenapps.expensemanager.core.banking.BankParser
import com.naveenapps.expensemanager.core.model.Account
import com.naveenapps.expensemanager.core.model.AccountType
import com.naveenapps.expensemanager.core.model.Resource
import com.naveenapps.expensemanager.core.model.StoredIcon
import com.naveenapps.expensemanager.core.repository.AccountRepository
import com.naveenapps.expensemanager.core.repository.CurrencyRepository
import com.naveenapps.expensemanager.core.repository.SettingsRepository
import kotlinx.coroutines.flow.first
import java.util.Date
import java.util.UUID

/** Finds, links or creates the stored account for a bank message. */
class BankAccounts(
    private val accountRepository: AccountRepository,
    private val settingsRepository: SettingsRepository,
    private val currencyRepository: CurrencyRepository,
) {
    suspend fun activeBankIds(): Set<String> =
        setOfNotNull(settingsRepository.getSelectedBank().first()) +
            accountRepository.getAccounts().first().mapNotNull { it.bankId }

    /** The account currency for a message that states only a transaction currency. */
    suspend fun currencyFor(bank: BankParser, transactionCurrency: String): String {
        bank.homeCurrency?.let { return it }
        val linked = accountRepository.getAccounts().first().filter { it.bankId == bank.id }
            .map { it.currencyCode ?: mainCurrencyCode() }.distinct()
        return linked.firstOrNull { it.equals(transactionCurrency, ignoreCase = true) }
            ?: linked.singleOrNull()
            ?: transactionCurrency
    }

    suspend fun resolve(
        bank: BankParser,
        currencyCode: String,
        accountHint: String?,
        isCreditCard: Boolean,
    ): AccountMatch.Found? {
        val match = AccountMatcher.match(
            accounts = accountRepository.getAccounts().first(),
            bank = bank,
            currencyCode = currencyCode,
            accountHint = accountHint,
            isCreditCard = isCreditCard,
            mainCurrencyCode = mainCurrencyCode(),
            preferredAccountId = settingsRepository.getDefaultAccount().first(),
        )
        return when (match) {
            is AccountMatch.Found -> match
            is AccountMatch.Link -> match.account
                .takeIf { accountRepository.updateAccount(it) is Resource.Success }
                ?.let { AccountMatch.Found(it) }
            AccountMatch.Create -> newAccount(bank, currencyCode, accountHint, isCreditCard)
                .takeIf { accountRepository.addAccount(it) is Resource.Success }
                ?.let { AccountMatch.Found(it) }
        }
    }

    private suspend fun mainCurrencyCode(): String = currencyRepository.getSelectedCurrency().first().code

    private fun newAccount(bank: BankParser, currencyCode: String, hint: String?, isCreditCard: Boolean): Account {
        val now = Date()
        val bankName = bank.displayName.substringBefore(" (")
        return Account(
            id = UUID.randomUUID().toString(),
            name = listOfNotNull(bankName, "card".takeIf { isCreditCard }, currencyCode, hint?.takeLast(4))
                .joinToString(" "),
            type = if (isCreditCard) AccountType.CREDIT else AccountType.REGULAR,
            storedIcon = StoredIcon(if (isCreditCard) "credit_card" else "account_balance", "#4CAF50"),
            createdOn = now,
            updatedOn = now,
            bankId = bank.id,
            currencyCode = currencyCode,
            accountNumberHint = hint,
        )
    }
}
