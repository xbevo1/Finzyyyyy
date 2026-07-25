package com.naveenapps.expensemanager.automation

import android.content.Context
import com.naveenapps.expensemanager.core.domain.usecase.account.GetAllAccountsUseCase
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
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.firstOrNull
import org.koin.core.context.GlobalContext
import java.security.MessageDigest
import java.util.Date
import java.util.Locale

sealed class AutomationSaveResult {
    data class Saved(val transactionId: String, val amountAed: Double, val category: String) : AutomationSaveResult()
    data object Duplicate : AutomationSaveResult()
    data object QueuedForRate : AutomationSaveResult()
    data class PendingRefund(val amount: Double, val currencyCode: String, val merchant: String) : AutomationSaveResult()
    data class Failed(val reason: String) : AutomationSaveResult()
}

class AutomationTransactionWriter(private val context: Context) {
    private val koin get() = GlobalContext.get()
    private val getAllAccountsUseCase: GetAllAccountsUseCase get() = koin.get()
    private val getAllCategoryUseCase: GetAllCategoryUseCase get() = koin.get()
    private val addCategoryUseCase: AddCategoryUseCase get() = koin.get()
    private val addTransactionUseCase: AddTransactionUseCase get() = koin.get()
    private val findTransactionByIdUseCase: FindTransactionByIdUseCase get() = koin.get()
    private val settingsRepository: SettingsRepository get() = koin.get()
    private val currencyRateClient = CurrencyRateClient(context)

