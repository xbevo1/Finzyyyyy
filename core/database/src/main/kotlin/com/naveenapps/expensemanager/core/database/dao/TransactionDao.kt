package com.naveenapps.expensemanager.core.database.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Transaction
import com.naveenapps.expensemanager.core.database.entity.TransactionEntity
import com.naveenapps.expensemanager.core.database.entity.TransactionRelation
import kotlinx.coroutines.flow.Flow
import java.util.Date

@Dao
interface TransactionDao : BaseDao<TransactionEntity> {

    @Query("SELECT * from `transaction` WHERE id=:id")
    fun findById(id: String): TransactionEntity?

    @Query("SELECT * FROM `transaction`")
    fun getAllTransaction(): Flow<List<TransactionRelation>?>

    @Query(
        """
        SELECT * FROM `transaction`
        WHERE `transaction`.from_account_id IN(:accounts) 
        AND `transaction`.category_id IN(:categories)
        AND `transaction`.type IN(:transactionTypes)
        ORDER BY `transaction`.created_on DESC
        """,
    )
    fun getAllFilteredTransaction(
        accounts: List<String>,
        categories: List<String>,
        transactionTypes: List<Int>,
    ): Flow<List<TransactionRelation>?>

    @Query(
        """
        SELECT * FROM `transaction`
        WHERE `transaction`.from_account_id IN(:accounts) 
        AND `transaction`.category_id IN(:categories)
        AND `transaction`.type IN(:transactionTypes)
        AND `transaction`.created_on BETWEEN :fromDate AND :toDate
        ORDER BY `transaction`.created_on DESC
        """,
    )
    fun getFilteredTransaction(
        accounts: List<String>,
        categories: List<String>,
        transactionTypes: List<Int>,
        fromDate: Long,
        toDate: Long,
    ): Flow<List<TransactionRelation>?>

    /**
     * Money moved at [on] without the bank stating a balance. The last known balance stays as it
     * is and is only marked out of date: the app never works out a balance itself.
     */
    @Query(
        """
        UPDATE account SET is_balance_stale = 1
        WHERE id = :accountId AND balance_confirmed_on IS NOT NULL AND balance_confirmed_on < :on
        """,
    )
    suspend fun markBalanceStale(accountId: String, on: Date)

    @Transaction
    suspend fun insertTransaction(transactionEntity: TransactionEntity): Long {
        val id = insert(transactionEntity)
        if (id != -1L) {
            markBalanceStale(transactionEntity.fromAccountId, transactionEntity.createdOn)
            transactionEntity.toAccountId?.let { markBalanceStale(it, transactionEntity.createdOn) }
        }
        return id
    }
}
