package com.naveenapps.expensemanager.automation

import android.content.Context
import com.naveenapps.expensemanager.core.banking.ParsedTransaction
import com.naveenapps.expensemanager.core.banking.ParsedTransactionKind
import org.json.JSONArray
import org.json.JSONObject
import java.util.Date
import kotlin.math.abs

/** Local-only queue for refund notices that say the money has not been credited yet. */
class PendingRefundStore(context: Context) {
    private val preferences = context.getSharedPreferences("finzy_pending_refunds", Context.MODE_PRIVATE)

    @Synchronized
    fun add(parsed: ParsedTransaction) {
        val current = readAll().toMutableList()
        val duplicate = current.any {
            it.currencyCode.equals(parsed.currencyCode, ignoreCase = true) &&
                abs(it.amount - parsed.amount) < 0.005 &&
                it.label.equals(parsed.label, ignoreCase = true) &&
                abs(it.occurredAt.time - parsed.occurredAt.time) < DUPLICATE_WINDOW_MS
        }
        if (!duplicate) {
            current += parsed
            write(current)
        }
    }

    /**
     * Matches a later account credit to the newest pending refund with the same amount/currency.
     * The match is intentionally conservative and expires after 14 days.
     */
    @Synchronized
    fun takeMatch(amount: Double, currencyCode: String, creditedAt: Date): ParsedTransaction? {
        val current = readAll().toMutableList()
        val index = current.indexOfLast {
            it.currencyCode.equals(currencyCode, ignoreCase = true) &&
                abs(it.amount - amount) < 0.005 &&
                creditedAt.time >= it.occurredAt.time &&
                creditedAt.time - it.occurredAt.time <= MATCH_WINDOW_MS
        }
        if (index < 0) return null
        val matched = current.removeAt(index)
        write(current)
        return matched
    }

    @Synchronized
    fun count(): Int = readAll().size

    private fun readAll(): List<ParsedTransaction> {
        val raw = preferences.getString(KEY_DATA, null) ?: return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            buildList {
                for (index in 0 until array.length()) {
                    val item = array.getJSONObject(index)
                    add(
                        ParsedTransaction(
                            kind = ParsedTransactionKind.REFUND,
                            amount = item.getDouble("amount"),
                            currencyCode = item.getString("currency"),
                            merchant = item.getString("merchant").takeUnless { it == "Refund" },
                            label = item.getString("merchant"),
                            occurredAt = Date(item.getLong("occurredAt")),
                            isPending = true,
                        ),
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun write(values: List<ParsedTransaction>) {
        val now = System.currentTimeMillis()
        val array = JSONArray()
        values
            .filter { now - it.occurredAt.time <= RETENTION_MS }
            .takeLast(100)
            .forEach { value ->
                array.put(
                    JSONObject()
                        .put("amount", value.amount)
                        .put("currency", value.currencyCode)
                        .put("merchant", value.label)
                        .put("occurredAt", value.occurredAt.time),
                )
            }
        preferences.edit().putString(KEY_DATA, array.toString()).apply()
    }

    companion object {
        private const val DUPLICATE_WINDOW_MS = 24L * 60L * 60L * 1_000L
        private const val MATCH_WINDOW_MS = 14L * 24L * 60L * 60L * 1_000L
        private const val RETENTION_MS = 30L * 24L * 60L * 60L * 1_000L
        private const val KEY_DATA = "refunds"
    }
}
