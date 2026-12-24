package com.naveenapps.expensemanager.core.database

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.common.truth.Truth.assertThat
import org.junit.Test
import org.junit.runner.RunWith
import org.json.JSONObject
import java.io.File

@RunWith(AndroidJUnit4::class)
class Migration5To6Test {

    private val context: Context = ApplicationProvider.getApplicationContext()

    /** Creates the database exactly as version 5 of the app did, from its exported schema. */
    private fun createVersion5(): SQLiteDatabase {
        val name = ExpenseManagerDatabase::class.java.name
        val schema = JSONObject(File("schemas/$name/5.json").readText()).getJSONObject("database")
        val file = context.getDatabasePath(DB_NAME).apply { parentFile?.mkdirs() }
        return SQLiteDatabase.openOrCreateDatabase(file, null).apply {
            val entities = schema.getJSONArray("entities")
            for (i in 0 until entities.length()) {
                val entity = entities.getJSONObject(i)
                val table = entity.getString("tableName")
                execSQL(entity.getString("createSql").replace("\${TABLE_NAME}", table))
                val indices = entity.optJSONArray("indices") ?: continue
                for (j in 0 until indices.length()) {
                    execSQL(indices.getJSONObject(j).getString("createSql").replace("\${TABLE_NAME}", table))
                }
            }
            val setup = schema.getJSONArray("setupQueries")
            for (i in 0 until setup.length()) execSQL(setup.getString(i))
            version = 5
        }
    }

    @Test
    fun keepsDataAndDoesNotTrustCalculatedBalances() {
        createVersion5().apply {
            execSQL(
                """
                INSERT INTO account (id, name, type, icon_background_color, icon_name, amount, credit_limit,
                    sequence, created_on, updated_on)
                VALUES ('used', 'Bank', 0, '#FFFFFF', 'x', 1000.0, 0.0, 1, 1, 1),
                       ('empty', 'Cash', 0, '#FFFFFF', 'x', 0.0, 0.0, 2, 1, 1)
                """,
            )
            execSQL(
                """
                INSERT INTO category (id, name, type, icon_background_color, icon_name, updated_on, created_on)
                VALUES ('1', 'Food', 0, '#FFFFFF', 'x', 1, 1)
                """,
            )
            listOf(
                "notification-1" to "TABBY · Automatically captured from an ADCB notification",
                "notification-2" to "Card purchase · Automatically captured from an ADCB notification",
                "manual" to "Lunch · with Sam",
            ).forEach { (id, notes) ->
                execSQL(
                    "INSERT INTO `transaction` (id, notes, category_id, from_account_id, to_account_id, amount, " +
                        "image_path, type, created_on, updated_on) VALUES (?, ?, '1', 'used', NULL, 5.0, '', 1, 1, 1)",
                    arrayOf(id, notes),
                )
            }
            close()
        }

        // Opening runs the migration, and Room rejects any table that differs from version 6.
        val room = Room.databaseBuilder(context, ExpenseManagerDatabase::class.java, DB_NAME)
            .addMigrations(MIGRATION_5_6)
            .allowMainThreadQueries()
            .build()
        val db = room.openHelper.writableDatabase
        assertThat(db.version).isEqualTo(6)

        val accounts = db.query("SELECT id, amount, is_balance_stale, balance_confirmed_on FROM account ORDER BY id").use {
            buildList { while (it.moveToNext()) add(listOf(it.getString(0), it.getDouble(1), it.getInt(2), it.isNull(3))) }
        }
        assertThat(accounts).containsExactly(listOf("empty", 0.0, 0, true), listOf("used", 1000.0, 1, true))

        val merchants = db.query("SELECT id, merchant, is_verified FROM `transaction`").use {
            buildList { while (it.moveToNext()) add(Triple(it.getString(0), it.getString(1), it.getInt(2))) }
        }
        assertThat(merchants).containsExactly(
            Triple("notification-1", "TABBY", 1),
            Triple("notification-2", null, 1),
            Triple("manual", null, 1),
        )
        room.close()
    }

    private companion object {
        const val DB_NAME = "migration_5_6"
    }
}
