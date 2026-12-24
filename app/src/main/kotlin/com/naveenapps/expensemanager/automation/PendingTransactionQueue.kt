package com.naveenapps.expensemanager.automation

import android.content.Context
import com.naveenapps.expensemanager.core.banking.ParsedTransaction
import com.naveenapps.expensemanager.core.banking.ParsedTransactionKind
import org.json.JSONArray
import org.json.JSONObject
import java.util.Date

/** Foreign purchases waiting for an exchange rate. */
class PendingTransactionQueue(context: Context) {
    private val preferences = context.getSharedPreferences("finzy_pending_transactions", Context.MODE_PRIVATE)

    fun add(request: CaptureRequest) = synchronized(lock) {
        write(readAll().filterNot { it.id == request.id } + request)
    }

    fun remove(id: String) = synchronized(lock) { write(readAll().filterNot { it.id == id }) }

    /** Entries queued by older versions have no account and come back with a blank account id. */
    fun readAll(): List<CaptureRequest> = synchronized(lock) {
        val raw = preferences.getString(KEY_DATA, null) ?: return emptyList()
        runCatching {
            val array = JSONArray(raw)
            List(array.length()) { index ->
                val item = array.getJSONObject(index)
                val label = item.getString("merchant")
                CaptureRequest(
                    id = item.getString("id"),
                    bankName = item.optString("bankName", "ADCB"),
                    accountId = item.optString("accountId"),
                    accountCurrency = item.optString("accountCurrency", "AED"),
                    transaction = ParsedTransaction(
                        kind = ParsedTransactionKind.valueOf(item.getString("kind")),
                        amount = item.getDouble("amount"),
                        currencyCode = item.getString("currency"),
                        merchant = label.takeIf { item.optBoolean("hasMerchant", true) },
                        label = label,
                        occurredAt = Date(item.getLong("occurredAt")),
                        foreignFeePercent = item.optDouble("feePercent").takeUnless { it.isNaN() },
                    ),
                    isVerified = item.optBoolean("verified", true),
                    statedOn = Date(item.optLong("statedOn", item.getLong("occurredAt"))),
                )
            }
        }.getOrDefault(emptyList())
    }

    private fun write(values: List<CaptureRequest>) {
        val array = JSONArray()
        values.takeLast(100).forEach { request ->
            val parsed = request.transaction
            array.put(
                JSONObject()
                    .put("id", request.id)
                    .put("bankName", request.bankName)
                    .put("accountId", request.accountId)
                    .put("accountCurrency", request.accountCurrency)
                    .put("kind", parsed.kind.name)
                    .put("amount", parsed.amount)
                    .put("currency", parsed.currencyCode)
                    .put("merchant", parsed.label)
                    .put("hasMerchant", parsed.merchant != null)
                    .put("occurredAt", parsed.occurredAt.time)
                    .put("feePercent", parsed.foreignFeePercent ?: JSONObject.NULL)
                    .put("verified", request.isVerified)
                    .put("statedOn", request.statedOn.time),
            )
        }
        preferences.edit().putString(KEY_DATA, array.toString()).apply()
    }

    companion object {
        private const val KEY_DATA = "pending"
        private val lock = Any()
    }
}
