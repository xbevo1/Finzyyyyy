package com.naveenapps.expensemanager.core.domain.usecase.transaction

import com.naveenapps.expensemanager.core.common.utils.AppCoroutineDispatchers
import com.naveenapps.expensemanager.core.domain.usecase.settings.currency.GetCurrencyUseCase
import com.naveenapps.expensemanager.core.domain.usecase.settings.currency.GetFormattedAmountUseCase
import com.naveenapps.expensemanager.core.model.ExpenseFlowState
import com.naveenapps.expensemanager.core.model.TransactionType
import com.naveenapps.expensemanager.core.model.inOneCurrency
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn

class GetAmountStateUseCase(
    private val getCurrencyUseCase: GetCurrencyUseCase,
    private val getFormattedAmountUseCase: GetFormattedAmountUseCase,
    private val getTransactionWithFilterUseCase: GetTransactionWithFilterUseCase,
    private val dispatchers: AppCoroutineDispatchers,
) {
    fun invoke(): Flow<ExpenseFlowState> = combine(
        getCurrencyUseCase.invoke(),
        getTransactionWithFilterUseCase.invoke(),
    ) { mainCurrency, allTransactions ->
        val (currency, transactions) = allTransactions.orEmpty().inOneCurrency(mainCurrency)
        val income = transactions.filter { it.type == TransactionType.INCOME }.sumOf { it.amount.amount }
        val expense = transactions.filter { it.type == TransactionType.EXPENSE }.sumOf { it.amount.amount }
        fun format(value: Double) = getFormattedAmountUseCase.invoke(value, currency).amountString.orEmpty()
        ExpenseFlowState(income = format(income), expense = format(expense), balance = format(income - expense))
    }.flowOn(dispatchers.computation)
}
