package com.naveenapps.expensemanager.feature.category.details

import com.naveenapps.expensemanager.core.model.currency
import com.naveenapps.expensemanager.core.model.inOneCurrency
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.naveenapps.expensemanager.core.domain.usecase.category.FindCategoryByIdFlowUseCase
import com.naveenapps.expensemanager.core.domain.usecase.settings.currency.GetCurrencyUseCase
import com.naveenapps.expensemanager.core.domain.usecase.settings.currency.GetFormattedAmountUseCase
import com.naveenapps.expensemanager.core.domain.usecase.transaction.GetTransactionWithFilterUseCase
import com.naveenapps.expensemanager.core.model.CategoryTransaction
import com.naveenapps.expensemanager.core.model.toTransactionUIModel
import com.naveenapps.expensemanager.core.navigation.AppComposeNavigator
import com.naveenapps.expensemanager.core.navigation.ExpenseManagerArgsNames
import com.naveenapps.expensemanager.core.navigation.ExpenseManagerScreens
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.update


class CategoryDetailViewModel(
    private val savedStateHandle: SavedStateHandle,
    private val getCurrencyUseCase: GetCurrencyUseCase,
    private val findCategoryByIdFlowUseCase: FindCategoryByIdFlowUseCase,
    private val getTransactionWithFilterUseCase: GetTransactionWithFilterUseCase,
    private val getFormattedAmountUseCase: GetFormattedAmountUseCase,
    private val appComposeNavigator: AppComposeNavigator,
) : ViewModel() {

    private val _state = MutableStateFlow(
        CategoryDetailsState(
            categoryTransaction = null,
            transactions = emptyList()
        )
    )
    val state = _state.asStateFlow()

    init {
        savedStateHandle.get<String>(ExpenseManagerArgsNames.ID)?.let {
            combine(
                getCurrencyUseCase.invoke(),
                findCategoryByIdFlowUseCase.invoke(it),
                getTransactionWithFilterUseCase.invoke(),
            ) { mainCurrency, category, allTransactions ->
                val (currency, transactions) = allTransactions.orEmpty().inOneCurrency(mainCurrency)
                if (category != null && !allTransactions.isNullOrEmpty()) {
                    val filterTransaction = transactions.filter { transaction ->
                        transaction.type.ordinal == category.type.ordinal
                    }

                    val totalSpent = filterTransaction.sumOf { it.amount.amount }

                    val categoryAmount = filterTransaction
                        .filter { it.categoryId == category.id }
                        .sumOf { it.amount.amount }

                    // The list shows every currency; only the total is limited to one.
                    val categoryTransaction = allTransactions
                        .filter { it.type.ordinal == category.type.ordinal && it.categoryId == category.id }
                        .map { transaction ->
                            transaction.toTransactionUIModel(
                                getFormattedAmountUseCase.invoke(
                                    transaction.amount.amount,
                                    transaction.currency(mainCurrency),
                                ),
                            )
                        }

                    _state.update {
                        it.copy(
                            categoryTransaction = CategoryTransaction(
                                category = category,
                                percent = if (totalSpent > 0.0) (categoryAmount / totalSpent).toFloat() * 100 else 0f,
                                amount = getFormattedAmountUseCase.invoke(
                                    amount = categoryAmount,
                                    currency = currency,
                                ),
                                transaction = filterTransaction,
                            ),
                            transactions = categoryTransaction
                        )
                    }
                } else {
                    _state.update {
                        it.copy(
                            categoryTransaction = null,
                            transactions = emptyList()
                        )
                    }
                }
            }.launchIn(viewModelScope)
        }
    }

    fun openCategoryEditScreen() {
        val categoryId = savedStateHandle.get<String>(ExpenseManagerArgsNames.ID)
        categoryId ?: return

        appComposeNavigator.navigate(
            ExpenseManagerScreens.CategoryCreate(categoryId),
        )
    }

    fun openTransactionCreateScreen(transactionId: String?) {
        appComposeNavigator.navigate(
            ExpenseManagerScreens.TransactionCreate(transactionId),
        )
    }

    fun closePage() {
        appComposeNavigator.popBackStack()
    }

    fun processAction(action: CategoryDetailsAction) {
        when (action) {
            CategoryDetailsAction.ClosePage -> closePage()
            CategoryDetailsAction.OpenCategoryEdit -> openCategoryEditScreen()
            CategoryDetailsAction.OpenTransactionCreate -> {
                openTransactionCreateScreen(null)
            }

            is CategoryDetailsAction.OpenTransactionEdit -> {
                openTransactionCreateScreen(action.id)
            }
        }
    }
}
