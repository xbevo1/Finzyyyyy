package com.naveenapps.expensemanager.feature.transaction.create

import org.mockito.kotlin.verify
import org.mockito.kotlin.never
import com.naveenapps.expensemanager.core.repository.MerchantRuleRepository
import com.naveenapps.expensemanager.core.banking.MerchantNormalizer
import androidx.lifecycle.SavedStateHandle
import com.google.common.truth.Truth.assertThat
import com.naveenapps.expensemanager.core.domain.usecase.account.GetAllAccountsUseCase
import com.naveenapps.expensemanager.core.domain.usecase.category.GetAllCategoryUseCase
import com.naveenapps.expensemanager.core.domain.usecase.settings.currency.GetCurrencyUseCase
import com.naveenapps.expensemanager.core.domain.usecase.settings.currency.GetDefaultCurrencyUseCase
import com.naveenapps.expensemanager.core.domain.usecase.settings.currency.GetFormattedAmountUseCase
import com.naveenapps.expensemanager.core.domain.usecase.transaction.AddTransactionUseCase
import com.naveenapps.expensemanager.core.domain.usecase.transaction.DeleteTransactionUseCase
import com.naveenapps.expensemanager.core.domain.usecase.transaction.FindTransactionByIdUseCase
import com.naveenapps.expensemanager.core.domain.usecase.transaction.UpdateTransactionUseCase
import com.naveenapps.expensemanager.core.model.AccountUiModel
import com.naveenapps.expensemanager.core.model.Amount
import com.naveenapps.expensemanager.core.model.Category
import com.naveenapps.expensemanager.core.model.CategoryType
import com.naveenapps.expensemanager.core.model.Currency
import com.naveenapps.expensemanager.core.model.StoredIcon
import com.naveenapps.expensemanager.core.model.TextFieldValue
import com.naveenapps.expensemanager.core.model.Transaction
import com.naveenapps.expensemanager.core.model.TransactionType
import com.naveenapps.expensemanager.core.navigation.AppComposeNavigator
import com.naveenapps.expensemanager.core.repository.SettingsRepository
import com.naveenapps.expensemanager.core.settings.domain.repository.NumberFormatRepository
import com.naveenapps.expensemanager.core.testing.BaseCoroutineTest
import com.naveenapps.expensemanager.core.testing.FAKE_EXPENSE_TRANSACTION
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.flowOf
import org.junit.Test
import org.mockito.kotlin.mock
import org.mockito.kotlin.whenever
import com.naveenapps.expensemanager.core.model.Resource
import com.naveenapps.expensemanager.core.navigation.ExpenseManagerArgsNames
import com.naveenapps.expensemanager.core.testing.FAKE_ACCOUNT
import com.naveenapps.expensemanager.core.testing.FAKE_SECOND_ACCOUNT
import com.naveenapps.expensemanager.core.testing.FAKE_INCOME_TRANSACTION
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.mockito.kotlin.any
import java.util.Date

@OptIn(ExperimentalCoroutinesApi::class)
class TransactionCreateViewModelTest : BaseCoroutineTest() {

    private val getCurrencyUseCase: GetCurrencyUseCase = mock()
    private val getAllAccountsUseCase: GetAllAccountsUseCase = mock()
    private val getAllCategoryUseCase: GetAllCategoryUseCase = mock()
    private val getDefaultCurrencyUseCase: GetDefaultCurrencyUseCase = mock()
    private val getFormattedAmountUseCase: GetFormattedAmountUseCase = mock()
    private val findTransactionByIdUseCase: FindTransactionByIdUseCase = mock()
    private val addTransactionUseCase: AddTransactionUseCase = mock()
    private val updateTransactionUseCase: UpdateTransactionUseCase = mock()
    private val deleteTransactionUseCase: DeleteTransactionUseCase = mock()
    private val settingsRepository: SettingsRepository = mock()
    private val appComposeNavigator: AppComposeNavigator = mock()
    private val numberFormatRepository: NumberFormatRepository = mock()

    private val merchantRuleRepository: MerchantRuleRepository = mock()
    private lateinit var viewModel: TransactionCreateViewModel

    private val fakeCurrency = Currency(symbol = "$", name = "USD")

    private val fakeFromAccount = AccountUiModel(
        id = "from-account-id",
        name = "Checking",
        storedIcon = StoredIcon(name = "ic_wallet", backgroundColor = "#000000"),
        amount = Amount(1000.0),
        amountTextColor = 0,
    )

    private val fakeToAccount = AccountUiModel(
        id = "to-account-id",
        name = "Savings",
        storedIcon = StoredIcon(name = "ic_wallet", backgroundColor = "#000000"),
        amount = Amount(500.0),
        amountTextColor = 0,
    )

