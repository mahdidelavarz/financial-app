package ir.finosha.domain.sms

import ir.finosha.domain.CurrencyUnit
import ir.finosha.domain.Rial
import ir.finosha.domain.parseAmount

/** Keep line boundaries, account suffixes, signs and punctuation for bank-specific matching. */
internal fun normalizeSms(body: String): String = body.lineSequence()
    .map { line ->
        buildString {
            for (c in line) append(when (c) {
                in '۰'..'۹' -> '0' + (c - '۰')
                in '٠'..'٩' -> '0' + (c - '٠')
                'ي' -> 'ی'
                'ك' -> 'ک'
                '\u00a0', '\u202f', '\t' -> ' '
                else -> c
            })
        }.trim()
    }.joinToString("\n").trim()

internal enum class Direction { CREDIT, DEBIT }

internal data class SmsMovement(val direction: Direction, val amount: Rial)

// Match a complete, already isolated field. A match alone never identifies a bank or a transaction.
private val movementField = Regex("""(برداشت|واریز) *: *([0-9,٬،.٫]+) *(ریال|تومان)""")

internal fun parseMovementField(field: String): SmsMovement? {
    if (field.length > 80) return null
    val (label, number, currency) = movementField.matchEntire(normalizeSms(field))?.destructured
        ?: return null
    val unit = if (currency == "ریال") CurrencyUnit.RIAL else CurrencyUnit.TOMAN
    val amount = parseAmount(number, unit) ?: return null
    if (amount <= Rial.ZERO) return null
    val direction = if (label == "برداشت") Direction.DEBIT else Direction.CREDIT
    return SmsMovement(direction, amount)
}
