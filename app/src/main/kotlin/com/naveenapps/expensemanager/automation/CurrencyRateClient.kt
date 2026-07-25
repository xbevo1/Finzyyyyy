package com.naveenapps.expensemanager.automation

import android.content.Context
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/**
 * The only component in Finzy that performs a background network request.
 *
 * Requests contain only a source currency and calendar date. No transaction amount, merchant,
 * account, card, device identifier, notification text or user information is sent.
 */
class CurrencyRateClient(context: Context) {
    private val cache = context.getSharedPreferences("currency_rate_cache", Context.MODE_PRIVATE)

    fun getHistoricalRate(base: String, quote: String, date: Date): Double? {
        val source = base.uppercase(Locale.ENGLISH)
        val target = quote.uppercase(Locale.ENGLISH)
        if (source == target) return 1.0
        if (source == "USD" && target == "AED") return 3.6725

        val calendar = Calendar.getInstance().apply { time = date }
        repeat(8) {
            val day = SimpleDateFormat("yyyy-MM-dd", Locale.ENGLISH).format(calendar.time)
            val key = "$source-$target-$day"
            cache.getString(key, null)?.toDoubleOrNull()?.let { return it }
            fetchRate(source, target, day)?.let { rate ->
                cache.edit().putString(key, rate.toString()).apply()
                return rate
            }
            calendar.add(Calendar.DAY_OF_MONTH, -1)
        }
        return null
    }

    private fun fetchRate(base: String, quote: String, day: String): Double? {
        val lowerBase = base.lowercase(Locale.ENGLISH)
        val lowerQuote = quote.lowercase(Locale.ENGLISH)
        val endpoints = listOf(
            "https://cdn.jsdelivr.net/npm/@fawazahmed0/currency-api@$day/v1/currencies/$lowerBase.min.json",
            "https://$day.currency-api.pages.dev/v1/currencies/$lowerBase.min.json",
        )
        return endpoints.firstNotNullOfOrNull { endpoint ->
            fetchJson(endpoint)?.optJSONObject(lowerBase)?.optDouble(lowerQuote)?.takeIf { it > 0.0 }
        }
    }

    private fun fetchJson(endpoint: String): JSONObject? {
        val connection = (URL(endpoint).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 8_000
            readTimeout = 8_000
            instanceFollowRedirects = true
            useCaches = true
            setRequestProperty("Accept", "application/json")
            setRequestProperty("User-Agent", "Finzy/1.0 currency-rate-client")
        }
        return try {
            if (connection.responseCode !in 200..299) return null
            val body = connection.inputStream.bufferedReader().use { it.readText() }
            JSONObject(body)
        } catch (_: Exception) {
            null
        } finally {
            connection.disconnect()
        }
    }
}
