package com.naveenapps.expensemanager.core.database

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.naveenapps.expensemanager.core.banking.MerchantNormalizer

internal val MIGRATION_2_3 = object : Migration(2, 3) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE `account` ADD COLUMN `sequence` INTEGER NOT NULL DEFAULT 0")
    }
}

internal val MIGRATION_3_4 = object : Migration(3, 4) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `budget_new` (" +
                "`id` TEXT NOT NULL, " +
                "`selected_month` TEXT NOT NULL, " +
                "`amount` REAL NOT NULL, " +
                "`all_accounts_selected` INTEGER NOT NULL, " +
                "`all_categories_selected` INTEGER NOT NULL, " +
                "`created_on` INTEGER NOT NULL, " +
                "`updated_on` INTEGER NOT NULL, " +
                "PRIMARY KEY(`id`))"
        )
        db.execSQL(
            "INSERT INTO `budget_new` " +
                "(`id`, `selected_month`, `amount`, `all_accounts_selected`, `all_categories_selected`, `created_on`, `updated_on`) " +
                "SELECT `id`, `selected_month`, `amount`, `all_accounts_selected`, `all_categories_selected`, `created_on`, `updated_on` " +
                "FROM `budget`"
        )
        db.execSQL("DROP TABLE `budget`")
        db.execSQL("ALTER TABLE `budget_new` RENAME TO `budget`")
    }
}

/**
 * Adds a nullable `default_category_key` column used to mark which rows are the app's
 * built-in seeded categories (as opposed to user-created ones), so their display name can be
 * localized via string resources instead of the raw stored `name`.
 *
 * For existing installs, the 11 categories seeded by `PreloadDatabaseInitializer.BASE_CATEGORY_LIST`
 * always got the deterministic ids "1".."11" on first launch (that list is only ever inserted into
 * an empty table). We backfill the key for those ids, but only when `name` still matches the
 * original seeded English name — if a user has since renamed one of these categories, we leave
 * `default_category_key` null so their custom name is preserved instead of being overwritten by a
 * translation the user never asked for.
 */
internal val MIGRATION_4_5 = object : Migration(4, 5) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE `category` ADD COLUMN `default_category_key` TEXT DEFAULT NULL")

        val defaults = listOf(
            Triple("1", "Clothing", "clothing"),
            Triple("2", "Entertainment", "entertainment"),
            Triple("3", "Food", "food"),
            Triple("4", "Health", "health"),
            Triple("5", "Leisure", "leisure"),
            Triple("6", "Shopping", "shopping"),
            Triple("7", "Transportation", "transportation"),
            Triple("8", "Utilities", "utilities"),
            Triple("9", "Salary", "salary"),
            Triple("10", "Gift", "gift"),
            Triple("11", "Coupons", "coupons"),
        )

        defaults.forEach { (id, originalName, key) ->
            db.execSQL(
                "UPDATE `category` SET `default_category_key` = ? " +
                    "WHERE `id` = ? AND `name` = ?",
                arrayOf(key, id, originalName),
            )
        }
    }
}

private val GENERIC_LABELS = setOf("account credit", "account debit", "bank transfer", "card purchase", "refund")

/**
 * Banks, stated balances, merchants and learned category rules.
 *
 * Until now a balance was calculated from transactions, so no existing balance counts as
 * confirmed. A non-zero one is kept as the last known value and marked out of date.
 *
 * Earlier versions wrote the merchant at the start of the notes of captured transactions. It is
 * copied to its own column so that rules can also reach past transactions.
 */
internal val MIGRATION_5_6 = object : Migration(5, 6) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE `account` ADD COLUMN `bank_id` TEXT DEFAULT NULL")
        db.execSQL("ALTER TABLE `account` ADD COLUMN `currency_code` TEXT DEFAULT NULL")
        db.execSQL("ALTER TABLE `account` ADD COLUMN `account_number_hint` TEXT DEFAULT NULL")
        db.execSQL("ALTER TABLE `account` ADD COLUMN `balance_confirmed_on` INTEGER DEFAULT NULL")
        db.execSQL("ALTER TABLE `account` ADD COLUMN `is_balance_stale` INTEGER NOT NULL DEFAULT 0")
        db.execSQL("UPDATE `account` SET `is_balance_stale` = 1 WHERE `amount` != 0")

        db.execSQL("ALTER TABLE `transaction` ADD COLUMN `merchant` TEXT DEFAULT NULL")
        db.execSQL("ALTER TABLE `transaction` ADD COLUMN `merchant_key` TEXT DEFAULT NULL")
        db.execSQL("ALTER TABLE `transaction` ADD COLUMN `is_verified` INTEGER NOT NULL DEFAULT 1")

        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `merchant_rule` (" +
                "`merchant_key` TEXT NOT NULL, `transaction_type` INTEGER NOT NULL, " +
                "`merchant_name` TEXT NOT NULL, `category_id` TEXT NOT NULL, `updated_on` INTEGER NOT NULL, " +
                "PRIMARY KEY(`merchant_key`, `transaction_type`), " +
                "FOREIGN KEY(`category_id`) REFERENCES `category`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )",
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_merchant_rule_category_id` ON `merchant_rule` (`category_id`)")
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `captured_alert` (" +
                "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `text_hash` TEXT NOT NULL, " +
                "`bank_id` TEXT NOT NULL, `source_package` TEXT NOT NULL, `is_credit` INTEGER NOT NULL, " +
                "`amount` REAL NOT NULL, `currency_code` TEXT NOT NULL, `merchant_key` TEXT, " +
                "`account_hint` TEXT, `balance` REAL, `occurred_at` INTEGER NOT NULL, " +
                "`has_explicit_time` INTEGER NOT NULL, `posted_at` INTEGER NOT NULL)",
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_captured_alert_text_hash` ON `captured_alert` (`text_hash`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_captured_alert_posted_at` ON `captured_alert` (`posted_at`)")
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `unmatched_notification` (" +
                "`id` TEXT NOT NULL, `bank_id` TEXT, `source_package` TEXT NOT NULL, `sender` TEXT, " +
                "`text` TEXT NOT NULL, `posted_at` INTEGER NOT NULL, " +
                "`is_dismissed` INTEGER NOT NULL DEFAULT 0, PRIMARY KEY(`id`))",
        )

        val merchants = buildList {
            db.query(
                "SELECT `id`, `notes` FROM `transaction` WHERE `id` LIKE 'notification-%' OR `id` LIKE 'csv-%'",
            ).use { cursor ->
                while (cursor.moveToNext()) add(cursor.getString(0) to cursor.getString(1).substringBefore(" · ").trim())
            }
        }
        merchants.filter { (_, name) -> name.isNotEmpty() && name.lowercase() !in GENERIC_LABELS }
            .forEach { (id, name) ->
                db.execSQL(
                    "UPDATE `transaction` SET `merchant` = ?, `merchant_key` = ? WHERE `id` = ?",
                    arrayOf(name, MerchantNormalizer.key(name), id),
                )
            }
    }
}
