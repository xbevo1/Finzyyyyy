package com.naveenapps.expensemanager.automation

import java.io.Reader
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class ParsedStatement(
    val accountLabel: String,
    val currencyCode: String,
    val openingBalance: Double?,
    val closingBalance: Double?,
    val rows: List<ParsedStatementRow>,
)

data class ParsedStatementRow(
    val sourceId: String,
    val postedAt: Date,
    val reference: String,
    val description: String,
    val merchant: String,
    val debitAmount: Double,
    val creditAmount: Double,
    val balance: Double?,
    val kind: ParsedTransactionKind,
    val suggestedCategory: String,
)

object AdcbCsvParser {

    fun parse(reader: Reader): ParsedStatement {
        val rows = readCsv(reader)
        val headerIndex = rows.indexOfFirst { row ->
            row.firstOrNull()?.trim()?.equals("Posting Date", ignoreCase = true) == true &&
                row.any { it.trim().equals("Debit Amount", ignoreCase = true) }
        }
        require(headerIndex >= 0) { "This CSV does not contain the ADCB statement columns." }

        val accountLine = rows.take(headerIndex)
            .firstOrNull { it.firstOrNull()?.startsWith("Account Number:", ignoreCase = true) == true }
            ?.firstOrNull().orEmpty()
        val accountLabel = accountLine.substringAfter(":", "Bank Account").trim()
        val currencyCode = Regex("\\b[A-Z]{3}\\b").find(accountLine)?.value ?: "AED"
        val openingBalance = findMetadataAmount(rows.take(headerIndex), "Opening Balance")
        val closingBalance = findMetadataAmount(rows.take(headerIndex), "Closing Balance")

        val header = rows[headerIndex].map { it.trim() }
        fun column(name: String): Int = header.indexOfFirst { it.equals(name, ignoreCase = true) }
        val postingIndex = column("Posting Date")
        val referenceIndex = column("Reference No")
        val descriptionIndex = column("Description")
        val debitIndex = column("Debit Amount")
        val creditIndex = column("Credit Amount")
        val balanceIndex = column("Balance")
        require(listOf(postingIndex, referenceIndex, descriptionIndex, debitIndex, creditIndex).all { it >= 0 }) {
            "The statement columns are incomplete."
        }

        val parsedRows = rows.drop(headerIndex + 1).mapNotNull { row ->
            if (row.size <= maxOf(postingIndex, referenceIndex, descriptionIndex, debitIndex, creditIndex)) {
                return@mapNotNull null
            }
            val postedAt = parseDate(row[postingIndex].trim()) ?: return@mapNotNull null
            val reference = row[referenceIndex].trim()
            val description = row[descriptionIndex].replace(Regex("\\s+"), " ").trim()
            val debit = row[debitIndex].toMoney()
            val credit = row[creditIndex].toMoney()
            if (debit <= 0.0 && credit <= 0.0) return@mapNotNull null
            val balance = if (balanceIndex >= 0 && balanceIndex < row.size) row[balanceIndex].toNullableMoney() else null
            val kind = classify(description, debit, credit)
            val merchant = extractMerchant(description)
            val category = suggestCategory(description, merchant, kind)
            val sourceId = stableSourceId(postedAt, reference, description, debit, credit)
            ParsedStatementRow(
                sourceId = sourceId,
                postedAt = postedAt,
                reference = reference,
                description = description,
                merchant = merchant,
                debitAmount = debit,
                creditAmount = credit,
                balance = balance,
                kind = kind,
                suggestedCategory = category,
            )
        }

        return ParsedStatement(
            accountLabel = accountLabel,
            currencyCode = currencyCode,
            openingBalance = openingBalance,
            closingBalance = closingBalance,
            rows = parsedRows,
        )
    }

    /** Small RFC-4180 reader so statement import has no separate parser SDK or upload path. */
    private fun readCsv(reader: Reader): List<List<String>> {
        val text = reader.readText().removePrefix("\uFEFF")
        val rows = mutableListOf<List<String>>()
        val row = mutableListOf<String>()
        val field = StringBuilder()
        var quoted = false
        var index = 0

        fun finishField() {
            row += field.toString()
            field.setLength(0)
        }
        fun finishRow() {
            finishField()
            rows += row.toList()
            row.clear()
        }

        while (index < text.length) {
            val char = text[index]
            when {
                quoted && char == '"' && index + 1 < text.length && text[index + 1] == '"' -> {
                    field.append('"')
                    index += 2
                    continue
                }
                char == '"' -> quoted = !quoted
                !quoted && char == ',' -> finishField()
                !quoted && char == '\n' -> finishRow()
                !quoted && char == '\r' -> {
                    if (index + 1 < text.length && text[index + 1] == '\n') index++
                    finishRow()
                }
                else -> field.append(char)
            }
            index++
        }
        if (field.isNotEmpty() || row.isNotEmpty()) finishRow()
        return rows
    }

    private fun classify(description: String, debit: Double, credit: Double): ParsedTransactionKind {
        val upper = description.uppercase(Locale.ENGLISH)
        if (credit > 0.0) {
            return if (upper.startsWith("REF ")) ParsedTransactionKind.REFUND else ParsedTransactionKind.INCOME
        }
        if (debit > 0.0 && (
                upper.startsWith("SEND MONEY VIA AANI") ||
                    upper.contains(" TRF OUT TO ") ||
                    upper.contains("MBTRF AED")
                )
        ) {
            return ParsedTransactionKind.TRANSFER_OUT
        }
        return ParsedTransactionKind.EXPENSE
    }

