package com.mahdidelavarz.finance.domain

import java.time.Instant

data class Opening(val balance: Rial, val at: Instant)

enum class EntryType { INCOME, EXPENSE, ADJUSTMENT }

/** What the user picks in the form. The sign of the stored change comes from here. */
enum class EntryKind(val type: EntryType, val increases: Boolean) {
    INCOME(EntryType.INCOME, true),
    EXPENSE(EntryType.EXPENSE, false),
    ADJUSTMENT_UP(EntryType.ADJUSTMENT, true),
    ADJUSTMENT_DOWN(EntryType.ADJUSTMENT, false),
}

data class Entry(
    val id: String,
    val type: EntryType,
    /** Signed effect on the balance. */
    val change: Rial,
    val occurredAt: Instant,
    val title: String? = null,
    val description: String? = null,
    val deletedAt: Instant? = null,
) {
    val isActive get() = deletedAt == null

    init {
        require(change != Rial.ZERO) { "An entry must change the balance" }
        require(type != EntryType.INCOME || change > Rial.ZERO) { "Income must be positive" }
        require(type != EntryType.EXPENSE || change < Rial.ZERO) { "Expense must be negative" }
    }

    companion object {
        /** [amount] is the positive magnitude the user typed. */
        fun of(
            id: String,
            kind: EntryKind,
            amount: Rial,
            occurredAt: Instant,
            title: String? = null,
            description: String? = null,
        ): Entry {
            require(amount > Rial.ZERO) { "Amount must be positive" }
            val change = if (kind.increases) amount else -amount
            return Entry(id, kind.type, change, occurredAt, title, description)
        }
    }
}

sealed interface LedgerChange {
    data class Add(val entry: Entry) : LedgerChange
    data class Edit(val entry: Entry) : LedgerChange
    data class Delete(val entryId: String, val at: Instant) : LedgerChange
    data class Restore(val entryId: String) : LedgerChange
    data class CorrectOpening(val opening: Opening) : LedgerChange
}

enum class Rejection { BEFORE_OPENING, OPENING_AFTER_ENTRY, AMOUNT_TOO_LARGE }

sealed interface Preview {
    data class Rejected(val reason: Rejection) : Preview

    /** Nothing is saved yet. When [needsConfirmation] is true, show [balance] and ask first. */
    data class Ready(
        val ledger: Ledger,
        val balance: Rial,
        val needsConfirmation: Boolean,
    ) : Preview
}

/** One account's opening balance and entries. The balance is always derived. */
data class Ledger(val opening: Opening, val entries: List<Entry> = emptyList()) {

    val balance: Rial get() = active.fold(opening.balance) { sum, entry -> sum + entry.change }
    val income: Rial get() = total(EntryType.INCOME)
    val expenses: Rial get() = -total(EntryType.EXPENSE)

    private val active get() = entries.filter { it.isActive }

    private fun total(type: EntryType) =
        active.filter { it.type == type }.fold(Rial.ZERO) { sum, entry -> sum + entry.change }

    /** Works out the result of [change] without modifying this ledger. */
    fun preview(change: LedgerChange): Preview {
        val next = apply(change)
        if (next.active.any { it.occurredAt < next.opening.at }) {
            val reason = if (change is LedgerChange.CorrectOpening) {
                Rejection.OPENING_AFTER_ENTRY
            } else {
                Rejection.BEFORE_OPENING
            }
            return Preview.Rejected(reason)
        }
        val after = try {
            next.balance
        } catch (_: ArithmeticException) {
            return Preview.Rejected(Rejection.AMOUNT_TOO_LARGE)
        }
        return Preview.Ready(next, after, needsConfirmation = after < Rial.ZERO && after < balance)
    }

    private fun apply(change: LedgerChange): Ledger = when (change) {
        is LedgerChange.Add -> {
            require(entries.none { it.id == change.entry.id }) { "Duplicate entry ID" }
            require(change.entry.isActive) { "A new entry cannot be deleted" }
            copy(entries = entries + change.entry)
        }
        is LedgerChange.Edit -> replace(change.entry.id, active = true) {
            require(change.entry.isActive) { "Use Delete to delete an entry" }
            change.entry
        }
        is LedgerChange.Delete -> replace(change.entryId, active = true) { it.copy(deletedAt = change.at) }
        is LedgerChange.Restore -> replace(change.entryId, active = false) { it.copy(deletedAt = null) }
        is LedgerChange.CorrectOpening -> copy(opening = change.opening)
    }

    private fun replace(id: String, active: Boolean, transform: (Entry) -> Entry): Ledger {
        val current = requireNotNull(entries.find { it.id == id }) { "Unknown entry" }
        require(current.isActive == active) { "Entry is ${if (active) "deleted" else "not deleted"}" }
        return copy(entries = entries.map { if (it.id == id) transform(it) else it })
    }
}
