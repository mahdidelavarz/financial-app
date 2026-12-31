package ir.finosha.domain.sms

import ir.finosha.domain.*
import java.time.Instant

/** Compare bank time (minute precision), never the arrival time of the SMS. */
internal fun AccountLedger.matchTransfer(sms: MehrCandidate, start: Instant): MehrReview? {
    val signed = if (sms.movement.direction == Direction.CREDIT) sms.movement.amount else -sms.movement.amount
    val near = entries.filter {
        it.transferKey != null && it.occurredAt >= start.minusSeconds(300) &&
            it.occurredAt < start.plusSeconds(360)
    }
    if (near.isEmpty()) return null
    val fees = near.filter { it.type == EntryType.EXPENSE }.associateBy { it.transferKey }
    val matches = near.filter { row ->
        row.change == signed || (row.type == EntryType.TRANSFER && fees[row.id]?.let {
            runCatching { row.change + it.change }.getOrNull() == signed
        } == true)
    }
    if (matches.isEmpty()) return null
    val unsure = MehrReview.Check.TRANSFER_CONFLICT
    val row = matches.singleOrNull()?.takeIf { it.isActive } ?: return unsure
    val key = row.transferKey ?: return unsure
    val from = minOf(start, row.occurredAt)
    val until = maxOf(start.plusSeconds(60), row.occurredAt.plusNanos(1))
    if (entries.any { it.isActive && it.transferKey != key && it.occurredAt >= from && it.occurredAt < until }) {
        return unsure
    }
    val history = entries.filter { it.occurredAt < until }
    fun agrees(rows: List<Entry>) = try {
        Ledger(account.opening, rows).balance == sms.reportedBalance
    } catch (_: ArithmeticException) {
        false
    }
    // The bank may announce the principal before deducting a separate fee.
    if (!agrees(history) && !(row.type == EntryType.TRANSFER && signed == row.change &&
            agrees(history.filterNot { it.id == "$key:fee" }))) return unsure
    return MehrReview.Linked(account.id, row.id)
}
