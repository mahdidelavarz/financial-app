package ir.finosha.domain.sms

import ir.finosha.domain.*
import java.time.Instant
import org.junit.Assert.*
import org.junit.Test

class UnpostedTest {
    private val at = Instant.parse("2026-12-31T18:00:00Z")
    private val link = MehrSource("TEST", AccountLedger(
        Account("a", "test", "bank", Opening(Rial(9_000_000), at.minusSeconds(60))), emptyList()
    ), "1234")
    private val body = "000000000000001234\n-2,500,000\n1405/10/10-22:15\nمانده:6,500,000"
    private fun inspect(text: String) = unposted(link, at, text) { _, _ -> at }

    @Test fun rtlAndSpacingVariantsKeepAmountAndSign() {
        val canonical = requireNotNull(parseMehrIran(body))
        assertEquals(Rial(2500000), canonical.movement.amount)
        assertEquals(Direction.DEBIT, canonical.movement.direction)
        val variant = "\u2066000000000000001234\u2069\r\n\u200b−۲, ۵۰۰, ۰۰۰\u2028" +
            "۲۲:۱۵–۱۴۰۵/۱۰/۱۰\n۶,۵۰۰,۰۰۰ : مانده\u200c"
        assertEquals(canonical, parseMehrIran(variant))
        assertEquals(canonical, parseMehrIran(body.replace("مانده", "مان\u200cده")))
    }

    @Test fun exactAndMismatchedBalancesAreReadOnly() {
        assertEquals(Rial(6500000), inspect(body)?.expected)
        val row = requireNotNull(inspect(body.replace("6,500,000", "6,400,000")))
        assertEquals(Rial(6400000), row.sample?.reportedBalance)
        assertEquals(Rial(6500000), row.expected)
        assertTrue(link.snapshot.entries.isEmpty())
    }

    @Test fun diagnosticsSeparateFormatFromRoutingErrors() {
        assertEquals(MehrProblem.AMOUNT, inspect(body.replace("-2", "2"))?.problem)
        assertEquals(MehrProblem.BALANCE, inspect(body.replace("6,500,000", "6,50"))?.problem)
        assertEquals(MehrProblem.TIME, inspect(body.replace("22:15", "28:00"))?.problem)
        assertEquals(MehrReview.Check.ACCOUNT_MISMATCH, inspect(body.replace("1234", "7890"))?.check)
        assertEquals(MehrReview.Check.INVALID_DATE, unposted(link, at, body) { _, _ -> null }?.check)
    }

    @Test fun excludesOtpAndUnrelatedMessages() {
        assertNull(inspect("رمز خرید\n$body"))
        assertNull(inspect("OTP\n$body"))
        assertNull(inspect("پیام تبلیغاتی"))
    }
}
