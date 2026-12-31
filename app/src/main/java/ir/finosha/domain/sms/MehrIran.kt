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

internal enum class MehrProblem { LAYOUT, ACCOUNT, AMOUNT, BALANCE, TIME }

private val formatting = Regex("""[\u200B-\u200F\u202A-\u202E\u2060\u2066-\u2069\u061C\uFEFF]""")
private val lineBreak = Regex("""[\u0085\u2028\u2029]""")
private val separatorSpace = Regex(""" *([,:٬،/]) *""")

private fun bankLines(body: String): List<String> {
    val text = body.replace(lineBreak, "\n").replace(formatting, "")
        .replace('：', ':').replace('−', '-').replace('–', '-').replace('－', '-')
        .replace('＋', '+').replace('ۀ', 'ه')
    return normalizeSms(text).lines().filterNot { it.isBlank() }
        .map { it.replace(separatorSpace, "$1") }
}

internal fun parseMehrIran(body: String): MehrCandidate? = parseMehrIran(body) {}

internal fun parseMehrIran(body: String, failed: (MehrProblem) -> Unit): MehrCandidate? {
    fun reject(problem: MehrProblem): MehrCandidate? {
        failed(problem)
        return null
    }
    if (body.length > 512) return reject(MehrProblem.LAYOUT)
    val lines = bankLines(body)
    val group = lines.size == 5 && lines.first() == "پرداخت گروهی"
    if (!group && lines.size != 4) return reject(MehrProblem.LAYOUT)

    val account = if (group) lines[1].field("حساب") ?: return reject(MehrProblem.ACCOUNT) else lines[0]
    if (!accountNumber.matches(account)) return reject(MehrProblem.ACCOUNT)
    val movement = if (group) {
        val amount = lines[2].field("مبلغ") ?: return reject(MehrProblem.AMOUNT)
        SmsMovement(Direction.CREDIT, parseAmount(amount, CurrencyUnit.RIAL) ?: return reject(MehrProblem.AMOUNT))
    } else {
        val raw = lines[1]
        val signed = if (raw.firstOrNull() == '-' || raw.firstOrNull() == '+') {
            raw.drop(1).trimStart() + raw.first()
        } else raw
        val (amount, sign) = signedAmount.matchEntire(signed)?.destructured ?: return reject(MehrProblem.AMOUNT)
        val direction = if (sign == "+") Direction.CREDIT else Direction.DEBIT
        SmsMovement(direction, parseAmount(amount, CurrencyUnit.RIAL) ?: return reject(MehrProblem.AMOUNT))
    }
    if (movement.amount <= Rial.ZERO) return reject(MehrProblem.AMOUNT)
    val balanceText = lines[3].field("مانده")
        ?: lines[3].takeIf { it.endsWith(":مانده") }?.removeSuffix(":مانده")
        ?: return reject(MehrProblem.BALANCE)
    val balance = parseAmount(balanceText, CurrencyUnit.RIAL) ?: return reject(MehrProblem.BALANCE)

    // RTL rendering can make the order in a screenshot ambiguous.
    val stamp = if (group) lines[4].field("زمان") ?: return reject(MehrProblem.TIME) else lines[2]
    val parts = stamp.split('-').map { it.trim() }
    if (parts.size != 2) return reject(MehrProblem.TIME)
    val (date, time) = if (':' in parts.first()) parts.reversed() else parts
    val (year, month, day) = datePattern.matchEntire(date)?.destructured ?: return reject(MehrProblem.TIME)
    val (hour, minute) = timePattern.matchEntire(time)?.destructured ?: return reject(MehrProblem.TIME)
    if (month.toInt() !in 1..12 || day.toInt() !in 1..(if (month.toInt() <= 6) 31 else 30)) return reject(MehrProblem.TIME)
    if (hour.toInt() > 23 || minute.toInt() > 59) return reject(MehrProblem.TIME)

    // Full calendar validation (including leap Esfand) is mandatory before posting.
    return MehrCandidate(
        account.takeLast(4), movement, balance,
        "$year/${month.padStart(2, '0')}/${day.padStart(2, '0')}",
        "${hour.padStart(2, '0')}:$minute", group,
    )
}
