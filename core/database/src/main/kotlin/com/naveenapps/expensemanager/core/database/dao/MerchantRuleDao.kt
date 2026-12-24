package com.naveenapps.expensemanager.core.database.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import com.naveenapps.expensemanager.core.database.entity.MerchantRuleEntity
import com.naveenapps.expensemanager.core.model.TransactionType

@Dao
interface MerchantRuleDao {
    @Upsert
    suspend fun save(rule: MerchantRuleEntity)

    @Query("SELECT category_id FROM merchant_rule WHERE merchant_key = :merchantKey AND transaction_type = :type")
    suspend fun findCategoryId(merchantKey: String, type: TransactionType): String?

    @Query(
        """
        SELECT COUNT(*) FROM `transaction`
        WHERE merchant_key = :merchantKey AND type = :type AND category_id != :categoryId
        """,
    )
    suspend fun countInOtherCategories(merchantKey: String, type: TransactionType, categoryId: String): Int

    @Query(
        """
        UPDATE `transaction` SET category_id = :categoryId
        WHERE merchant_key = :merchantKey AND type = :type AND category_id != :categoryId
        """,
    )
    suspend fun moveAllToCategory(merchantKey: String, type: TransactionType, categoryId: String): Int
}
