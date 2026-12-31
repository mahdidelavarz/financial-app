package ir.finosha.ui

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import ir.finosha.MainActivity
import ir.finosha.data.local.FinanceDatabase
import ir.finosha.domain.*
import java.time.Instant
import javax.inject.Inject
import kotlinx.coroutines.runBlocking
import org.junit.*
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@HiltAndroidTest
@Config(application = HiltTestApplication::class)
@RunWith(RobolectricTestRunner::class)
class LiveDashboardTest {
    @get:Rule(order = 0) val hilt = HiltAndroidRule(this)
    @get:Rule(order = 1) val compose = createAndroidComposeRule<MainActivity>()
    @Inject lateinit var repository: LedgerRepository
    @Inject lateinit var database: FinanceDatabase

    @Before fun setup() = hilt.inject()

    @After fun close() {
        if (::database.isInitialized) database.close()
    }

    private fun awaitText(text: String) {
        compose.waitUntil(15000) {
            compose.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty()
        }
    }

    @Test fun realWritesUpdateTheVisibleDashboardWithoutRestarting() {
        val at = Instant.parse("2026-12-23T09:00:00Z")
        val id = "primary"
        runBlocking {
            repository.createAccount(Account(id, "خانه", "ملی", Opening(Rial(100000), at)))
        }
        awaitText("۱۰٬۰۰۰")
        compose.onNodeWithTag("empty-ledger").assertExists()
        val purchase = Entry("one", EntryType.EXPENSE, Rial(-20000), at, "نان")
        fun commit(change: LedgerChange) = runBlocking {
            Assert.assertEquals(WriteResult.Saved, repository.commit(id, change))
        }
        commit(LedgerChange.Add(purchase))
        awaitText("۸٬۰۰۰")
        compose.onNodeWithText("نان", substring = true).assertExists()
        compose.onNodeWithTag("empty-ledger").assertDoesNotExist()
        commit(LedgerChange.Edit(purchase.copy(change = Rial(-30000))))
        awaitText("۷٬۰۰۰")
        commit(LedgerChange.Delete("one", at.plusSeconds(1)))
        awaitText("۱۰٬۰۰۰")
        compose.onNodeWithText("نان", substring = true).assertDoesNotExist()
        compose.onNodeWithTag("empty-ledger").assertExists()
        commit(LedgerChange.Restore("one"))
        awaitText("۷٬۰۰۰")
        compose.onNodeWithContentDescription("پنهان کردن مانده").performClick()
        commit(LedgerChange.CorrectOpening(Opening(Rial(150000), at)))
        compose.onNodeWithText("۱۲٬۰۰۰", substring = true).assertDoesNotExist()
        compose.onNodeWithContentDescription("نمایش مانده").performClick()
        awaitText("۱۲٬۰۰۰")
    }
}
