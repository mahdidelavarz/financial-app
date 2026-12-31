package ir.finosha.domain.sms

import ir.finosha.domain.*
import java.time.Instant
import org.junit.Assert.*
import org.junit.Test

class SourceSampleTest {
    private val body = "000000000000005678\n200-\n1404/1/1-12:01\nمانده:800"
    private val account = Account("a", "نمونه", "مهر ایران", Opening(Rial.ZERO, Instant.EPOCH),
        cardLastFour = "5678")
    private val sample = requireNotNull(SourceSample.from("BANK", body))

    @Test fun ignoresMissingAddressesAndNonTransactions() {
        assertNull(SourceSample.from(" ", body))
        assertNull(SourceSample.from(null, body))
        assertNull(SourceSample.from("BANK", null))
        assertNull(SourceSample.from("BANK", "رمز خرید"))
    }

    @Test fun preservesSenderAndMatchesPersianAccountDigits() {
        assertEquals("BANK", sample.sender)
        assertEquals(SourceSample.Match.MATCH, sample.match(account.copy(accountSuffix = "۰۰۵۶۷۸")))
    }

    @Test fun cardIsNotAnAccountIdentifier() {
        assertEquals(SourceSample.Match.MISSING, sample.match(account))
        assertEquals(SourceSample.Match.MISSING, sample.match(account.copy(accountSuffix = "78")))
        assertEquals(SourceSample.Match.MISMATCH, sample.match(account.copy(accountSuffix = "1234")))
        assertEquals(SourceSample.Match.MISMATCH, sample.match(account.copy(accountSuffix = "99")))
    }
}
