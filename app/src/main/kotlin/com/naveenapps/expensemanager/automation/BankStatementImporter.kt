package com.naveenapps.expensemanager.automation

import android.content.Context
import com.naveenapps.expensemanager.core.domain.usecase.account.GetAllAccountsUseCase
import com.naveenapps.expensemanager.core.domain.usecase.account.UpdateAccountUseCase
import com.naveenapps.expensemanager.core.domain.usecase.category.AddCategoryUseCase
import com.naveenapps.expensemanager.core.domain.usecase.category.GetAllCategoryUseCase
import com.naveenapps.expensemanager.core.domain.usecase.transaction.AddTransactionUseCase
import com.naveenapps.expensemanager.core.domain.usecase.transaction.FindTransactionByIdUseCase
import com.naveenapps.expensemanager.core.model.Account
import com.naveenapps.expensemanager.core.model.AccountType
import com.naveenapps.expensemanager.core.model.Amount
import com.naveenapps.expensemanager.core.model.Category
import com.naveenapps.expensemanager.core.model.CategoryType
import com.naveenapps.expensemanager.core.model.Resource
import com.naveenapps.expensemanager.core.model.StoredIcon
import com.naveenapps.expensemanager.core.model.Transaction
import com.naveenapps.expensemanager.core.model.TransactionType
import com.naveenapps.expensemanager.core.repository.SettingsRepository
import com.naveenapps.expensemanager.core.repository.TransactionRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.firstOrNull
import org.koin.core.context.GlobalContext
import java.util.Date
import java.util.Locale

data class StatementImportResult(
    val imported: Int,
    val skippedDuplicates: Int,
    val failed: Int,
    val accountName: String,
    val openingBalanceApplied: Boolean,
    val expectedClosingBalance: Double?,
    val calculatedClosingBalance: Double?,
)

class BankStatementImporter(@Suppress("UNUSED_PARAMETER") context: Context) {
    private val koin get() = GlobalContext.get()
    private val getAllAccountsUseCase: GetAllAccountsUseCase get() = koin.get()
    private val updateAccountUseCase: UpdateAccountUseCase get() = koin.get()
    private val getAllCategoryUseCase: GetAllCategoryUseCase get() = koin.get()
    private val addCategoryUseCase: AddCategoryUseCase get() = koin.get()
    private val addTransactionUseCase: AddTransactionUseCase get() = koin.get()
    private val findTransactionByIdUseCase: FindTransactionByIdUseCase get() = koin.get()
    private val settingsRepository: SettingsRepository get() = koin.get()
    private val transactionRepository: TransactionRepository get() = koin.get()

