package com.naveenapps.expensemanager.core.model

import androidx.compose.runtime.Stable

@Stable
data class Currency(
    val symbol: String,
    val name: String,
    val position: CurrencyPosition = CurrencyPosition.PREFIX,
    val namePlural: String = "",
    val nativeSymbol: String = "",
    val code: String = "",
)

fun CurrencyPosition.isPrefix(): Boolean {
    return this == CurrencyPosition.PREFIX
}

/** This currency when [code] is blank or the same, otherwise a plain currency shown by its code. */
fun Currency.forCode(code: String?): Currency =
    if (code.isNullOrBlank() || code.equals(this.code, ignoreCase = true)) {
        this
    } else {
        Currency(
            // The space keeps "AED 100.00" readable; symbols such as "$" need none.
            symbol = if (position.isPrefix()) "${code.uppercase()}\u00A0" else "\u00A0${code.uppercase()}",
            name = code.uppercase(),
            position = position,
            code = code.uppercase(),
        )
    }

enum class CurrencyPosition {
    PREFIX,
    SUFFIX,
}

fun Currency.toDisplayValue(): String {
    return if (code.isNotBlank()) {
        "$code(${symbol})"
    } else {
        "(${symbol})"
    }
}
