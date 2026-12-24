package com.naveenapps.expensemanager.core.repository

import com.naveenapps.expensemanager.core.model.TransactionType

/** Categories the user chose for merchants. These always win over the shipped defaults. */
interface MerchantRuleRepository {

    suspend fun findCategoryId(merchantKey: String, type: TransactionType): String?

    suspend fun saveRule(merchantKey: String, merchantName: String, type: TransactionType, categoryId: String)

    /** How many saved transactions from this merchant are in a different category. */
    suspend fun countInOtherCategories(merchantKey: String, type: TransactionType, categoryId: String): Int

    suspend fun moveAllToCategory(merchantKey: String, type: TransactionType, categoryId: String): Int
}
