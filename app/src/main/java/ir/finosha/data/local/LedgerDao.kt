package ir.finosha.data.local

import androidx.room.*
import ir.finosha.domain.*
import java.time.Instant
import kotlinx.coroutines.flow.Flow
import org.json.JSONObject

@Dao
abstract class LedgerDao {
    @Query("SELECT * FROM entries WHERE id = :key OR id = :feeKey")
    protected abstract suspend fun linked(key: String, feeKey: String): List<EntryRow>

    @Transaction
    open suspend fun transfer(change: TransferChange, confirmedRials: Long? = null): WriteResult {
        val now = Instant.now()
        val operation = when (change) {
            is TransferChange.Create -> Operation.ADD
            is TransferChange.SetDeleted -> if (change.deleted) Operation.DELETE else Operation.RESTORE
        }
        val changes = when (change) {
            is TransferChange.Create -> with(change) {
                val source = requireNotNull(account(from))
                val target = requireNotNull(account(to))
                val rows = buildList {
                    add(Entry(key, EntryType.TRANSFER, -amount, at, "انتقال به ${target.name} · ${target.bank}").toRow(from))
                    add(Entry(key, EntryType.TRANSFER, amount, at, "انتقال از ${source.name} · ${source.bank}").toRow(to))
                    if (fee > Rial.ZERO) {
                        add(Entry("$key:fee", EntryType.EXPENSE, -fee, at, "کارمزد انتقال به ${target.name}").toRow(from))
                    }
                }
                val existing = linked(key, "$key:fee")
                if (existing.isNotEmpty()) {
                    require(existing.toSet() == rows.toSet())
                    return WriteResult.Saved
                }
                rows.map { it.accountId to LedgerChange.Add(it.toEntry()) }
            }
            is TransferChange.SetDeleted -> with(change) {
                require(key.startsWith("transfer:"))
                val rows = linked(key, "$key:fee")
                require(rows.count { it.id == key && it.type == EntryType.TRANSFER } == 2)
                rows.map {
                    val action = if (deleted) LedgerChange.Delete(it.id, now) else LedgerChange.Restore(it.id)
                    it.accountId to action
                }
            }
        }

        // Preview every affected ledger before writing. A rejection returns normally from Room.
        val pending = mutableListOf<Pair<EntryRow, AuditLog>>()
        var warning: Rial? = null
        for ((id, actions) in changes.groupBy({ it.first }, { it.second })) {
            var current = ledger(id)
            for (action in actions) {
                val result = current.preview(action)
                if (result is Preview.Rejected) return WriteResult.Rejected(result.reason)
                check(result is Preview.Ready)
                if (result.needsConfirmation) warning = result.balance
                val key = when (action) {
                    is LedgerChange.Add -> action.entry.id
                    is LedgerChange.Delete -> action.entryId
                    is LedgerChange.Restore -> action.entryId
                    else -> error("Invalid transfer action")
                }
                val before = current.entries.find { it.id == key }
                current = result.ledger
                val after = current.entries.single { it.id == key }
                pending += after.toRow(id) to AuditLog(accountId = id, entryId = key, operation = operation,
                    recordedAt = now, beforeJson = before?.snapshot(), afterJson = after.snapshot())
            }
        }
        warning?.let { if (it.value != confirmedRials) return WriteResult.Confirm(it) }
        for ((row, log) in pending) {
            if (operation == Operation.ADD) insertEntry(row) else check(updateEntry(row) == 1)
            audit(log)
        }
        return WriteResult.Saved
    }

    @Query("SELECT * FROM accounts ORDER BY rowid")
    abstract suspend fun accountRows(): List<AccountRow>

    @Query("SELECT * FROM entries ORDER BY rowid")
    abstract suspend fun allEntries(): List<EntryRow>

    @Query("SELECT * FROM accounts ORDER BY id")
    abstract fun accounts(): Flow<List<AccountRow>>

    @Query("SELECT * FROM accounts WHERE id = :id")
    abstract suspend fun account(id: String): AccountRow?

    // Read in insertion order. Display sorting belongs to the dashboard.
    @Query("SELECT * FROM entries WHERE accountId = :id ORDER BY rowid")
    abstract suspend fun entries(id: String): List<EntryRow>

