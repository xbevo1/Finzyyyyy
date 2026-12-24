package com.naveenapps.expensemanager.core.domain.usecase.transaction

import com.google.common.truth.Truth.assertThat
import com.naveenapps.expensemanager.core.domain.usecase.settings.filter.daterange.GetDateRangeUseCase
import com.naveenapps.expensemanager.core.model.Amount
import com.naveenapps.expensemanager.core.model.DateRangeModel
import com.naveenapps.expensemanager.core.model.DateRangeType
import com.naveenapps.expensemanager.core.model.Transaction
import com.naveenapps.expensemanager.core.repository.AccountRepository
import com.naveenapps.expensemanager.core.repository.CategoryRepository
import com.naveenapps.expensemanager.core.repository.SettingsRepository
import com.naveenapps.expensemanager.core.repository.TransactionRepository
import com.naveenapps.expensemanager.core.testing.BaseCoroutineTest
import com.naveenapps.expensemanager.core.testing.FAKE_ACCOUNT
import com.naveenapps.expensemanager.core.testing.FAKE_CATEGORY
import com.naveenapps.expensemanager.core.testing.FAKE_EXPENSE_TRANSACTION
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.mock
import org.mockito.kotlin.whenever

/** Keeps one list open and checks that every kind of edit shows up in it. */
@OptIn(ExperimentalCoroutinesApi::class)
class GetTransactionWithFilterUseCaseTest : BaseCoroutineTest() {
    private val categories = MutableStateFlow(listOf(FAKE_CATEGORY))
    private val accounts = MutableStateFlow(listOf(FAKE_ACCOUNT))
    private val stored = MutableStateFlow(listOf(FAKE_EXPENSE_TRANSACTION))
    private val selectedCategories = MutableStateFlow<List<String>?>(emptyList())

    private val accountRepository: AccountRepository = mock()
    private val categoryRepository: CategoryRepository = mock()
    private val settingsRepository: SettingsRepository = mock()
    private val getDateRangeUseCase: GetDateRangeUseCase = mock()
    private val transactionRepository: TransactionRepository = mock()

    private var shown: List<Transaction> = emptyList()

    private fun openList(body: suspend (settle: () -> Unit) -> Unit) = runTest {
        whenever(accountRepository.getAccounts()).thenReturn(accounts)
        whenever(categoryRepository.getCategories()).thenReturn(categories)
        whenever(settingsRepository.getTransactionTypes()).thenReturn(flowOf(emptyList()))
        whenever(settingsRepository.getCategories()).thenReturn(selectedCategories)
        whenever(settingsRepository.getAccounts()).thenReturn(flowOf(emptyList()))
        whenever(getDateRangeUseCase.invoke()).thenReturn(
            flowOf(DateRangeModel(name = "", description = "", type = DateRangeType.ALL, dateRanges = listOf(0L, Long.MAX_VALUE))),
        )
        whenever(transactionRepository.getAllFilteredTransaction(any(), any(), any())).thenAnswer { call ->
            val accountIds = call.getArgument<List<String>>(0)
            val categoryIds = call.getArgument<List<String>>(1)
            stored.map { rows -> rows.filter { it.fromAccountId in accountIds && it.categoryId in categoryIds } }
        }
        GetTransactionWithFilterUseCase(
            accountRepository, categoryRepository, settingsRepository, getDateRangeUseCase, transactionRepository,
        ).invoke().onEach { shown = it.orEmpty() }.launchIn(backgroundScope)
        runCurrent()
        assertThat(shown).hasSize(1)
        body { runCurrent() }
    }

    @Test
    fun `row stays when it moves to a category created after the list opened`() = openList { settle ->
        categories.value += FAKE_CATEGORY.copy(id = "new")
        stored.value = listOf(FAKE_EXPENSE_TRANSACTION.copy(categoryId = "new"))
        settle()

        assertThat(shown.map { it.categoryId }).containsExactly("new")
    }

    @Test
    fun `row stays when it moves to an account created after the list opened`() = openList { settle ->
        accounts.value += FAKE_ACCOUNT.copy(id = "new")
        stored.value = listOf(FAKE_EXPENSE_TRANSACTION.copy(fromAccountId = "new"))
        settle()

        assertThat(shown.map { it.fromAccountId }).containsExactly("new")
    }

    @Test
    fun `amount and merchant edits and deletes show immediately`() = openList { settle ->
        stored.value = listOf(FAKE_EXPENSE_TRANSACTION.copy(amount = Amount(5.0), notes = "Edited"))
        settle()
        assertThat(shown.single().amount.amount).isEqualTo(5.0)
        assertThat(shown.single().notes).isEqualTo("Edited")

        stored.value = emptyList()
        settle()
        assertThat(shown).isEmpty()
    }

    @Test
    fun `a category filter chosen by the user still applies`() = openList { settle ->
        categories.value += FAKE_CATEGORY.copy(id = "new")
        selectedCategories.value = listOf("new")
        settle()

        assertThat(shown).isEmpty()
    }
}
