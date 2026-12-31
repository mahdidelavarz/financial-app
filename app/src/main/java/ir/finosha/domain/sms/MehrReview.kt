package ir.finosha.domain.sms

import ir.finosha.domain.*
import java.time.Instant

/** Only include active user-confirmed bindings for the Mehr Iran template. */
internal data class MehrBinding(val sender: String, val suffix: String? = null)
internal data class MehrSource(val sender: String, val snapshot: AccountLedger, val confirmedSuffix: String? = null)

internal sealed interface MehrReview {
    data object Ignored : MehrReview
    data object BeforeOpening : MehrReview
    data class Linked(val accountId: String, val entryId: String) : MehrReview
    enum class Check : MehrReview {
        ACCOUNT_UNKNOWN, ACCOUNT_MISMATCH, MULTIPLE_ACCOUNTS, INVALID_DATE,
        OPENING_MINUTE, SAME_MINUTE, AMOUNT_OUT_OF_RANGE, TRANSFER_CONFLICT
    }

    /** Provisional only. Import must still check duplicates and replay ledger validation. */
    data class Projection(
        val accountId: String,
        val minute: Instant,
        val candidate: MehrCandidate,
        val expected: Rial,
    ) : MehrReview {
        val discrepancy get() = expected != candidate.reportedBalance
    }
}

internal fun reviewMehr(
    sender: String,
    body: String,
    sources: List<MehrSource>,
    resolveMinute: (String, String) -> Instant?,
): MehrReview {
    val linked = sources.filter { sender.isNotBlank() && it.sender == sender }
    if (linked.isEmpty()) return MehrReview.Ignored
    val sms = parseMehrIran(body) ?: return MehrReview.Ignored
    val matches = linked.filter {
        val manual = normalizeSms(it.snapshot.account.accountSuffix.orEmpty().takeLast(4))
        val hint = it.confirmedSuffix ?: manual
        if (hint.length != 4 || !hint.all(Char::isDigit) || !hint.endsWith(manual)) {
            return MehrReview.Check.ACCOUNT_UNKNOWN
        }
        hint == sms.accountSuffix
    }
    if (matches.isEmpty()) return MehrReview.Check.ACCOUNT_MISMATCH
    val snapshot = matches.singleOrNull()?.snapshot ?: return MehrReview.Check.MULTIPLE_ACCOUNTS
    val start = resolveMinute(sms.jalaliDate, sms.localTime) ?: return MehrReview.Check.INVALID_DATE
    val end = start.plusSeconds(60)
    val opening = snapshot.account.opening
    if (end <= opening.at) return MehrReview.BeforeOpening
    if (start < opening.at) return MehrReview.Check.OPENING_MINUTE

    snapshot.matchTransfer(sms, start)?.let { return it }

    // Later entries cannot explain a historical SMS. Within a minute the order is unknown.
    val earlier = snapshot.entries.filter {
        if (it.isActive && it.occurredAt >= start && it.occurredAt < end) {
            return MehrReview.Check.SAME_MINUTE
        }
        it.isActive && it.occurredAt < start
    }
    val amount = sms.movement.amount
    val change = if (sms.movement.direction == Direction.CREDIT) amount else -amount
    val expected = try {
        Ledger(opening, earlier).balance + change
    } catch (_: ArithmeticException) {
        return MehrReview.Check.AMOUNT_OUT_OF_RANGE
    }
    return MehrReview.Projection(snapshot.account.id, start, sms, expected)
}