    private val fakeCategory = Category(
        id = "category-id",
        name = "Food",
        type = CategoryType.EXPENSE,
        storedIcon = StoredIcon(name = "ic_food", backgroundColor = "#FF0000"),
        createdOn = Date(),
        updatedOn = Date(),
    )

    override fun onCreate() {
        super.onCreate()

        whenever(getDefaultCurrencyUseCase.invoke()).thenReturn(fakeCurrency)
        whenever(numberFormatRepository.formatForEditing(0.0)).thenReturn("0.00")
        whenever(getCurrencyUseCase.invoke()).thenReturn(flowOf(fakeCurrency))
        whenever(getAllAccountsUseCase.invoke()).thenReturn(flowOf(emptyList()))
        whenever(getAllCategoryUseCase.invoke()).thenReturn(flowOf(emptyList()))
        whenever(settingsRepository.getDefaultAccount()).thenReturn(flowOf(null))
        whenever(settingsRepository.getDefaultIncomeCategory()).thenReturn(flowOf(null))
        whenever(settingsRepository.getDefaultExpenseCategory()).thenReturn(flowOf(null))

        viewModel = TransactionCreateViewModel(
            savedStateHandle = SavedStateHandle(),
            getCurrencyUseCase = getCurrencyUseCase,
            getAllAccountsUseCase = getAllAccountsUseCase,
            getAllCategoryUseCase = getAllCategoryUseCase,
            getDefaultCurrencyUseCase = getDefaultCurrencyUseCase,
            getFormattedAmountUseCase = getFormattedAmountUseCase,
            findTransactionByIdUseCase = findTransactionByIdUseCase,
            addTransactionUseCase = addTransactionUseCase,
            updateTransactionUseCase = updateTransactionUseCase,
            deleteTransactionUseCase = deleteTransactionUseCase,
            settingsRepository = settingsRepository,
            merchantRuleRepository = merchantRuleRepository,
            appComposeNavigator = appComposeNavigator,
            numberFormatRepository = numberFormatRepository,
        )
    }

    // region helpers

    private fun buildState(
        notes: String = "Test notes",
        dateTime: Date = Date(),
        transactionType: TransactionType = TransactionType.EXPENSE,
        selectedCategory: Category = fakeCategory,
        selectedFromAccount: AccountUiModel = fakeFromAccount,
        selectedToAccount: AccountUiModel = fakeToAccount,
    ) = TransactionCreateState(
        amount = TextFieldValue(value = "100.00", valueError = false, onValueChange = null),
        notes = TextFieldValue(value = notes, valueError = false, onValueChange = null),
        dateTime = dateTime,
        transactionType = transactionType,
        currency = fakeCurrency,
        selectedCategory = selectedCategory,
        selectedFromAccount = selectedFromAccount,
        selectedToAccount = selectedToAccount,
        accounts = emptyList(),
        categories = emptyList(),
        accountSelection = AccountSelection.FROM_ACCOUNT,
        showDeleteDialog = false,
        showDeleteButton = false,
        showNumberPad = false,
        showCategorySelection = false,
        showAccountSelection = false,
        showDateSelection = false,
        showTimeSelection = false,
    )

    private fun setEditingTransaction(transaction: Transaction) {
        val field = TransactionCreateViewModel::class.java.getDeclaredField("editingTransaction")
        field.isAccessible = true
        field.set(viewModel, transaction)
    }

    // endregion

    // region toAccountId

    @Test
    fun `expense transaction sets toAccountId to null`() {
        val result = viewModel.buildTransactionFromState(
            buildState(transactionType = TransactionType.EXPENSE),
            amountValue = 100.0,
        )

        assertThat(result.toAccountId).isNull()
    }

    @Test
    fun `income transaction sets toAccountId to null`() {
        val result = viewModel.buildTransactionFromState(
            buildState(transactionType = TransactionType.INCOME),
            amountValue = 100.0,
        )

        assertThat(result.toAccountId).isNull()
    }

    @Test
    fun `transfer transaction sets toAccountId to the to-account id`() {
        val result = viewModel.buildTransactionFromState(
            buildState(
                transactionType = TransactionType.TRANSFER,
                selectedToAccount = fakeToAccount,
            ),
            amountValue = 100.0,
        )

        assertThat(result.toAccountId).isEqualTo(fakeToAccount.id)
    }

    // endregion

    // region id (create vs edit mode)

    @Test
    fun `create mode generates a non-blank id`() {
        val result = viewModel.buildTransactionFromState(buildState(), amountValue = 100.0)

        assertThat(result.id).isNotEmpty()
    }