    // Across accounts, including soft-deleted entries and accounts disconnected since import.
    @Insert abstract suspend fun linkSms(link: TransferSms)

    @Query("SELECT * FROM transfer_sms")
    abstract suspend fun transferLinks(): List<TransferSms>

    @Query("SELECT EXISTS(SELECT 1 FROM transfer_sms WHERE accountId = :account AND entryId = :entry)")
    abstract suspend fun isLinked(account: String, entry: String): Boolean

    @Query("SELECT EXISTS(SELECT 1 FROM entries WHERE id = :sourceId) OR EXISTS(SELECT 1 FROM transfer_sms WHERE sourceId = :sourceId)")
    abstract suspend fun hasSource(sourceId: String): Boolean

    @Query("SELECT * FROM audit_log WHERE accountId = :id ORDER BY sequence")
    abstract suspend fun history(id: String): List<AuditLog>

    @Insert protected abstract suspend fun insertAccount(row: AccountRow)
    @Update protected abstract suspend fun updateAccount(row: AccountRow): Int
    @Insert protected abstract suspend fun insertEntry(row: EntryRow)
    @Update protected abstract suspend fun updateEntry(row: EntryRow): Int
    @Insert protected abstract suspend fun audit(event: AuditLog)

    @Transaction
    open suspend fun create(row: AccountRow) {
        require(row.id.isNotBlank() && row.name.isNotBlank() && row.bank.isNotBlank())
        insertAccount(row)
        audit(AuditLog(accountId = row.id, entryId = null, operation = Operation.CREATE_ACCOUNT,
            recordedAt = Instant.now(), beforeJson = null, afterJson = row.snapshot()))
    }

    @Transaction
    open suspend fun ledger(id: String): Ledger =
        Ledger(requireNotNull(account(id)).opening(), entries(id).map { it.toEntry() })

    // Replay the requested change against current data inside the write transaction.
    @Transaction
    open suspend fun commit(id: String, change: LedgerChange, confirmedRials: Long? = null): WriteResult {
        val account = requireNotNull(account(id))
        val current = Ledger(account.opening(), entries(id).map { it.toEntry() })
        val result = current.preview(change)
        if (result is Preview.Rejected) return WriteResult.Rejected(result.reason)
        check(result is Preview.Ready)
        if (result.needsConfirmation && result.balance.value != confirmedRials) {
            return WriteResult.Confirm(result.balance)
        }

        val now = Instant.now()
        if (change is LedgerChange.CorrectOpening) {
            val updated = account.copy(openingRials = change.opening.balance.value, openedAt = change.opening.at)
            check(updateAccount(updated) == 1)
            audit(AuditLog(accountId = id, entryId = null, operation = Operation.CORRECT_OPENING,
                recordedAt = now, beforeJson = account.snapshot(), afterJson = updated.snapshot()))
        } else {
            val (key, action) = when (change) {
                is LedgerChange.Add -> change.entry.id to Operation.ADD
                is LedgerChange.Edit -> change.entry.id to Operation.EDIT
                is LedgerChange.Delete -> change.entryId to Operation.DELETE
                is LedgerChange.Restore -> change.entryId to Operation.RESTORE
                is LedgerChange.CorrectOpening -> error("Opening handled above")
            }
            val before = current.entries.find { it.id == key }
            val after = result.ledger.entries.single { it.id == key }
            require(after.transferKey == null && after.type != EntryType.TRANSFER)
            val row = after.toRow(id)
            if (before == null) insertEntry(row) else check(updateEntry(row) == 1)
            audit(AuditLog(accountId = id, entryId = key, operation = action,
                recordedAt = now, beforeJson = before?.snapshot(), afterJson = after.snapshot()))
        }
        return WriteResult.Saved
    }
}

private fun AccountRow.snapshot() = JSONObject()
    .put("id", id).put("name", name).put("bank", bank)
    .put("openingRials", openingRials).put("openedAt", openedAt.toString())
    .put("cardLastFour", cardLastFour).put("accountSuffix", accountSuffix)
    .put("color", color).put("description", description).toString()

private fun Entry.snapshot() = JSONObject()
    .put("id", id).put("type", type.name).put("changeRials", change.value)
    .put("occurredAt", occurredAt.toString()).put("deletedAt", deletedAt?.toString())
    .put("title", title).put("description", description).toString()
