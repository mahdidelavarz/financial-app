package ir.finosha.data.local

import androidx.room.*
import ir.finosha.domain.*
import java.time.Instant
import kotlinx.coroutines.flow.Flow
import org.json.JSONObject

@Dao
abstract class LedgerDao {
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
    @Query("SELECT EXISTS(SELECT 1 FROM entries WHERE id = :sourceId)")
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
