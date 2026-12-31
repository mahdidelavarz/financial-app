package ir.finosha.domain

import java.time.Instant
import org.junit.Assert.*
import org.junit.Test

class PortfolioTest {
    private val at = Instant.parse("2026-12-01T08:00:00Z")
    private fun ledger(id: String, balance: Long, entries: List<Entry> = emptyList()) =
        AccountLedger(Account(id, id, "bank", Opening(Rial(balance), at)), entries)

    @Test fun usesOnlyActiveChangesAndShowsSeparateDates() {
        val first = ledger("a", 100, listOf(
            Entry("same", EntryType.EXPENSE, Rial(-50), at.plusSeconds(1)),
            Entry("removed", EntryType.INCOME, Rial(100), at.plusSeconds(2), deletedAt = at.plusSeconds(3)),
        ))
        val second = ledger("b", -30)
        val p = Portfolio(listOf(first, second))
        assertEquals(Rial(20), p.total)
        assertEquals(listOf(at.plusSeconds(1), at), p.accounts.map { it.lastRecorded })
        assertEquals(listOf(Rial(50), Rial(-30)), p.accounts.map { it.balance })
    }

    @Test fun handlesIntermediateAndFinalOverflow() {
        val accounts = listOf(ledger("a", Long.MAX_VALUE), ledger("b", 1))
        assertNull(Portfolio(accounts).total)
        assertEquals(Rial(Long.MAX_VALUE), Portfolio(accounts + ledger("c", -1)).total)
    }
}
