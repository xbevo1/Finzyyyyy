package com.naveenapps.expensemanager.automation

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.util.Date

class PendingTransactionQueue(context: Context) {
    private val preferences = context.getSharedPreferences("finzy_pending_transactions", Context.MODE_PRIVATE)

    @Synchronized
    fun add(sourceId: String, parsed: ParsedBankNotification) {
        val current = readAll().toMutableMap()
        current[sourceId] = parsed
        write(current)
    }

    @Synchronized
    fun remove(sourceId: String) {
        val current = readAll().toMutableMap()
        current.remove(sourceId)
        write(current)
    }

    @Synchronized
    fun readAll(): Map<String, ParsedBankNotification> {
        val raw = preferences.getString(KEY_DATA, null) ?: return emptyMap()
        return runCatching {
            val array = JSONArray(raw)
            buildMap {
                for (index in 0 until array.length()) {
                    val item = array.getJSONObject(index)
                    put(
                        item.getString("id"),
                        ParsedBankNotification(
                            kind = ParsedTransactionKind.valueOf(item.getString("kind")),
                            amount = item.getDouble("amount"),
                            currencyCode = item.getString("currency"),
                            merchant = item.getString("merchant"),
                            occurredAt = Date(item.getLong("occurredAt")),
                            foreignFeePercent = item.optDouble("feePercent").takeUnless { it.isNaN() },
                            isPending = item.optBoolean("pending", false),
                        ),
                    )
                }
            }
        }.getOrDefault(emptyMap())
    }

    private fun write(values: Map<String, ParsedBankNotification>) {
        val array = JSONArray()
        values.entries.toList().takeLast(100).forEach { (id, value) ->
            array.put(
                JSONObject()
                    .put("id", id)
                    .put("kind", value.kind.name)
                    .put("amount", value.amount)
                    .put("currency", value.currencyCode)
                    .put("merchant", value.merchant)
                    .put("occurredAt", value.occurredAt.time)
                    .put("feePercent", value.foreignFeePercent ?: JSONObject.NULL)
                    .put("pending", value.isPending),
            )
        }
        preferences.edit().putString(KEY_DATA, array.toString()).apply()
    }

    companion object {
        private const val KEY_DATA = "pending"
    }
}
