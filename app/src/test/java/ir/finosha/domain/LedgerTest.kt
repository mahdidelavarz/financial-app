package ir.finosha.domain

import ir.finosha.domain.EntryKind.ADJUSTMENT_DOWN
import ir.finosha.domain.EntryKind.ADJUSTMENT_UP
import ir.finosha.domain.EntryKind.EXPENSE
import ir.finosha.domain.EntryKind.INCOME
import ir.finosha.domain.LedgerChange.Add
import ir.finosha.domain.LedgerChange.CorrectOpening
import ir.finosha.domain.LedgerChange.Delete
import ir.finosha.domain.LedgerChange.Edit
import ir.finosha.domain.LedgerChange.Restore
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class LedgerTest {
    private val openedAt = Instant.parse("2026-12-23T11:30:00Z")
    private val later = openedAt.plusSeconds(3600)

    private fun toman(amount: Long) = Rial(amount * 10)
    private fun opened(amount: Long) = Ledger(Opening(toman(amount), openedAt))
    private fun entry(id: String, kind: EntryKind, amount: Long, at: Instant = later) =
        Entry.of(id, kind, toman(amount), at)

    private fun Ledger.ready(change: LedgerChange) = preview(change) as Preview.Ready
    private fun Ledger.after(vararg changes: LedgerChange) =
        changes.fold(this) { ledger, change -> ledger.ready(change).ledger }

    @Test
    fun `correct, delete and restore a purchase`() {
        val bought = opened(1_000_000).after(Add(entry("a", EXPENSE, 120_000)))
        assertEquals(toman(880_000), bought.balance)
        val corrected = bought.after(Edit(entry("a", EXPENSE, 100_000)))
        assertEquals(toman(900_000), corrected.balance)
        assertEquals(1, corrected.entries.size)
        val deleted = corrected.after(Delete("a", later))
        assertEquals(toman(1_000_000), deleted.balance)
        assertEquals(toman(900_000), deleted.after(Restore("a")).balance)
    }

    @Test
    fun `adjustments stay out of income and expenses`() {
        val ledger = opened(1_000_000).after(
            Add(entry("a", INCOME, 200_000)),
            Add(entry("b", EXPENSE, 50_000)),
            Add(entry("c", ADJUSTMENT_DOWN, 30_000)),
            Add(entry("d", ADJUSTMENT_UP, 10_000)),
        )
        assertEquals(toman(1_130_000), ledger.balance)
        assertEquals(toman(200_000), ledger.income)
        assertEquals(toman(50_000), ledger.expenses)
    }

    @Test
    fun `entries may start exactly at the opening time`() {
        val early = openedAt.minusSeconds(60)
        val rejected = Preview.Rejected(Rejection.BEFORE_OPENING)
        assertEquals(rejected, opened(1_000).preview(Add(entry("a", EXPENSE, 1, early))))
        val ledger = opened(1_000).after(Add(entry("a", EXPENSE, 1, openedAt)))
        assertEquals(rejected, ledger.preview(Edit(entry("a", EXPENSE, 1, early))))
    }

    @Test
    fun `opening balance can be corrected`() {
        val ledger = opened(100_000).after(
            Add(entry("a", EXPENSE, 20_000)),
            CorrectOpening(Opening(toman(1_000_000), openedAt)),
        )
        assertEquals(toman(980_000), ledger.balance)
        assertEquals(toman(20_000), ledger.expenses)
        assertEquals(1, ledger.entries.size)
    }

    @Test
    fun `opening time cannot pass an active entry`() {
        val moved = CorrectOpening(Opening(toman(1_000), later.plusSeconds(60)))
        val ledger = opened(1_000).after(Add(entry("a", EXPENSE, 1)))
        assertEquals(Preview.Rejected(Rejection.OPENING_AFTER_ENTRY), ledger.preview(moved))
        val withoutEntry = ledger.after(Delete("a", later), moved)
        assertEquals(Preview.Rejected(Rejection.BEFORE_OPENING), withoutEntry.preview(Restore("a")))
    }

    @Test
    fun `every change that lowers the balance below zero needs confirmation`() {
        val purchase = opened(500_000).ready(Add(entry("a", EXPENSE, 600_000)))
        assertTrue(purchase.needsConfirmation)
        assertEquals(toman(-100_000), purchase.balance)

        val ledger = opened(0).after(Add(entry("in", INCOME, 500_000)), Add(entry("out", EXPENSE, 400_000)))
        val deletion = ledger.ready(Delete("in", later))
        assertTrue(deletion.needsConfirmation)
        assertEquals(toman(-400_000), deletion.balance)
        assertEquals(toman(100_000), ledger.balance)

        assertTrue(ledger.ready(Edit(entry("out", EXPENSE, 600_000))).needsConfirmation)
        assertTrue(ledger.ready(Add(entry("adj", ADJUSTMENT_DOWN, 100_001))).needsConfirmation)
        assertTrue(ledger.ready(CorrectOpening(Opening(toman(-200_000), openedAt))).needsConfirmation)
        val restorable = opened(100).after(Add(entry("x", EXPENSE, 200)), Delete("x", later))
        assertTrue(restorable.ready(Restore("x")).needsConfirmation)
    }

    @Test
    fun `reaching zero or improving a negative balance needs no confirmation`() {
        assertFalse(opened(100).ready(Add(entry("a", EXPENSE, 100))).needsConfirmation)
        val negative = opened(0).after(Add(entry("a", EXPENSE, 100)))
        assertFalse(negative.ready(Add(entry("b", INCOME, 50))).needsConfirmation)
    }

    @Test
    fun `overflow is rejected`() {
        val ledger = Ledger(Opening(Rial(Long.MAX_VALUE), openedAt))
        assertEquals(
            Preview.Rejected(Rejection.AMOUNT_TOO_LARGE),
            ledger.preview(Add(entry("a", INCOME, 1))),
        )
    }

    @Test
    fun `an amount must be positive`() {
        assertThrows(IllegalArgumentException::class.java) { entry("a", EXPENSE, 0) }
        assertThrows(IllegalArgumentException::class.java) { entry("a", EXPENSE, -1) }
    }

    @Test fun netBalanceCannotMaskOverflowingIncomeOrExpenses() {
        for (kind in listOf(INCOME, EXPENSE)) {
            val offset = if (kind == INCOME) -100L else 100L
            val ledger = Ledger(Opening(Rial(offset), openedAt)).after(
                Add(Entry.of("large", kind, Rial(Long.MAX_VALUE), later))
            )
            assertEquals(Preview.Rejected(Rejection.AMOUNT_TOO_LARGE),
                ledger.preview(Add(Entry.of("last", kind, Rial(1), later))))
        }
    }

    @Test fun correctingOpeningCanTemporarilyExceedLongWithoutOverflowingTheFinalBalance() {
        val ledger = opened(0).after(Add(entry("credit", INCOME, 10)), Add(entry("debit", EXPENSE, 10)))
        val corrected = ledger.after(CorrectOpening(Opening(Rial(Long.MAX_VALUE), openedAt)))
        assertEquals(Rial(Long.MAX_VALUE), corrected.balance)
        assertEquals(Preview.Rejected(Rejection.AMOUNT_TOO_LARGE),
            corrected.preview(Delete("debit", later)))
    }

    @Test fun manyEntriesKeepExactTotalsWithAdjustmentsAndDeletions() {
        val entries = List(10000) { i ->
            val kind = EntryKind.entries[i % 4]
            Entry.of(i.toString(), kind, Rial(101), later).copy(
                deletedAt = if (i % 5 == 0) later else null
            )
        }
        val ledger = Ledger(Opening(Rial(7), openedAt), entries)
        assertEquals(Rial(7), ledger.balance)
        assertEquals(Rial(202000), ledger.income)
        assertEquals(Rial(202000), ledger.expenses)
    }
}
