package ir.finosha.data

import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import ir.finosha.MainActivity
import ir.finosha.data.local.FinanceDatabase
import ir.finosha.domain.*
import ir.finosha.ui.theme.ThemeStore
import java.time.Instant
import javax.inject.Inject
import javax.inject.Provider
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@HiltAndroidTest
@Config(application = HiltTestApplication::class)
@RunWith(RobolectricTestRunner::class)
class RoomLedgerRepositoryTest {
    @get:Rule val hilt = HiltAndroidRule(this)
    @Inject lateinit var database: FinanceDatabase
    @Inject lateinit var repository: LedgerRepository
    @Inject lateinit var repositories: Provider<LedgerRepository>
    @Inject lateinit var themes: Provider<ThemeStore>

    private val at = Instant.parse("2026-01-01T10:00:00.123456789Z")
    private val account = Account("a", "حساب حقوق", "ملت", Opening(Rial(1001), at),
        "0001", "002", "#004444", "توضیحات")
    private val expense = Entry("e", EntryType.EXPENSE, Rial(-301), at, "کتاب")

    @Before fun inject() = hilt.inject()

    @After fun close() {
        if (::database.isInitialized) database.close()
        RuntimeEnvironment.getApplication().deleteDatabase("finosha.db")
    }

    @Test fun activityReceivesTheApplicationThemeStore() {
        val controller = Robolectric.buildActivity(MainActivity::class.java).setup()
        try {
            assertSame(themes.get(), controller.get().themeStore)
        } finally {
            controller.pause().stop().destroy()
        }
    }

    @Test fun applicationBindingsShareOneStore() = runBlocking {
        assertSame(repository, repositories.get())
        assertSame(themes.get(), themes.get())
        assertTrue(repository.observeAccounts().first().isEmpty())
        repository.createAccount(account)
        assertEquals(listOf(account), repository.observeAccounts().first())
        assertEquals(1, database.ledgerDao().history("a").size)
    }

    @Test fun oneSubscriptionTracksCreationChangesAndOpeningCorrections() = runBlocking {
        withTimeout(15_000) {
            var step = 0
            repository.observeLedger("a").take(6).collect { snapshot ->
                when (step++) {
                    0 -> {
                        assertNull(snapshot)
                        repository.createAccount(account)
                    }
                    1 -> {
                        assertEquals(AccountLedger(account, emptyList()), snapshot)
                        repository.commit("a", LedgerChange.Add(expense))
                    }
                    2 -> {
                        assertEquals(Rial(700), snapshot!!.ledger.balance)
                        repository.commit("a", LedgerChange.Delete("e", at))
                    }
                    3 -> {
                        assertFalse(snapshot!!.entries.single().isActive)
                        assertEquals(Rial(1001), snapshot.ledger.balance)
                        repository.commit("a", LedgerChange.Restore("e"))
                    }
                    4 -> {
                        assertEquals(expense, snapshot!!.entries.single())
                        repository.commit("a", LedgerChange.CorrectOpening(Opening(Rial(2001), at)))
                    }
                    5 -> {
                        assertEquals(Rial(2001), snapshot!!.account.opening.balance)
                        assertEquals(Rial(1700), snapshot.ledger.balance)
                    }
                }
            }
            assertEquals(6, step)
        }
    }

    @Test fun rejectedAndUnconfirmedChangesLeaveNoAuditEvent() = runBlocking {
        repository.createAccount(account)
        val early = expense.copy(occurredAt = at.minusNanos(1))
        assertEquals(WriteResult.Rejected(Rejection.BEFORE_OPENING),
            repository.commit("a", LedgerChange.Add(early)))
        val debit = LedgerChange.Add(expense.copy(change = Rial(-1002)))
        assertEquals(WriteResult.Confirm(Rial(-1)), repository.commit("a", debit))
        assertEquals(1, database.ledgerDao().history("a").size)
        assertEquals(WriteResult.Saved, repository.commit("a", debit, Rial(-1)))
        assertEquals(Rial(-1), repository.observeLedger("a").first()!!.ledger.balance)
        assertEquals(2, database.ledgerDao().history("a").size)
    }
}
