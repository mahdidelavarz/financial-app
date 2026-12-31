package ir.finosha.data.sms

import android.Manifest
import android.app.job.JobScheduler
import android.content.ContentProvider
import android.content.ContentValues
import android.database.MatrixCursor
import android.net.Uri
import android.provider.Telephony
import androidx.room.Room
import ir.finosha.data.local.AccountRow
import ir.finosha.data.local.FinanceDatabase
import ir.finosha.data.toDomain
import ir.finosha.domain.AccountLedger
import ir.finosha.domain.TransferChange
import ir.finosha.domain.WriteResult
import ir.finosha.data.RoomLedgerRepository
import kotlinx.coroutines.flow.first
import ir.finosha.domain.Rial
import ir.finosha.domain.sms.SourceSample
import java.time.Instant
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowContentResolver

@RunWith(RobolectricTestRunner::class)
class InboxFlowTest {
    private val address = "TEST.BANK"
    private val body = "000000000000001234\r\n\u200f−۲,۵۰۰,۰۰۰\r\n1404/1/1-12:01\r\n۶,۵۰۰,۰۰۰:مانده"
    private val opened = Instant.parse("2025-03-21T08:30:00Z")

    private inner class Inbox(val messages: List<String>? = null) : ContentProvider() {
        override fun onCreate() = true
        override fun getType(uri: Uri) = null
        override fun insert(uri: Uri, values: ContentValues?): Uri? = error("read only")
        override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?) = error("read only")
        override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?) = error("read only")

        override fun query(uri: Uri, projection: Array<out String>?, selection: String?,
            selectionArgs: Array<out String>?, sortOrder: String?): MatrixCursor {
            assertEquals(Telephony.Sms.Inbox.CONTENT_URI, uri)
            val columns = requireNotNull(projection)
            val cursor = MatrixCursor(columns.toList().toTypedArray())
            if (selection == null) {
                assertEquals(listOf("address"), columns.toList())
                repeat(3) { cursor.addRow(listOf(address)) }
                return cursor
            }
            assertEquals(address, selectionArgs?.first())
            if (selection.contains("date >=")) assertEquals(opened.toEpochMilli().toString(), selectionArgs?.last())
            val rows = messages ?: listOf(body, "رمز خرید", body.replace("12:01", "12:02"))
            rows.forEachIndexed { i, text ->
                val fields = mapOf("_id" to (i + 1).toLong(), "date" to opened.plusSeconds(60L + i * 30).toEpochMilli(),
                    "body" to text, "address" to address)
                cursor.addRow(columns.map { fields.getValue(it) })
            }
            return cursor
        }
    }

    @Test fun sampleToLedgerAndReviewWithoutManualSuffix() = runBlocking {
        val app = RuntimeEnvironment.getApplication()
        shadowOf(app).grantPermissions(Manifest.permission.READ_SMS)
        ShadowContentResolver.registerProviderInternal("sms", Inbox())
        val db = Room.inMemoryDatabaseBuilder(app, FinanceDatabase::class.java).build()
        val store = SmsSources(app)
        val row = AccountRow("test", "نمونه", "مهر ایران", 9_000_000, opened)
        val account = row.toDomain()
        val dao = db.ledgerDao()
        try {
            dao.create(row)
            val sender = store.conversations().single()
            val sample = requireNotNull(SourceSample.from(sender, store.messages(sender, null).rows.first().body))
            store.connect(account, sample)
            val binding = requireNotNull(store.binding(account))
            assertEquals("1234", binding.suffix)
            assertTrue(dao.entries(row.id).isEmpty())
            val importer = MehrImporter(db)
            val first = store.scan(account, binding, importer)
            assertEquals(ScanReport(saved = 1, discrepancies = 1, ignored = 1), first)
            assertEquals(Rial(6_500_000), dao.ledger(row.id).balance)
            val pending = store.pending(AccountLedger(account, dao.ledger(row.id).entries), binding)
            assertEquals(Rial(4_000_000), pending.single().expected)
            assertEquals(Rial(6_500_000), pending.single().sample?.reportedBalance)
            assertEquals(1, store.scan(account, binding, importer).duplicates)
            assertEquals(2, dao.history(row.id).size)

            store.setLive(account, binding, true)
            val scheduler = requireNotNull(app.getSystemService(JobScheduler::class.java))
            assertNotNull(scheduler.getPendingJob(SmsJobs.WATCH))
            val second = account.copy(id = "second")
            assertTrue(runCatching { store.connect(second, sample) }.exceptionOrNull() is SourceConflict)
            val other = requireNotNull(SourceSample.from(sender, body.replace("1234", "6789")))
            store.connect(second, other)
            assertNotNull(scheduler.getPendingJob(SmsJobs.WATCH))
            store.setLive(second, requireNotNull(store.binding(second)), true)
            store.disconnect(second.id)
            assertEquals(listOf(row.id), store.liveIds())
            assertNotNull(scheduler.getPendingJob(SmsJobs.WATCH))
            shadowOf(app).denyPermissions(Manifest.permission.READ_SMS)
            assertTrue(runCatching { store.scan(account, binding, importer) }.exceptionOrNull() is SecurityException)
            store.disconnect(row.id)
            assertNull(store.window(row.id))
            assertNull(store.binding(account))
            assertNull(scheduler.getPendingJob(SmsJobs.WATCH))
            assertEquals(1, dao.entries(row.id).size)
        } finally {
            db.close()
        }
    }

    @Test fun sharedSenderAndLateCreditSurviveOfflineReopen() = runBlocking {
        val app = RuntimeEnvironment.getApplication()
        shadowOf(app).grantPermissions(Manifest.permission.READ_SMS)
        val debit = body.replace("1234", "2468")
        val messages = mutableListOf(debit)
        ShadowContentResolver.registerProviderInternal("sms", Inbox(messages))
        val store = SmsSources(app)
        val a = AccountRow("left", "خانه", "مهر ایران", 9_000_000, opened).toDomain()
        val b = a.copy(id = "right", name = "سفر")
        val credit = "000000000000001357\n2,500,000+\n1404/1/1-12:02\nمانده:11,500,000"
        val move = TransferChange.Create(a.id, b.id, Rial(2500000), Rial(100), opened.plusSeconds(80))
        val filename = "transfer-test.db"
        fun open() = Room.databaseBuilder(app, FinanceDatabase::class.java, filename).build()
        var db = open()
        try {
            val repo = RoomLedgerRepository(db)
            repo.createAccount(a)
            repo.createAccount(b)
            store.connect(a, requireNotNull(SourceSample.from(address, debit)))
            store.connect(b, requireNotNull(SourceSample.from(address, credit)))
            assertEquals(WriteResult.Saved, repo.transfer(move))
            val left = requireNotNull(store.binding(a))
            assertEquals(1, store.scan(a, left, MehrImporter(db)).linked)
            val first = repo.observeLedger(a.id).first()!!
            assertTrue(store.pending(first, left).isEmpty())
            assertTrue(repo.observeLedger(b.id).first()!!.transferSms.isEmpty())
            val history = db.ledgerDao().history(a.id)
            db.close()
            db = open()
            val reopened = RoomLedgerRepository(db)
            assertEquals(history, db.ledgerDao().history(a.id))
            assertEquals(first, reopened.observeLedger(a.id).first())
            assertEquals(Rial(17999900), reopened.observePortfolio().first().total)
            messages.add(credit)
            val right = requireNotNull(store.binding(b))
            assertEquals(1, store.scan(b, right, MehrImporter(db)).linked)
            assertEquals(2, store.scan(a, left, MehrImporter(db)).duplicates)
            val final = reopened.observePortfolio().first()
            assertTrue(final.ledgers.all { move.key in it.transferSms })
            assertEquals(listOf(Rial(6499900), Rial(11500000)), final.accounts.map { it.balance })
            assertEquals(Rial(100), final.ledgers.first().ledger.expenses)
            assertEquals(Rial.ZERO, final.ledgers.last().ledger.income)
            assertEquals(3, db.ledgerDao().allEntries().size)
        } finally {
            db.close()
            app.deleteDatabase(filename)
            store.disconnect(a.id)
            store.disconnect(b.id)
        }
    }
}
