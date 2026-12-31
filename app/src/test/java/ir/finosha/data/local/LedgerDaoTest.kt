package ir.finosha.data.local

import android.database.sqlite.SQLiteException
import androidx.room.Room
import ir.finosha.domain.*
import java.time.Instant
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class LedgerDaoTest {
    private val context get() = RuntimeEnvironment.getApplication()
    private lateinit var db: FinanceDatabase
    private val dao get() = db.ledgerDao()
    private val at = Instant.parse("2026-01-01T10:00:00.123456789Z")
    private val account = AccountRow("a", "حساب حقوق", "ملت", 1001, at)
    private val expense = Entry("e", EntryType.EXPENSE, Rial(-301), at, "کتاب")

    @Before fun setup() {
        db = Room.inMemoryDatabaseBuilder(context, FinanceDatabase::class.java).build()
        runBlocking { dao.create(account) }
    }

    @After fun close() = db.close()

    @Test fun editDeleteRestorePreservesSnapshots() = runBlocking {
        dao.commit("a", LedgerChange.Add(expense))
        val edited = expense.copy(change = Rial(-201), title = "دفتر")
        dao.commit("a", LedgerChange.Edit(edited))
        assertEquals(Rial(800), dao.ledger("a").balance)
        dao.commit("a", LedgerChange.Delete("e", at.plusSeconds(5)))
        assertEquals(Rial(1001), dao.ledger("a").balance)
        dao.commit("a", LedgerChange.Restore("e"))
        assertEquals(listOf(edited), dao.ledger("a").entries)
        val log = dao.history("a")
        assertEquals(listOf(Operation.CREATE_ACCOUNT, Operation.ADD, Operation.EDIT,
            Operation.DELETE, Operation.RESTORE), log.map { it.operation })
        assertEquals("کتاب", JSONObject(log[2].beforeJson!!).getString("title"))
        assertEquals(-201L, JSONObject(log[2].afterJson).getLong("changeRials"))
    }

    @Test fun correctionAndRestoreRespectExactBoundary() = runBlocking {
        val early = expense.copy(occurredAt = at.minusNanos(1))
        assertEquals(WriteResult.Rejected(Rejection.BEFORE_OPENING),
            dao.commit("a", LedgerChange.Add(early)))
        dao.commit("a", LedgerChange.Add(expense))
        val correction = LedgerChange.CorrectOpening(Opening(Rial(2001), at.plusNanos(1)))
        assertEquals(WriteResult.Rejected(Rejection.OPENING_AFTER_ENTRY), dao.commit("a", correction))
        dao.commit("a", LedgerChange.Delete("e", at.plusSeconds(1)))
        dao.commit("a", correction)
        assertEquals(WriteResult.Rejected(Rejection.BEFORE_OPENING), dao.commit("a", LedgerChange.Restore("e")))
        val event = dao.history("a").last()
        assertNull(event.entryId)
        assertEquals(1001L, JSONObject(event.beforeJson!!).getLong("openingRials"))
        assertEquals(2001L, JSONObject(event.afterJson).getLong("openingRials"))
        assertEquals(Rial(2001), dao.ledger("a").balance)
    }

    @Test fun staleConfirmationDoesNotWrite() = runBlocking {
        val debit = LedgerChange.Add(expense.copy(change = Rial(-1101)))
        assertEquals(WriteResult.Confirm(Rial(-100)), dao.commit("a", debit))
        dao.commit("a", LedgerChange.Add(expense.copy(id = "other")))
        assertEquals(WriteResult.Confirm(Rial(-401)), dao.commit("a", debit, -100))
        assertEquals(2, dao.history("a").size)
        assertEquals(WriteResult.Saved, dao.commit("a", debit, -401))
        assertEquals(Rial(-401), dao.ledger("a").balance)
    }

    @Test fun failedAuditRollsBackEntry() = runBlocking {
        db.openHelper.writableDatabase.execSQL("""
            CREATE TRIGGER reject_audit BEFORE INSERT ON audit_log
            BEGIN SELECT RAISE(ABORT, 'audit failed'); END
        """.trimIndent())
        try {
            dao.commit("a", LedgerChange.Add(expense))
            fail("Expected audit failure")
        } catch (_: SQLiteException) {
            assertTrue(dao.entries("a").isEmpty())
            assertEquals(1, dao.history("a").size)
        }
    }

    @Test fun accountsAreIsolatedEvenWithMatchingEntryIds() = runBlocking {
        dao.create(account.copy(id = "b"))
        dao.commit("a", LedgerChange.Add(expense))
        dao.commit("b", LedgerChange.Add(expense.copy(change = Rial(-1))))
        assertEquals(Rial(700), dao.ledger("a").balance)
        assertEquals(Rial(1000), dao.ledger("b").balance)
        assertEquals(2, dao.history("a").size)
    }

    @Test fun adjustmentsAndOpeningCorrectionsStayOutOfSpending() = runBlocking {
        dao.commit("a", LedgerChange.Add(expense))
        val adjustment = Entry("adj", EntryType.ADJUSTMENT, Rial(101), at)
        dao.commit("a", LedgerChange.Add(adjustment))
        dao.commit("a", LedgerChange.CorrectOpening(Opening(Rial(2001), at)))
        val saved = dao.ledger("a")
        assertEquals(Rial(1801), saved.balance)
        assertEquals(Rial(301), saved.expenses)
        assertEquals(Rial.ZERO, saved.income)
        assertEquals(2, saved.entries.size)
    }

    @Test fun reopensOffline() = runBlocking {
        val name = "reopen-test.db"
        suspend fun withFile(block: suspend (LedgerDao) -> Unit) {
            val file = Room.databaseBuilder(context, FinanceDatabase::class.java, name).build()
            try {
                block(file.ledgerDao())
            } finally {
                file.close()
            }
        }
        context.deleteDatabase(name)
        try {
            withFile { saved ->
                saved.create(account)
                saved.commit("a", LedgerChange.Add(expense))
                saved.commit("a", LedgerChange.Edit(expense.copy(change = Rial(-201))))
                saved.commit("a", LedgerChange.Delete(expense.id, at.plusSeconds(1)))
            }
            withFile { saved ->
                assertEquals(account, saved.account("a"))
                assertEquals(Rial(1001), saved.ledger("a").balance)
                assertFalse(saved.ledger("a").entries.single().isActive)
                saved.commit("a", LedgerChange.Restore(expense.id))
            }
            withFile { saved ->
                assertEquals(Rial(800), saved.ledger("a").balance)
                assertEquals(expense.copy(change = Rial(-201)), saved.ledger("a").entries.single())
                assertEquals(5, saved.history("a").size)
            }
        } finally {
            context.deleteDatabase(name)
        }
    }

    @Test fun failureWritingHistoryAlsoRollsBackEditsAndOpeningCorrections() = runBlocking {
        dao.commit("a", LedgerChange.Add(expense))
        db.openHelper.writableDatabase.execSQL("""
            CREATE TRIGGER fail_history BEFORE INSERT ON audit_log
            BEGIN SELECT RAISE(ABORT, 'audit failed'); END
        """.trimIndent())
        for (change in listOf(LedgerChange.Edit(expense.copy(change = Rial(-1))),
            LedgerChange.Delete(expense.id, at), LedgerChange.CorrectOpening(Opening(Rial(0), at)))) {
            try {
                dao.commit("a", change, -301)
                fail("Expected failed audit")
            } catch (_: SQLiteException) {
                assertEquals(account, dao.account("a"))
                assertEquals(expense, dao.ledger("a").entries.single())
                assertEquals(2, dao.history("a").size)
            }
        }
    }

    private val move = TransferChange.Create("a", "b", Rial(800), Rial(10), at)

    @Test fun linkedTransferAndFeeRoundTrip() = runBlocking {
        dao.create(account.copy(id = "b"))
        repeat(2) { assertEquals(WriteResult.Saved, dao.transfer(move)) }
        val source = dao.ledger("a")
        val target = dao.ledger("b")
        assertEquals(Rial(191), source.balance)
        assertEquals(Rial(1801), target.balance)
        assertEquals(Rial(10), source.expenses)
        assertEquals(Rial.ZERO, source.income + target.income + target.expenses)
        for (entry in source.entries) {
            assertTrue(runCatching { dao.commit("a", LedgerChange.Delete(entry.id, at)) }
                .exceptionOrNull() is IllegalArgumentException)
        }
        dao.transfer(TransferChange.SetDeleted(move.key, true))
        assertEquals(Rial(1001), dao.ledger("a").balance)
        assertEquals(Rial(1001), dao.ledger("b").balance)
        dao.transfer(TransferChange.SetDeleted(move.key, false))
        assertEquals(source.entries, dao.ledger("a").entries)
        assertEquals(target.entries, dao.ledger("b").entries)
        assertEquals(7, dao.history("a").size)
        assertEquals(4, dao.history("b").size)
    }

    @Test fun invalidDestinationNeverPostsSource() = runBlocking {
        dao.create(account.copy(id = "b", openedAt = at.plusSeconds(1), openingRials = Long.MAX_VALUE))
        assertEquals(WriteResult.Rejected(Rejection.BEFORE_OPENING), dao.transfer(move))
        assertEquals(WriteResult.Rejected(Rejection.AMOUNT_TOO_LARGE), dao.transfer(move.copy(at = at.plusSeconds(1))))
        assertTrue(dao.allEntries().isEmpty())
    }

    @Test fun confirmationIncludesFeeAndDetectsStaleBalance() = runBlocking {
        dao.create(account.copy(id = "b"))
        val large = move.copy(amount = Rial(1000))
        assertEquals(WriteResult.Confirm(Rial(-9)), dao.transfer(large))
        dao.commit("a", LedgerChange.Add(expense))
        assertEquals(WriteResult.Confirm(Rial(-310)), dao.transfer(large, -9))
        assertTrue(dao.entries("b").isEmpty())
        assertEquals(WriteResult.Saved, dao.transfer(large, -310))
        assertEquals(Rial(-310), dao.ledger("a").balance)
    }

    @Test fun targetFailureRollsBackSourceAndHistory() = runBlocking {
        dao.create(account.copy(id = "b"))
        db.openHelper.writableDatabase.execSQL("""
            CREATE TRIGGER reject_target BEFORE INSERT ON entries WHEN NEW.accountId = 'b'
            BEGIN SELECT RAISE(ABORT, 'target failed'); END
        """.trimIndent())
        assertTrue(runCatching { dao.transfer(move) }.exceptionOrNull() is SQLiteException)
        assertTrue(dao.allEntries().isEmpty())
        assertEquals(1, dao.history("a").size)
    }

    @Test fun upgradeFromV1PreservesExistingAccountAndMovement() = runBlocking {
        val name = "migration-test.db"
        try {
            val schema = JSONObject(java.io.File("schemas/ir.finosha.data.local.FinanceDatabase/1.json")
                .readText()).getJSONObject("database").getJSONArray("entities")
            context.openOrCreateDatabase(name, 0, null).use { old ->
                for (i in 0 until schema.length()) {
                    val entity = schema.getJSONObject(i)
                    fun create(sql: String) = old.execSQL(sql.replace("\${TABLE_NAME}", entity.getString("tableName")))
                    create(entity.getString("createSql"))
                    val indices = entity.optJSONArray("indices") ?: continue
                    for (j in 0 until indices.length()) create(indices.getJSONObject(j).getString("createSql"))
                }
                old.execSQL("INSERT INTO accounts(id,name,bank,openingRials,openedAt) VALUES ('a','Home','Mehr',1000,'$at')")
                old.execSQL("INSERT INTO entries(accountId,id,type,changeRials,occurredAt) VALUES ('a','e','EXPENSE',-200,'$at')")
                old.version = 1
            }
            val upgraded = Room.databaseBuilder(context, FinanceDatabase::class.java, name).build()
            try {
                assertEquals(Rial(800), upgraded.ledgerDao().ledger("a").balance)
                assertTrue(upgraded.ledgerDao().transferLinks().isEmpty())
            } finally {
                upgraded.close()
            }
        } finally {
            context.deleteDatabase(name)
        }
    }
}
