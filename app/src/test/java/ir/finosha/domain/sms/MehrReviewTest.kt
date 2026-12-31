package ir.finosha.domain.sms

import ir.finosha.domain.*
import ir.finosha.domain.sms.MehrReview.Check
import java.time.Instant
import org.junit.Assert.*
import org.junit.Test

class MehrReviewTest {
    private val at = Instant.parse("2025-03-21T08:30:00Z")
    private val sms = "000000000000005678\n200-\n1404/1/1-12:00\nمانده:800"
    private fun source(
        suffix: String? = "5678",
        opened: Instant = at.minusSeconds(600),
        entries: List<Entry> = emptyList(),
        id: String = "one",
        balance: Long = 1000,
    ): MehrSource {
        val account = Account(id, "test", "مهر ایران", Opening(Rial(balance), opened),
            cardLastFour = "5678", accountSuffix = suffix)
        return MehrSource("BANK", AccountLedger(account, entries))
    }

    private fun review(vararg links: MehrSource, body: String = sms) =
        reviewMehr("BANK", body, links.toList()) { _, _ -> at }

    @Test fun ignoresUnlinkedSendersAndOtp() {
        assertEquals(MehrReview.Ignored, review(source().copy(sender = "OTHER")))
        assertEquals(MehrReview.Ignored, review(source(), body = "رمز خرید"))
    }

    @Test fun matchesOnlyAccountDigitsAcrossSharedSender() {
        val result = review(source("1234"), source("۰۰۵۶۷۸", id = "two")) as MehrReview.Projection
        assertEquals("two", result.accountId)
        assertEquals(Rial(800), result.expected)
        assertFalse(result.discrepancy)
        assertEquals(Check.ACCOUNT_MISMATCH, review(source("1234")))
    }

    @Test fun refusesAmbiguousRouting() {
        assertEquals(Check.ACCOUNT_UNKNOWN, review(source(null)))
        assertEquals(Check.ACCOUNT_UNKNOWN, review(source(), source("678", id = "two")))
        assertEquals(Check.MULTIPLE_ACCOUNTS, review(source(), source(id = "two")))
    }

    @Test fun handlesOpeningPrecisionAndInvalidCalendar() {
        assertEquals(MehrReview.BeforeOpening, review(source(opened = at.plusSeconds(60))))
        assertEquals(Check.OPENING_MINUTE, review(source(opened = at.plusSeconds(1))))
        assertTrue(review(source(opened = at)) is MehrReview.Projection)
        assertEquals(Check.INVALID_DATE, reviewMehr("BANK", sms, listOf(source())) { _, _ -> null })
    }

    private fun income(seconds: Long) = Entry("$seconds", EntryType.INCOME, Rial(50), at.plusSeconds(seconds))

    @Test fun historicalDiscrepancyDoesNotModifyLedger() {
        val link = source(entries = listOf(income(-1), income(60), income(0).copy(deletedAt = at)))
        val result = review(link) as MehrReview.Projection
        assertEquals(Rial(850), result.expected)
        assertTrue(result.discrepancy)
        assertEquals(Rial(1100), link.snapshot.ledger.balance)
    }

    @Test fun sameMinuteRequiresReview() {
        for (s in listOf(0L, 59L)) assertEquals(Check.SAME_MINUTE, review(source(entries = listOf(income(s)))))
    }

    @Test fun handlesCreditAndOverflow() {
        val credit = sms.replace("200-", "200+")
        assertEquals(Rial(1200), (review(source(), body = credit) as MehrReview.Projection).expected)
        assertEquals(Check.AMOUNT_OUT_OF_RANGE, review(source(balance = Long.MAX_VALUE), body = credit))
    }

    @Test fun confirmedSampleReplacesMissingDigitsOnlyForThatAccount() {
        val link = source(null).copy(confirmedSuffix = "5678")
        assertTrue(review(link) is MehrReview.Projection)
        assertEquals(Check.ACCOUNT_MISMATCH, review(link.copy(confirmedSuffix = "9999")))
        assertEquals(Check.ACCOUNT_UNKNOWN, review(source("9999").copy(confirmedSuffix = "5678")))
        assertEquals(Check.ACCOUNT_UNKNOWN, review(link.copy(confirmedSuffix = null)))
    }

    @Test fun handlesDirectionMarksBlankLinesAndLeadingSign() {
        val body = sms.replace("200-", "\u200f− 200\u200e\n")
        assertTrue(review(source(), body = body) is MehrReview.Projection)
        assertEquals(MehrReview.Ignored, review(source(), body = sms.replace("200-", "-200+")))
    }
}
