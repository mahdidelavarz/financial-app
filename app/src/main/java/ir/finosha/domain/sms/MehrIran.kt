package ir.finosha.domain.sms

import ir.finosha.domain.CurrencyUnit
import ir.finosha.domain.Rial
import ir.finosha.domain.parseAmount

/** Review only. The body cannot authenticate the sender or prove a salary or purchase. */
internal data class MehrCandidate(
    val accountSuffix: String,
    val movement: SmsMovement,
    val reportedBalance: Rial,
    val jalaliDate: String,
    val localTime: String,
    val groupPayment: Boolean,
)

private val accountNumber = Regex("[0-9]{16,18}")
private val signedAmount = Regex("""([0-9,٬،]+) *([+-])""")
private val datePattern = Regex("""(1[34][0-9]{2})/([0-9]{1,2})/([0-9]{1,2})""")
private val timePattern = Regex("""([0-9]{1,2}):([0-9]{2})""")

private fun String.field(label: String): String? {
    if (substringBefore(':').trim() != label) return null
    return substringAfter(':', "").trim().ifEmpty { null }
}

// Dispatch only after matching the bank sender. Unit inferred for these two templates only.
internal fun parseMehrIran(body: String): MehrCandidate? {
    if (body.length > 512) return null
    val lines = normalizeSms(body.filterNot { it in "\u200e\u200f\u061c" })
        .lines().filterNot { it.isBlank() }
    val group = lines.size == 5 && lines.first() == "پرداخت گروهی"
    if (!group && lines.size != 4) return null

    val account = if (group) lines[1].field("حساب") ?: return null else lines[0]
    if (!accountNumber.matches(account)) return null
    val movement = if (group) {
        val amount = lines[2].field("مبلغ") ?: return null
        SmsMovement(Direction.CREDIT, parseAmount(amount, CurrencyUnit.RIAL) ?: return null)
    } else {
        val raw = lines[1].replace('−', '-')
        val signed = if (raw.firstOrNull() == '-' || raw.firstOrNull() == '+') {
            raw.drop(1).trimStart() + raw.first()
        } else raw
        val (amount, sign) = signedAmount.matchEntire(signed)?.destructured ?: return null
        val direction = if (sign == "+") Direction.CREDIT else Direction.DEBIT
        SmsMovement(direction, parseAmount(amount, CurrencyUnit.RIAL) ?: return null)
    }
    if (movement.amount <= Rial.ZERO) return null
    val balance = parseAmount(lines[3].field("مانده") ?: return null, CurrencyUnit.RIAL) ?: return null

    // RTL rendering can make the order in a screenshot ambiguous.
    val stamp = if (group) lines[4].field("زمان") ?: return null else lines[2]
    val parts = stamp.split('-').map { it.trim() }
    if (parts.size != 2) return null
    val (date, time) = if (group && ':' in parts.first()) parts.reversed() else parts
    val (year, month, day) = datePattern.matchEntire(date)?.destructured ?: return null
    val (hour, minute) = timePattern.matchEntire(time)?.destructured ?: return null
    if (month.toInt() !in 1..12 || day.toInt() !in 1..(if (month.toInt() <= 6) 31 else 30)) return null
    if (hour.toInt() > 23 || minute.toInt() > 59) return null

    // Full calendar validation (including leap Esfand) is mandatory before posting.
    return MehrCandidate(
        account.takeLast(4), movement, balance,
        "$year/${month.padStart(2, '0')}/${day.padStart(2, '0')}",
        "${hour.padStart(2, '0')}:$minute", group,
    )
}
