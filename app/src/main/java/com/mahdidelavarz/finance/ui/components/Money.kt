package com.mahdidelavarz.finance.ui.components

import com.mahdidelavarz.finance.domain.CurrencyUnit
import com.mahdidelavarz.finance.domain.Rial
import com.mahdidelavarz.finance.domain.format

val CurrencyUnit.label
    get() = when (this) {
        CurrencyUnit.TOMAN -> "تومان"
        CurrencyUnit.RIAL -> "ریال"
    }

/** Keeps the sign next to the number inside right-to-left text. */
fun Rial.display(unit: CurrencyUnit, showPlus: Boolean = false): String {
    val plus = if (showPlus && this > Rial.ZERO) "+" else ""
    return "\u2066$plus${format(unit)}\u2069"
}