    @Test
    fun `create mode generates a unique id on each call`() {
        val first = viewModel.buildTransactionFromState(buildState(), amountValue = 100.0)
        val second = viewModel.buildTransactionFromState(buildState(), amountValue = 100.0)

        assertThat(first.id).isNotEqualTo(second.id)
    }

    @Test
    fun `edit mode reuses the existing transaction id`() {
        setEditingTransaction(FAKE_EXPENSE_TRANSACTION.copy(id = "existing-id-123"))

        val result = viewModel.buildTransactionFromState(buildState(), amountValue = 100.0)

        assertThat(result.id).isEqualTo("existing-id-123")
    }

    // endregion

    // region field mapping

    @Test
    fun `maps notes from state`() {
        val result = viewModel.buildTransactionFromState(
            buildState(notes = "Dinner at restaurant"),
            amountValue = 100.0,
        )

        assertThat(result.notes).isEqualTo("Dinner at restaurant")
    }

    @Test
    fun `maps categoryId from the selected category`() {
        val result = viewModel.buildTransactionFromState(
            buildState(selectedCategory = fakeCategory),
            amountValue = 100.0,
        )

        assertThat(result.categoryId).isEqualTo(fakeCategory.id)
    }

    @Test
    fun `maps fromAccountId from the selected from-account`() {
        val result = viewModel.buildTransactionFromState(
            buildState(selectedFromAccount = fakeFromAccount),
            amountValue = 100.0,
        )

        assertThat(result.fromAccountId).isEqualTo(fakeFromAccount.id)
    }

    @Test
    fun `maps transaction type from state`() {
        TransactionType.entries.forEach { type ->
            val result = viewModel.buildTransactionFromState(
                buildState(transactionType = type),
                amountValue = 100.0,
            )

            assertThat(result.type).isEqualTo(type)
        }
    }

    @Test
    fun `maps amount from the amountValue parameter`() {
        val result = viewModel.buildTransactionFromState(buildState(), amountValue = 250.75)

        assertThat(result.amount.amount).isEqualTo(250.75)
    }

    @Test
    fun `maps state dateTime as createdOn`() {
        val fixedDate = Date(1_000_000_000L)

        val result = viewModel.buildTransactionFromState(
            buildState(dateTime = fixedDate),
            amountValue = 100.0,
        )

        assertThat(result.createdOn).isEqualTo(fixedDate)
    }

    @Test
    fun `sets updatedOn to the current time`() {
        val before = Date()
        val result = viewModel.buildTransactionFromState(buildState(), amountValue = 100.0)
        val after = Date()

        assertThat(result.updatedOn.time).isAtLeast(before.time)
        assertThat(result.updatedOn.time).isAtMost(after.time)
    }

    @Test
    fun `sets imagePath to empty string`() {
        val result = viewModel.buildTransactionFromState(buildState(), amountValue = 100.0)

        assertThat(result.imagePath).isEmpty()
    }

    // endregion

    // region selection survives list updates

    private val salary = fakeCategory.copy(id = "salary", name = "Salary", type = CategoryType.INCOME)
    private val gift = fakeCategory.copy(id = "gift", name = "Gift", type = CategoryType.INCOME)
    private val categoryFlow = MutableStateFlow(listOf(fakeCategory, salary, gift))
    private val accountFlow = MutableStateFlow(listOf(FAKE_ACCOUNT, FAKE_SECOND_ACCOUNT))

    private suspend fun editingViewModel(transaction: Transaction): TransactionCreateViewModel {
        whenever(getAllCategoryUseCase.invoke()).thenReturn(categoryFlow)
        whenever(getAllAccountsUseCase.invoke()).thenReturn(accountFlow)
        whenever(getFormattedAmountUseCase.invoke(any(), any())).thenReturn(Amount(0.0, "0"))
        whenever(numberFormatRepository.formatForEditing(any<Double>())).thenReturn("10.00")
        whenever(findTransactionByIdUseCase.invoke(transaction.id)).thenReturn(Resource.Success(transaction))
        return TransactionCreateViewModel(
            savedStateHandle = SavedStateHandle(mapOf(ExpenseManagerArgsNames.ID to transaction.id)),
            getCurrencyUseCase = getCurrencyUseCase,
            getAllAccountsUseCase = getAllAccountsUseCase,
            getAllCategoryUseCase = getAllCategoryUseCase,
            getDefaultCurrencyUseCase = getDefaultCurrencyUseCase,
            getFormattedAmountUseCase = getFormattedAmountUseCase,
            findTransactionByIdUseCase = findTransactionByIdUseCase,
            addTransactionUseCase = addTransactionUseCase,
            updateTransactionUseCase = updateTransactionUseCase,
            deleteTransactionUseCase = deleteTransactionUseCase,
            settingsRepository = settingsRepository,
            merchantRuleRepository = merchantRuleRepository,
            appComposeNavigator = appComposeNavigator,
            numberFormatRepository = numberFormatRepository,
        )
    }

