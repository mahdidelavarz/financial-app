package ir.finosha.data.sms

import androidx.room.Room
import ir.finosha.data.local.AccountRow
import ir.finosha.data.local.FinanceDatabase
import ir.finosha.domain.*
import ir.finosha.domain.sms.MehrReview
import java.time.Instant
import kotlinx.coroutines.*
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class MehrImporterTest {
    private lateinit var db: FinanceDatabase
    private val dao get() = db.ledgerDao()
    private val bindings = mapOf("a" to ir.finosha.domain.sms.MehrBinding("BANK"))
    private fun sms(id: Long, time: String = "12:01", balance: Int = 800) =
        InboxSms(id, 1742546000000L, "BANK", "000000000000005678\n200-\n1404/1/1-$time\nمانده:$balance")

    @Before fun setup() {
        db = Room.inMemoryDatabaseBuilder(RuntimeEnvironment.getApplication(), FinanceDatabase::class.java).build()
        runBlocking {
            dao.create(AccountRow("a", "نمونه", "مهر ایران", 1000,
                Instant.parse("2025-03-21T08:30:00Z"), accountSuffix = "5678"))
        }
    }

    @After fun close() = db.close()

    private suspend fun scan(vararg messages: InboxSms) =
        MehrImporter(db).importBatch(messages.toList()) { bindings }.map { it.second }

    @Test fun repeatedAndConcurrentScansPostOnce() = runBlocking {
        val results = List(4) { async(Dispatchers.Default) { scan(sms(1)).single() } }.awaitAll()
        assertEquals(1, results.count { it == ImportResult.Write(WriteResult.Saved) })
        assertEquals(3, results.count { it == ImportResult.Duplicate })
        assertEquals(Rial(800), dao.ledger("a").balance)
        assertEquals(2, dao.history("a").size)
    }

    @Test fun deletedImportStaysDeleted() = runBlocking {
        scan(sms(1))
        dao.commit("a", LedgerChange.Delete(sms(1).sourceId, Instant.parse("2025-03-22T00:00:00Z")))
        assertEquals(ImportResult.Duplicate, scan(sms(1)).single())
        assertEquals(Rial(1000), dao.ledger("a").balance)
        assertEquals(3, dao.history("a").size)
    }

    @Test fun distinctSameMinuteIsReviewable() = runBlocking {
        val result = scan(sms(1), sms(2, balance = 600))
        assertEquals(ImportResult.Review(MehrReview.Check.SAME_MINUTE), result.last())
        assertFalse(dao.hasSource(sms(2).sourceId))
    }

    @Test fun outOfOrderBatchUsesBankTime() = runBlocking {
        val later = sms(1, "12:02", 600)
        assertTrue(scan(later).single() is ImportResult.Discrepancy)
        assertFalse(dao.hasSource(later.sourceId))
        assertEquals(List(2) { ImportResult.Write(WriteResult.Saved) }, scan(later, sms(2)))
        assertEquals(Rial(600), dao.ledger("a").balance)
    }

    @Test fun rejectedMessagesDoNotWrite() = runBlocking {
        assertEquals(ImportResult.BeforeOpening, scan(sms(1, "11:59")).single())
        assertEquals(ImportResult.Ignored, MehrImporter(db).importBatch(listOf(sms(1))) { emptyMap() }.single().second)
        assertEquals(1, dao.history("a").size)
    }

    private suspend fun move(fee: Long = 0): TransferChange.Create {
        dao.create(AccountRow("b", "مقصد", "مهر ایران", 0,
            Instant.parse("2025-03-21T08:30:00Z"), accountSuffix = "1234"))
        val transfer = TransferChange.Create("a", "b", Rial(200), Rial(fee), Instant.parse("2025-03-21T08:31:20Z"))
        assertEquals(WriteResult.Saved, dao.transfer(transfer))
        return transfer
    }

    @Test fun combinedFeeDelayedDeliveryAndReplayAfterDeletion() = runBlocking {
        val transfer = move(10)
        val sample = sms(50, balance = 790)
        val delayed = InboxSms(50, sample.receivedMillis + 86400000, "BANK", sample.body.replace("200-", "210-"))
        val results = List(3) { async(Dispatchers.Default) { scan(delayed).single() } }.awaitAll()
        assertEquals(1, results.count { it == ImportResult.Linked })
        assertEquals(2, results.count { it == ImportResult.Duplicate })
        assertEquals(Rial(790), dao.ledger("a").balance)
        dao.transfer(TransferChange.SetDeleted(transfer.key, true))
        assertEquals(ImportResult.Duplicate, scan(delayed).single())
        assertEquals(Rial(1000), dao.ledger("a").balance)
        dao.transfer(TransferChange.SetDeleted(transfer.key, false))
        assertEquals(1, dao.transferLinks().size)
        assertEquals(Rial(10), dao.ledger("a").expenses)
    }

    @Test fun ambiguousOrInconsistentMovementCannotChangeLedger() = runBlocking {
        val transfer = move()
        val conflict = ImportResult.Review(MehrReview.Check.TRANSFER_CONFLICT)
        assertEquals(conflict, scan(sms(10, balance = 790)).single())
        dao.transfer(transfer.copy(requestId = java.util.UUID.randomUUID()))
        assertEquals(conflict, scan(sms(11, balance = 600)).single())
        assertTrue(dao.transferLinks().isEmpty())
        assertEquals(Rial(600), dao.ledger("a").balance)
    }

    @Test fun separateFeeHasItsOwnLink() = runBlocking {
        move(10)
        val raw = sms(53, "12:02", 790)
        val fee = InboxSms(53, raw.receivedMillis, raw.sender, raw.body.replace("200-", "10-"))
        assertEquals(listOf(ImportResult.Linked, ImportResult.Linked), scan(sms(52), fee))
        assertEquals(2, dao.transferLinks().size)
        assertEquals(Rial(10), dao.ledger("a").expenses)
    }
}
