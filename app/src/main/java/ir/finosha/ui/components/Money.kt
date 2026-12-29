package ir.finosha.ui.components

import ir.finosha.domain.CurrencyUnit
import ir.finosha.domain.Rial
import ir.finosha.domain.format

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
