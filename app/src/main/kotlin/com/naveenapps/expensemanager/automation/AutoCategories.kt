package com.naveenapps.expensemanager.automation

import com.naveenapps.expensemanager.core.banking.DefaultMerchantCategories
import com.naveenapps.expensemanager.core.banking.MerchantNormalizer
import com.naveenapps.expensemanager.core.banking.ParsedTransactionKind
import com.naveenapps.expensemanager.core.model.Category
import com.naveenapps.expensemanager.core.model.CategoryType
import com.naveenapps.expensemanager.core.model.Resource
import com.naveenapps.expensemanager.core.model.StoredIcon
import com.naveenapps.expensemanager.core.model.TransactionType
import com.naveenapps.expensemanager.core.repository.CategoryRepository
import com.naveenapps.expensemanager.core.repository.MerchantRuleRepository
import kotlinx.coroutines.flow.first
import java.util.Date

val ParsedTransactionKind.transactionType: TransactionType
    get() = if (isCredit) TransactionType.INCOME else TransactionType.EXPENSE

/** Picks a category for a captured transaction: the user's rule first, then the shipped default. */
class AutoCategories(
    private val categoryRepository: CategoryRepository,
    private val merchantRuleRepository: MerchantRuleRepository,
) {
    suspend fun categoryFor(kind: ParsedTransactionKind, merchant: String?): Category? {
        val categories = categoryRepository.getCategories().first()
        MerchantNormalizer.key(merchant)
            ?.let { merchantRuleRepository.findCategoryId(it, kind.transactionType) }
            ?.let { id -> categories.firstOrNull { it.id == id } }
            ?.let { return it }
        return findOrCreate(categories, DefaultMerchantCategories.categoryFor(kind, merchant), kind)
    }

    private suspend fun findOrCreate(
        categories: List<Category>,
        name: String,
        kind: ParsedTransactionKind,
    ): Category? {
        val type = if (kind.isCredit) CategoryType.INCOME else CategoryType.EXPENSE
        val suffix = "${name.lowercase().replace(Regex("[^a-z0-9]+"), "-")}-${type.name.lowercase()}"
        // Also look up by id: the user may have renamed the category. Inserting the same id again
        // would replace the row, and the database would then delete all its transactions.
        val ids = listOfNotNull(seededIds[name], "auto-category-$suffix", "import-category-$suffix")
        categories.firstOrNull { it.type == type && it.name.equals(name, ignoreCase = true) }?.let { return it }
        categories.firstOrNull { it.type == type && it.id in ids }?.let { return it }

        val now = Date()
        val category = Category(
            id = "auto-category-$suffix",
            name = name,
            type = type,
            storedIcon = icons[name] ?: StoredIcon("shopping_cart", "#2196F3"),
            createdOn = now,
            updatedOn = now,
        )
        if (categories.any { it.id == category.id }) return null
        return category.takeIf { categoryRepository.addCategory(it) is Resource.Success }
    }

    companion object {
        /** Ids from PreloadDatabaseInitializer.BASE_CATEGORY_LIST. */
        private val seededIds = mapOf(
            "Food" to "3", "Health" to "4", "Leisure" to "5", "Shopping" to "6",
            "Transportation" to "7", "Utilities" to "8", "Salary" to "9", "Gift" to "10",
        )
        private val icons = mapOf(
            "Refunds" to StoredIcon("redeem", "#26A69A"),
            "Transfers" to StoredIcon("account_balance_wallet", "#7E57C2"),
            "Bank Fees" to StoredIcon("payments", "#78909C"),
            "Groceries" to StoredIcon("shopping_cart", "#66BB6A"),
            "Salary" to StoredIcon("savings", "#4CAF50"),
            "Gift" to StoredIcon("featured_seasonal_and_gifts", "#E65100"),
            "Food" to StoredIcon("restaurant", "#9C27B0"),
            "Transportation" to StoredIcon("travel", "#03A9F4"),
            "Leisure" to StoredIcon("flights_and_hotels", "#3F51B5"),
            "Health" to StoredIcon("home_health", "#673AB7"),
            "Utilities" to StoredIcon("other_admission", "#00BCD4"),
        )
    }
}
