package com.naveenapps.expensemanager.core.domain.usecase.transaction

import com.naveenapps.expensemanager.core.domain.usecase.settings.filter.daterange.GetDateRangeUseCase
import com.naveenapps.expensemanager.core.model.DateRangeModel
import com.naveenapps.expensemanager.core.model.DateRangeType
import com.naveenapps.expensemanager.core.model.Transaction
import com.naveenapps.expensemanager.core.model.TransactionType
import com.naveenapps.expensemanager.core.repository.AccountRepository
import com.naveenapps.expensemanager.core.repository.CategoryRepository
import com.naveenapps.expensemanager.core.repository.SettingsRepository
import com.naveenapps.expensemanager.core.repository.TransactionRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map

class GetTransactionWithFilterUseCase(
    private val accountRepository: AccountRepository,
    private val categoryRepository: CategoryRepository,
    private val settingsRepository: SettingsRepository,
    private val getDateRangeUseCase: GetDateRangeUseCase,
    private val transactionRepository: TransactionRepository,
) {
    @OptIn(ExperimentalCoroutinesApi::class)
    fun invoke(): Flow<List<Transaction>?> {
        // Accounts and categories are observed, not read once. With a one-time snapshot, a
        // transaction moved to a category created later vanished until the screen was reopened.
        val filters = combine(
            settingsRepository.getTransactionTypes(),
            settingsRepository.getCategories(),
            settingsRepository.getAccounts(),
            getDateRangeUseCase.invoke(),
        ) { types, categories, accounts, dateRange ->
            SelectedFilters(types.orEmpty(), categories.orEmpty(), accounts.orEmpty(), dateRange)
        }
        val accountIds = accountRepository.getAccounts()
            .map { accounts -> accounts.mapTo(sortedSetOf()) { it.id }.toList() }
            .distinctUntilChanged()
        val categoryIds = categoryRepository.getCategories()
            .map { categories -> categories.mapTo(sortedSetOf()) { it.id }.toList() }
            .distinctUntilChanged()

        return combine(filters, accountIds, categoryIds) { selected, allAccounts, allCategories ->
            FilterValue(
                selected.dateRange.type,
                selected.dateRange.dateRanges,
                selected.accounts.ifEmpty { allAccounts },
                selected.categories.ifEmpty { allCategories },
                selected.types.ifEmpty { TransactionType.entries }.map { it.ordinal },
            )
        }.distinctUntilChanged().flatMapLatest {
            return@flatMapLatest if (it.dateRangeType == DateRangeType.ALL) {
                transactionRepository.getAllFilteredTransaction(
                    it.accounts,
                    it.categories,
                    it.transactionTypes,
                )
            } else {
                transactionRepository.getFilteredTransaction(
                    it.accounts,
                    it.categories,
                    it.transactionTypes,
                    it.filterRange[0],
                    it.filterRange[1],
                )
            }
        }
    }
}

private data class SelectedFilters(
    val types: List<TransactionType>,
    val categories: List<String>,
    val accounts: List<String>,
    val dateRange: DateRangeModel,
)

data class FilterValue(
    val dateRangeType: DateRangeType,
    val filterRange: List<Long>,
    val accounts: List<String>,
    val categories: List<String>,
    val transactionTypes: List<Int>,
)
