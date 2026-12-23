package com.mahdidelavarz.finance.ui.home

import com.mahdidelavarz.finance.domain.Entry
import com.mahdidelavarz.finance.domain.EntryKind
import com.mahdidelavarz.finance.domain.Ledger
import com.mahdidelavarz.finance.domain.Opening
import com.mahdidelavarz.finance.domain.Rial
import java.time.Instant

/** Fictional data that fills the home screen until storage exists. */
fun sampleLedger(): Ledger {
    fun entry(id: String, kind: EntryKind, toman: Long, at: String, title: String?) =
        Entry.of(id, kind, Rial(toman * 10), Instant.parse(at), title)
    return Ledger(
        Opening(Rial(10_000_000), Instant.parse("2026-12-21T05:30:00Z")),
        listOf(
            entry("1", EntryKind.EXPENSE, 220_000, "2026-12-21T09:45:00Z", "ناهار"),
            entry("2", EntryKind.INCOME, 9_500_000, "2026-12-22T04:30:00Z", "حقوق"),
            entry("3", EntryKind.EXPENSE, 360_000, "2026-12-22T13:10:00Z", "خرید کتاب"),
            entry("4", EntryKind.ADJUSTMENT_DOWN, 20_000, "2026-12-23T04:25:00Z", null),
        ),
    )
}
