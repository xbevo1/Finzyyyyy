package com.naveenapps.expensemanager.core.banking

import java.text.Normalizer
import java.util.Locale

/** Turns the spellings a bank uses for one merchant into a single key for matching. */
object MerchantNormalizer {
    private val accents = Regex("\\p{Mn}+")
    private val separators = Regex("[^\\p{L}\\p{N}]+")
    private val trailingWords = setOf(
        "ae", "uae", "are", "sa", "ksa", "eg", "llc", "fze", "fzco", "ltd", "inc",
        "dubai", "sharjah", "ajman", "abudhabi", "cairo", "riyadh", "jeddah",
    )

    fun key(merchant: String?): String? {
        if (merchant.isNullOrBlank()) return null
        val words = Normalizer.normalize(merchant, Normalizer.Form.NFKD)
            .replace(accents, "")
            .replace("'", "").replace("’", "")
            .lowercase(Locale.ROOT)
            .replace(separators, " ")
            .trim()
            .split(' ')
            .filter(String::isNotEmpty)
            .toMutableList()
        // Drop trailing branch numbers, places and company forms, but always keep one word.
        while (words.size > 1) {
            val last = words.last()
            if (last in trailingWords || (last.length >= 3 && last.all(Char::isDigit))) {
                words.removeAt(words.lastIndex)
            } else if (words.size > 2 && last == "dhabi" && words[words.lastIndex - 1] == "abu") {
                words.removeAt(words.lastIndex)
                words.removeAt(words.lastIndex)
            } else {
                break
            }
        }
        return words.joinToString(" ").ifBlank { null }
    }
}
