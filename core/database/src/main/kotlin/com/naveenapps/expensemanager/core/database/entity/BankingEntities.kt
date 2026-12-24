package com.naveenapps.expensemanager.core.database.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.naveenapps.expensemanager.core.model.TransactionType
import java.util.Date

/** A category the user chose for a merchant. Only user choices are stored here, never defaults. */
@Entity(
    tableName = "merchant_rule",
    primaryKeys = ["merchant_key", "transaction_type"],
    foreignKeys = [
        ForeignKey(
            entity = CategoryEntity::class,
            parentColumns = ["id"],
            childColumns = ["category_id"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("category_id")],
)
data class MerchantRuleEntity(
    @ColumnInfo(name = "merchant_key") val merchantKey: String,
    @ColumnInfo(name = "transaction_type") val transactionType: TransactionType,
    @ColumnInfo(name = "merchant_name") val merchantName: String,
    @ColumnInfo(name = "category_id") val categoryId: String,
    @ColumnInfo(name = "updated_on") val updatedOn: Date,
)

/** Remembers handled alerts to stop duplicates. The message itself is stored only as a hash. */
@Entity(tableName = "captured_alert", indices = [Index("text_hash"), Index("posted_at")])
data class CapturedAlertEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "text_hash") val textHash: String,
    @ColumnInfo(name = "bank_id") val bankId: String,
    @ColumnInfo(name = "source_package") val sourcePackage: String,
    @ColumnInfo(name = "is_credit") val isCredit: Boolean,
    @ColumnInfo(name = "amount") val amount: Double,
    @ColumnInfo(name = "currency_code") val currencyCode: String,
    @ColumnInfo(name = "merchant_key") val merchantKey: String?,
    @ColumnInfo(name = "account_hint") val accountHint: String?,
    @ColumnInfo(name = "balance") val balance: Double?,
    @ColumnInfo(name = "occurred_at") val occurredAt: Long,
    @ColumnInfo(name = "has_explicit_time") val hasExplicitTime: Boolean,
    @ColumnInfo(name = "posted_at") val postedAt: Long,
)

/** A bank message no parser understood, kept on the device until the user reviews it. */
@Entity(tableName = "unmatched_notification")
data class UnmatchedNotificationEntity(
    @PrimaryKey @ColumnInfo(name = "id") val id: String,
    @ColumnInfo(name = "bank_id") val bankId: String?,
    @ColumnInfo(name = "source_package") val sourcePackage: String,
    @ColumnInfo(name = "sender") val sender: String?,
    @ColumnInfo(name = "text") val text: String,
    @ColumnInfo(name = "posted_at") val postedAt: Date,
    /** Kept with its text erased, so a messaging app repeating the message does not bring it back. */
    @ColumnInfo(name = "is_dismissed", defaultValue = "0") val isDismissed: Boolean = false,
)