    @Test
    fun `editing an income transaction keeps its own category`() = runTest {
        val editing = editingViewModel(
            FAKE_INCOME_TRANSACTION.copy(categoryId = gift.id, category = gift, fromAccount = FAKE_ACCOUNT),
        )
        runCurrent()

        assertThat(editing.state.value.selectedCategory.id).isEqualTo(gift.id)
    }

    @Test
    fun `an account update while editing keeps the chosen account and category`() = runTest {
        val editing = editingViewModel(
            FAKE_INCOME_TRANSACTION.copy(
                categoryId = gift.id,
                category = gift,
                fromAccountId = FAKE_SECOND_ACCOUNT.id,
                fromAccount = FAKE_SECOND_ACCOUNT,
            ),
        )
        runCurrent()
        accountFlow.value = listOf(FAKE_ACCOUNT.copy(name = "Changed"), FAKE_SECOND_ACCOUNT)
        categoryFlow.value = categoryFlow.value + fakeCategory.copy(id = "new-income", type = CategoryType.INCOME)
        runCurrent()

        assertThat(editing.state.value.selectedFromAccount.id).isEqualTo(FAKE_SECOND_ACCOUNT.id)
        assertThat(editing.state.value.selectedCategory.id).isEqualTo(gift.id)
    }

    @Test
    fun `a category created from the picker is selected`() = runTest {
        val editing = editingViewModel(
            FAKE_INCOME_TRANSACTION.copy(categoryId = gift.id, category = gift, fromAccount = FAKE_ACCOUNT),
        )
        runCurrent()
        editing.processAction(TransactionCreateAction.OpenCategoryCreate(null))
        categoryFlow.value = categoryFlow.value + fakeCategory.copy(id = "created", type = CategoryType.INCOME)
        runCurrent()

        assertThat(editing.state.value.selectedCategory.id).isEqualTo("created")
    }

    // endregion

    // region learning merchant categories

    private val captured = FAKE_INCOME_TRANSACTION.copy(
        categoryId = gift.id, category = gift, fromAccount = FAKE_ACCOUNT, merchant = "Acme LLC", merchantKey = "acme",
    )

    private suspend fun recategorise(pastCount: Int): TransactionCreateViewModel {
        val editing = editingViewModel(captured)
        whenever(numberFormatRepository.parseToDouble(any())).thenReturn(10.0)
        whenever(updateTransactionUseCase.invoke(any())).thenReturn(Resource.Success(true))
        whenever(merchantRuleRepository.countInOtherCategories(any(), any(), any())).thenReturn(pastCount)
        return editing
    }

    @Test
    fun `changing the category saves a rule and offers to update past transactions`() = runTest {
        val editing = recategorise(pastCount = 3)
        runCurrent()
        editing.processAction(TransactionCreateAction.SelectCategory(salary))
        editing.processAction(TransactionCreateAction.Save)
        runCurrent()

        val key = MerchantNormalizer.key("Acme LLC")!!
        verify(merchantRuleRepository).saveRule(key, "Acme LLC", TransactionType.INCOME, salary.id)
        assertThat(editing.state.value.pastUpdateOffer?.count).isEqualTo(3)
        verify(appComposeNavigator, never()).popBackStack()

        editing.processAction(TransactionCreateAction.UpdatePastTransactions)
        runCurrent()
        verify(merchantRuleRepository).moveAllToCategory(key, TransactionType.INCOME, salary.id)
        verify(appComposeNavigator).popBackStack()
    }

    @Test
    fun `declining leaves past transactions alone`() = runTest {
        val editing = recategorise(pastCount = 3)
        runCurrent()
        editing.processAction(TransactionCreateAction.SelectCategory(salary))
        editing.processAction(TransactionCreateAction.Save)
        runCurrent()
        editing.processAction(TransactionCreateAction.KeepPastTransactions)
        runCurrent()

        verify(merchantRuleRepository, never()).moveAllToCategory(any(), any(), any())
        verify(appComposeNavigator).popBackStack()
    }

    @Test
    fun `saving without changing the category learns nothing`() = runTest {
        val editing = recategorise(pastCount = 3)
        runCurrent()
        editing.processAction(TransactionCreateAction.Save)
        runCurrent()

        verify(merchantRuleRepository, never()).saveRule(any(), any(), any(), any())
        verify(appComposeNavigator).popBackStack()
    }

    // endregion
}
