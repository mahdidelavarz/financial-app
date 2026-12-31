package ir.finosha.data.sms

import androidx.room.withTransaction
import ir.finosha.data.local.FinanceDatabase
import ir.finosha.data.local.LedgerDao
import ir.finosha.data.toDomain
import ir.finosha.domain.*
import ir.finosha.domain.sms.*
import ir.finosha.time.parseJalali
import java.time.ZoneId
import javax.inject.Inject

/** Both notifications and scans must resolve to the same persisted inbox row. */
internal class InboxSms(val rowId: Long, val receivedMillis: Long, val sender: String, val body: String) {
    init { require(rowId > 0 && receivedMillis > 0) }
    val sourceId get() = "sms:v1:$rowId:$receivedMillis"
}

internal sealed interface ImportResult {
    data object Linked : ImportResult
    data object Duplicate : ImportResult
    data object Ignored : ImportResult
    data object BeforeOpening : ImportResult
    data class Review(val reason: MehrReview.Check) : ImportResult
    data class Discrepancy(val projection: MehrReview.Projection) : ImportResult
    data class Write(val result: WriteResult) : ImportResult
}

internal class MehrImporter @Inject constructor(private val database: FinanceDatabase) {
    // Map of account IDs to user-selected Mehr senders. Reload bindings per transaction.
    suspend fun importBatch(
        messages: List<InboxSms>,
        bindings: suspend () -> Map<String, MehrBinding>,
    ): List<Pair<String, ImportResult>> {
        val zone = ZoneId.of("Asia/Tehran")
        val ordered = messages.map { message ->
            val at = parseMehrIran(message.body)?.let { parseJalali(it.jalaliDate, it.localTime, zone) }
            message to at
        }.sortedWith(compareBy({ it.second }, { it.first.receivedMillis }, { it.first.rowId }))
        return ordered.map { (sms, _) ->
            sms.sourceId to database.withTransaction {
                database.ledgerDao().importMehr(sms, bindings())
            }
        }
    }
}

/** Must run in the same Room transaction as the duplicate check and audit write. */
private suspend fun LedgerDao.importMehr(sms: InboxSms, bindings: Map<String, MehrBinding>): ImportResult {
    if (sms.sender.isBlank() || bindings.values.none { it.sender == sms.sender }) return ImportResult.Ignored
    if (hasSource(sms.sourceId)) return ImportResult.Duplicate
    val sources = bindings.filterValues { it.sender == sms.sender }.map { (id, binding) ->
        val account = account(id)?.toDomain() ?: return ImportResult.Review(MehrReview.Check.ACCOUNT_UNKNOWN)
        MehrSource(sms.sender, AccountLedger(account, entries(id).map { it.toEntry() }), binding.suffix)
    }
    val projection = when (val review = reviewMehrSms(sms.sender, sms.body, sources)) {
        MehrReview.Ignored -> return ImportResult.Ignored
        MehrReview.BeforeOpening -> return ImportResult.BeforeOpening
        is MehrReview.Check -> return ImportResult.Review(review)
        is MehrReview.Linked -> {
            if (isLinked(review.accountId, review.entryId)) {
                return ImportResult.Review(MehrReview.Check.TRANSFER_CONFLICT)
            }
            linkSms(ir.finosha.data.local.TransferSms(sms.sourceId, review.accountId, review.entryId))
            return ImportResult.Linked
        }
        is MehrReview.Projection -> review
    }
    if (projection.discrepancy) return ImportResult.Discrepancy(projection)
    val movement = projection.candidate.movement
    val kind = if (movement.direction == Direction.CREDIT) EntryKind.INCOME else EntryKind.EXPENSE
    val entry = Entry.of(sms.sourceId, kind, movement.amount, projection.minute)
    return ImportResult.Write(commit(projection.accountId, LedgerChange.Add(entry)))
}
