package ir.finosha.domain.sms

import ir.finosha.domain.Rial
import java.time.Instant

/** In-memory review only. Never retain the message text in the pending list. */
internal data class Unposted(
    val received: Instant,
    val sample: MehrCandidate? = null,
    val problem: MehrProblem? = null,
    val check: MehrReview.Check? = null,
    val expected: Rial? = null,
)

internal fun unposted(
    source: MehrSource,
    received: Instant,
    body: String,
    resolve: (String, String) -> Instant?,
): Unposted? {
    if (body.contains("رمز") || body.contains("otp", true) || body.contains("کد تایید") ||
        body.contains("کد تأیید")) return null
    var problem = MehrProblem.LAYOUT
    val sample = parseMehrIran(body) { problem = it }
    if (sample == null) {
        // Include bank-like failures only, never show promotional or authentication text.
        if ("مانده" !in body && "پرداخت گروهی" !in body && !body.contains(Regex("[0-9۰-۹٠-٩]{16,18}"))) return null
        return Unposted(received, problem = problem)
    }
    return when (val result = reviewMehr(source.sender, body, listOf(source), resolve)) {
        is MehrReview.Linked -> Unposted(received, sample, check = MehrReview.Check.TRANSFER_CONFLICT)
        is MehrReview.Check -> Unposted(received, sample, check = result)
        is MehrReview.Projection -> Unposted(received, sample, expected = result.expected)
        else -> null
    }
}