    suspend fun save(
        parsed: ParsedBankNotification,
        sourceId: String = stableNotificationId(parsed),
        allowQueue: Boolean = true,
    ): AutomationSaveResult {
        // The ADCB refund alert says the balance will be credited later. Do not inflate the
        // account balance before the actual credit notification arrives.
        if (parsed.kind == ParsedTransactionKind.REFUND && parsed.isPending) {
            PendingRefundStore(context).add(parsed)
            return AutomationSaveResult.PendingRefund(parsed.amount, parsed.currencyCode, parsed.merchant)
        }
        if (findTransactionByIdUseCase.invoke(sourceId) is Resource.Success) {
            return AutomationSaveResult.Duplicate
        }

        val matchedRefund = if (
            parsed.kind == ParsedTransactionKind.INCOME &&
            !parsed.merchant.equals("Salary", ignoreCase = true)
        ) {
            PendingRefundStore(context).takeMatch(parsed.amount, parsed.currencyCode, parsed.occurredAt)
        } else {
            null
        }
        val effectiveParsed = matchedRefund?.let {
            parsed.copy(
                kind = ParsedTransactionKind.REFUND,
                merchant = it.merchant,
                isPending = false,
            )
        } ?: parsed

        val rate = if (effectiveParsed.currencyCode.equals("AED", ignoreCase = true)) {
            1.0
        } else {
            currencyRateClient.getHistoricalRate(
                effectiveParsed.currencyCode,
                "AED",
                effectiveParsed.occurredAt,
            ) ?: if (allowQueue) {
                PendingTransactionQueue(context).add(sourceId, effectiveParsed)
                ForeignRateRetryWorker.enqueue(context)
                return AutomationSaveResult.QueuedForRate
            } else {
                return AutomationSaveResult.Failed("Exchange rate unavailable")
            }
        }
        val baseAed = effectiveParsed.amount * rate
        val feeAed = effectiveParsed.foreignFeePercent?.let { baseAed * it / 100.0 } ?: 0.0
        val amountAed = baseAed + feeAed

        val fromAccount = resolveDefaultAccount()
            ?: return AutomationSaveResult.Failed("No account is available")
        val categoryName = categoryFor(effectiveParsed)
        val categoryType = if (
            effectiveParsed.kind == ParsedTransactionKind.INCOME ||
            effectiveParsed.kind == ParsedTransactionKind.REFUND
        ) {
            CategoryType.INCOME
        } else {
            CategoryType.EXPENSE
        }
        val category = resolveCategory(categoryName, categoryType)
            ?: return AutomationSaveResult.Failed("Category could not be created")
        val transactionType = when (effectiveParsed.kind) {
            ParsedTransactionKind.INCOME,
            ParsedTransactionKind.REFUND,
                -> TransactionType.INCOME
            ParsedTransactionKind.EXPENSE,
            ParsedTransactionKind.TRANSFER_OUT,
                -> TransactionType.EXPENSE
        }
        val notes = buildList {
            add(effectiveParsed.merchant)
            if (effectiveParsed.kind == ParsedTransactionKind.TRANSFER_OUT) {
                add("Outgoing bank transfer; review and change to an internal transfer if it was between your own accounts")
            }
            if (!effectiveParsed.currencyCode.equals("AED", ignoreCase = true)) {
                add(
                    "Original ${effectiveParsed.currencyCode.uppercase(Locale.ENGLISH)} " +
                        "${formatAmount(effectiveParsed.amount)}; estimated AED ${formatAmount(amountAed)} " +
                        "at rate ${formatRate(rate)}" +
                        (effectiveParsed.foreignFeePercent?.let { "; fee $it%" } ?: ""),
                )
            }
            add("Automatically captured from an ADCB notification")
        }.joinToString(" · ").take(500)

        val transaction = Transaction(
            id = sourceId,
            notes = notes,
            categoryId = category.id,
            fromAccountId = fromAccount.id,
            toAccountId = null,
            amount = Amount(amountAed),
            imagePath = "",
            type = transactionType,
            createdOn = effectiveParsed.occurredAt,
            updatedOn = Date(),
        )
        return when (val result = addTransactionUseCase(transaction)) {
            is Resource.Success -> {
                PendingTransactionQueue(context).remove(sourceId)
                AutomationSaveResult.Saved(sourceId, amountAed, category.name)
            }
            is Resource.Error -> AutomationSaveResult.Failed(
                result.exception.message ?: "Could not save transaction",
            )
        }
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
        val category = Category(
            id = "auto-category-${name.lowercase(Locale.ENGLISH).replace(Regex("[^a-z0-9]+"), "-")}-${type.name.lowercase()}",
            name = name,
            type = type,
            storedIcon = categoryIcon(name),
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

    private fun categoryFor(parsed: ParsedBankNotification): String {
        if (parsed.kind == ParsedTransactionKind.REFUND) return "Refunds"
        if (parsed.kind == ParsedTransactionKind.TRANSFER_OUT) return "Transfers"
        if (parsed.kind == ParsedTransactionKind.INCOME) {
            return if (parsed.merchant.equals("Salary", ignoreCase = true)) "Salary" else "Gift"
        }
        val merchant = parsed.merchant.uppercase(Locale.ENGLISH)
        return when {
            listOf("MCDONALD", "TALABAT", "NOON FOOD", "RESTAURANT", "CAFE", "COFFEE", "KFC", "BURGER", "PIZZA").any(merchant::contains) -> "Food"
            listOf("LULU", "CARREFOUR", "HYPER", "GROCERY", "SUPERMARKET", "AMAZON NOW", "NOON MINUT").any(merchant::contains) -> "Groceries"
            listOf("CAREEM", "UBER", "TAXI", "ADNOC", "FUEL", "PETROL").any(merchant::contains) -> "Transportation"
            listOf("BOOKING", "HOTEL", "EGYPTAIR", "ETIHAD", "FLIGHT", "TRIP.COM").any(merchant::contains) -> "Leisure"
            listOf("PHARM", "CLINIC", "HOSPITAL").any(merchant::contains) -> "Health"
            listOf("GOOGLE", "NETFLIX", "SPOTIFY").any(merchant::contains) -> "Utilities"
            else -> "Shopping"
        }
    }

    private fun categoryIcon(name: String): StoredIcon = when (name) {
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
    }

    companion object {
        fun stableNotificationId(parsed: ParsedBankNotification): String {
            val bucket = parsed.occurredAt.time / (5 * 60 * 1000L)
            val source = listOf(
                parsed.kind.name,
                formatAmount(parsed.amount),
                parsed.currencyCode.uppercase(Locale.ENGLISH),
                parsed.merchant.uppercase(Locale.ENGLISH).replace(Regex("\\s+"), " "),
                bucket.toString(),
            ).joinToString("|")
            val digest = MessageDigest.getInstance("SHA-256").digest(source.toByteArray())
            return "notification-" + digest.take(16).joinToString("") { "%02x".format(it) }
        }

        private fun formatAmount(value: Double): String = String.format(Locale.US, "%.2f", value)
        private fun formatRate(value: Double): String = String.format(Locale.US, "%.6f", value)
    }
}
