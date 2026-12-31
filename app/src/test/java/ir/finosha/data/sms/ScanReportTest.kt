package ir.finosha.data.sms

import ir.finosha.domain.*
import ir.finosha.domain.sms.*
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Test

class ScanReportTest {
    @Test fun countsEachOutcomeOnceIncludingUnparsedRows() {
        val sms = requireNotNull(parseMehrIran("000000000000005678\n200-\n1404/1/1-12:01\nمانده:800"))
        val projection = MehrReview.Projection("a", Instant.EPOCH, sms, Rial(900))
        val results = listOf(
            ImportResult.Write(WriteResult.Saved),
            ImportResult.Duplicate,
            ImportResult.Ignored,
            ImportResult.BeforeOpening,
            ImportResult.Discrepancy(projection),
            ImportResult.Review(MehrReview.Check.SAME_MINUTE),
            ImportResult.Write(WriteResult.Confirm(Rial(-100))),
            ImportResult.Write(WriteResult.Rejected(Rejection.AMOUNT_TOO_LARGE)),
        )
        val report = results.fold(ScanReport(ignored = 2)) { acc, item -> acc.record(item) }
        assertEquals(ScanReport(1, 1, 1, 3, 3, 1), report)
        assertEquals(10, report.total)
    }

    @Test fun noMessagesMeansZeroCounts() {
        assertEquals(0, ScanReport().total)
    }
}