    suspend fun import(statement: ParsedStatement): StatementImportResult {
        require(statement.currencyCode.equals("AED", ignoreCase = true)) {
            "This importer currently expects an AED ADCB statement."
        }
        var account = resolveDefaultAccount() ?: error("No account is available")
        val existingTransactions = transactionRepository.getAllTransaction().first().orEmpty()
        val shouldApplyOpeningBalance = existingTransactions.isEmpty() && statement.openingBalance != null
        if (shouldApplyOpeningBalance) {
            val updated = account.copy(amount = statement.openingBalance ?: account.amount, updatedOn = Date())
            if (updateAccountUseCase(updated) is Resource.Success) account = updated
        }

        var imported = 0
        var duplicates = 0
        var failed = 0

        for (row in statement.rows) {
            if (findTransactionByIdUseCase.invoke(row.sourceId) is Resource.Success) {
                duplicates++
                continue
            }
            val type = when (row.kind) {
                ParsedTransactionKind.INCOME,
                ParsedTransactionKind.REFUND,
                    -> TransactionType.INCOME
                ParsedTransactionKind.EXPENSE,
                ParsedTransactionKind.TRANSFER_OUT,
                    -> TransactionType.EXPENSE
            }
            val categoryType = if (type == TransactionType.INCOME) CategoryType.INCOME else CategoryType.EXPENSE
            val category = resolveCategory(row.suggestedCategory, categoryType)
            if (category == null) {
                failed++
                continue
            }
            val amount = if (row.creditAmount > 0.0) row.creditAmount else row.debitAmount
            val notes = buildString {
                append(row.merchant)
                if (row.kind == ParsedTransactionKind.TRANSFER_OUT) {
                    append(" · Outgoing bank transfer; change to an internal transfer if it was between your own accounts")
                }
                if (row.description.isNotBlank() && !row.description.equals(row.merchant, ignoreCase = true)) {
                    append(" · ").append(row.description)
                }
                if (row.reference.isNotBlank()) append(" · Ref ").append(row.reference)
                append(" · Imported locally from ADCB CSV")
            }.take(500)
            val transaction = Transaction(
                id = row.sourceId,
                notes = notes,
                categoryId = category.id,
                fromAccountId = account.id,
                toAccountId = null,
                amount = Amount(amount),
                imagePath = "",
                type = type,
                createdOn = row.postedAt,
                updatedOn = Date(),
            )
            when (addTransactionUseCase(transaction)) {
                is Resource.Success -> imported++
                is Resource.Error -> failed++
            }
        }
        val calculated = getAllAccountsUseCase().first().firstOrNull { it.id == account.id }?.amount
        return StatementImportResult(
            imported = imported,
            skippedDuplicates = duplicates,
            failed = failed,
            accountName = account.name,
            openingBalanceApplied = shouldApplyOpeningBalance,
            expectedClosingBalance = statement.closingBalance,
            calculatedClosingBalance = calculated,
        )
    }

    private suspend fun resolveDefaultAccount(): Account? {
        val accounts = getAllAccountsUseCase().first()
        val preferredId = settingsRepository.getDefaultAccount().firstOrNull()
        return accounts.firstOrNull { it.id == preferredId }
            ?: accounts.firstOrNull { it.name.contains("bank", ignoreCase = true) }
            ?: accounts.firstOrNull { it.type == AccountType.REGULAR }
            ?: accounts.firstOrNull()
    }

    private suspend fun resolveCategory(name: String, type: CategoryType): Category? {
        val categories = getAllCategoryUseCase().first()
        categories.firstOrNull { it.name.equals(name, ignoreCase = true) && it.type == type }?.let { return it }
        val now = Date()
        val id = "import-category-${name.lowercase(Locale.ENGLISH).replace(Regex("[^a-z0-9]+"), "-")}-${type.name.lowercase()}"
        val category = Category(
            id = id,
            name = name,
            type = type,
            storedIcon = when (name) {
                "Refunds" -> StoredIcon("redeem", "#26A69A")
                "Transfers" -> StoredIcon("account_balance_wallet", "#7E57C2")
                "Bank Fees" -> StoredIcon("payments", "#78909C")
                "Groceries" -> StoredIcon("shopping_cart", "#66BB6A")
                "Salary" -> StoredIcon("savings", "#4CAF50")
                "Gift" -> StoredIcon("featured_seasonal_and_gifts", "#E65100")
                "Food" -> StoredIcon("restaurant", "#9C27B0")
                "Transportation" -> StoredIcon("travel", "#03A9F4")
                "Leisure" -> StoredIcon("flights_and_hotels", "#3F51B5")
                "Health" -> StoredIcon("home_health", "#673AB7")
                "Utilities" -> StoredIcon("other_admission", "#00BCD4")
                else -> StoredIcon("shopping_cart", "#2196F3")
            },
            createdOn = now,
            updatedOn = now,
        )
        return when (addCategoryUseCase(category)) {
            is Resource.Success -> category
            is Resource.Error -> getAllCategoryUseCase().first().firstOrNull {
                it.name.equals(name, ignoreCase = true) && it.type == type
            }
        }
    }
}