    private fun extractMerchant(description: String): String {
        val value = when {
            description.startsWith("PUR ", ignoreCase = true) -> {
                description.replaceFirst(Regex("(?i)^PUR\\s+\\d{1,2}/\\d{1,2}\\s+"), "")
            }
            description.startsWith("REF ", ignoreCase = true) -> {
                description.replaceFirst(Regex("(?i)^REF\\s+\\d{1,2}/\\d{1,2}\\s+"), "")
            }
            description.startsWith("FOREIGN TRANSACTION FEE", ignoreCase = true) -> "Foreign transaction fee"
            description.startsWith("AED TRF", ignoreCase = true) -> "Transfer fee"
            description.startsWith("Relationship Fee", ignoreCase = true) -> "Relationship fee"
            description.equals("SALARY", ignoreCase = true) -> "Salary"
            description.startsWith("Send Money via Aani", ignoreCase = true) -> {
                Regex("(?i)to\\s+(.+?)(?:\\(|\\s+P2P|$)").find(description)?.groupValues?.getOrNull(1)
                    ?: "Bank transfer"
            }
            description.contains(" TRF OUT TO ", ignoreCase = true) -> {
                description.substringAfter("TRF OUT TO", "Bank transfer")
            }
            description.contains(" B/O ", ignoreCase = true) -> {
                description.substringAfter("B/O", "Incoming transfer")
            }
            else -> description
        }
        return value
            .replace(Regex("\\s+\\d{4}$"), "")
            .replace(Regex("(?i)\\s+(ABU DHABI|ABUDHABI|DUBAI|AE|UN)$"), "")
            .replace(Regex("\\s+"), " ")
            .trim(' ', '.', ',')
            .take(90)
            .ifBlank { "Transaction" }
    }

    private fun suggestCategory(
        description: String,
        merchant: String,
        kind: ParsedTransactionKind,
    ): String {
        val text = "$description $merchant".uppercase(Locale.ENGLISH)
        if (kind == ParsedTransactionKind.REFUND) return "Refunds"
        if (kind == ParsedTransactionKind.INCOME) {
            return if (text.contains("SALARY")) "Salary" else "Gift"
        }
        if (kind == ParsedTransactionKind.TRANSFER_OUT) return "Transfers"
        return when {
            listOf("FEE", "CHARGES INCL VAT", "RELATIONSHIP").any(text::contains) -> "Bank Fees"
            listOf("MCDONALD", "NOON FOOD", "TALABAT", "RESTAURANT", "CAFE", "COFFEE", "BURGER", "KFC", "PIZZA").any(text::contains) -> "Food"
            listOf("LULU", "CARREFOUR", "HYPER", "HYPMK", "GROCERY", "SUPERMARKET", "AMAZON NOW", "NOON MINUT").any(text::contains) -> "Groceries"
            listOf("CAREEM", "UBER", "TAXI", "ADNOC", "PETROL", "FUEL", "BUS", "METRO").any(text::contains) -> "Transportation"
            listOf("BOOKING", "HOTEL", "EGYPTAIR", "AIR ARABIA", "ETIHAD", "FLIGHT", "TRIP.COM").any(text::contains) -> "Leisure"
            listOf("PHARM", "CLINIC", "HOSPITAL", "HEALTH").any(text::contains) -> "Health"
            listOf("GOOGLE", "NETFLIX", "SPOTIFY", "SUBSCRIPTION").any(text::contains) -> "Utilities"
            else -> "Shopping"
        }
    }

    private fun findMetadataAmount(rows: List<List<String>>, label: String): Double? {
        val value = rows.firstOrNull {
            it.firstOrNull()?.startsWith(label, ignoreCase = true) == true
        }?.firstOrNull() ?: return null
        return Regex("([0-9][0-9,]*(?:\\.[0-9]+)?)")
            .find(value)?.groupValues?.getOrNull(1)?.replace(",", "")?.toDoubleOrNull()
    }

    private fun parseDate(value: String): Date? {
        val formats = listOf(
            "dd/MM/yyyy HH:mm:ss",
            "d/M/yyyy H:mm:ss",
            "dd/MM/yyyy HH:mm",
            "d/M/yyyy H:mm",
        )
        return formats.firstNotNullOfOrNull { pattern ->
            runCatching {
                SimpleDateFormat(pattern, Locale.ENGLISH).apply { isLenient = false }.parse(value)
            }.getOrNull()
        }
    }

    private fun stableSourceId(
        date: Date,
        reference: String,
        description: String,
        debit: Double,
        credit: Double,
    ): String {
        val source = "${date.time}|$reference|$description|$debit|$credit"
        val digest = java.security.MessageDigest.getInstance("SHA-256").digest(source.toByteArray())
        return "csv-" + digest.take(16).joinToString("") { "%02x".format(it) }
    }

    private fun String.toMoney(): Double = trim().replace(",", "").toDoubleOrNull() ?: 0.0
    private fun String.toNullableMoney(): Double? = trim().replace(",", "").toDoubleOrNull()
}
