package com.mahdidelavarz.finance.domain

/** An exact amount in rials. All arithmetic throws [ArithmeticException] on overflow. */
@JvmInline
value class Rial(val value: Long) : Comparable<Rial> {
    operator fun plus(other: Rial) = Rial(Math.addExact(value, other.value))
    operator fun unaryMinus() = Rial(Math.negateExact(value))
    override fun compareTo(other: Rial) = value.compareTo(other.value)

    companion object {
        val ZERO = Rial(0)
    }
}

enum class CurrencyUnit { TOMAN, RIAL }

/**
 * Reads an unsigned amount typed in [unit], or returns null when it is invalid or too large.
 *
 * Accepts Latin, Persian and Arabic digits. Thousands separators are optional, but must be in the
 * right places, so "1,5" is rejected instead of being read as 15. Toman allows one decimal digit
 * because one toman is ten rials.
 */
fun parseAmount(text: String, unit: CurrencyUnit): Rial? {
    val match = AMOUNT.matchEntire(text.trim().map(::normalize).joinToString("")) ?: return null
    val whole = match.groupValues[1].replace(",", "")
    val fraction = match.groupValues[2]
    val rials = when (unit) {
        CurrencyUnit.RIAL -> if (fraction.isEmpty()) whole else return null
        CurrencyUnit.TOMAN -> whole + fraction.ifEmpty { "0" }
    }
    return rials.toLongOrNull()?.let(::Rial)
}

/** Formats without rounding, using Persian digits and separators. A minus sign leads the number. */
fun Rial.format(unit: CurrencyUnit): String {
    val digits = value.toString().removePrefix("-")
    val (whole, fraction) = when (unit) {
        CurrencyUnit.RIAL -> digits to "0"
        CurrencyUnit.TOMAN -> digits.dropLast(1).ifEmpty { "0" } to digits.takeLast(1)
    }
    val grouped = whole.reversed().chunked(3).joinToString("٬").reversed()
    val latin = (if (value < 0) "−" else "") + grouped + (if (fraction == "0") "" else "٫$fraction")
    return latin.map { if (it in '0'..'9') '۰' + (it - '0') else it }.joinToString("")
}

private val AMOUNT = Regex("""([0-9]+|[0-9]{1,3}(?:,[0-9]{3})+)(?:\.([0-9]))?""")

private fun normalize(char: Char): Char = when (char) {
    in '۰'..'۹' -> '0' + (char - '۰')
    in '٠'..'٩' -> '0' + (char - '٠')
    '٬', '،' -> ','
    '٫' -> '.'
    else -> char
}
