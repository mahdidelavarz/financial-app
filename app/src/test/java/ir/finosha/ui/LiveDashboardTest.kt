package ir.finosha.ui

import androidx.compose.ui.test.*
import androidx.lifecycle.ViewModelProvider
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import ir.finosha.MainActivity
import ir.finosha.ui.entry.EntryViewModel
import ir.finosha.ui.entry.EntryDraft
import ir.finosha.ui.account.AccountSetupViewModel
import ir.finosha.ui.account.SetupState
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

    private fun startAccount() {
        runBlocking {
            repository.createAccount(Account("primary", "خانه", "ملی",
                Opening(Rial(100000), Instant.parse("2026-12-23T09:00:00Z"))))
        }
        awaitText("۱۰٬۰۰۰")
    }

    private fun click(tag: String) {
        val node = compose.onNodeWithTag(tag)
        if (tag.startsWith("entry-")) node.performScrollTo()
        node.performClick()
    }

    private fun fill(tag: String, value: String) {
        compose.onNodeWithTag("entry-" + tag).performScrollTo().performTextReplacement(value)
    }

    private fun awaitClosed() {
        compose.waitUntil(15000) { compose.onAllNodesWithTag("entry-save").fetchSemanticsNodes().isEmpty() }
    }

    @Test fun createEditDeleteRestoreFromDashboard() {
        startAccount()
        click("add-entry")
        fill("amount", "۲۰۰۰")
        fill("title", "رفت و آمد")
        fill("notes", "مسیر خانه")
        click("entry-save")
        awaitClosed()
        awaitText("۸٬۰۰۰")
        compose.onNodeWithText("رفت و آمد").performClick()
        compose.onNodeWithTag("entry-notes").assertTextContains("مسیر خانه")
        fill("amount", "3000")
        click("entry-save")
        awaitClosed()
        awaitText("۷٬۰۰۰")
        compose.onNodeWithText("رفت و آمد").performClick()
        click("entry-delete")
        compose.onNodeWithTag("confirm-change").performClick()
        awaitClosed()
        awaitText("۱۰٬۰۰۰")
        click("toggle-deleted")
        compose.onNodeWithText("رفت و آمد").performClick()
        click("entry-save")
        awaitClosed()
        awaitText("۷٬۰۰۰")
        click("toggle-deleted")
        compose.activityRule.scenario.recreate()
        awaitText("رفت و آمد")
        awaitText("۷٬۰۰۰")
        runBlocking {
            val dao = database.ledgerDao()
            Assert.assertEquals(1, dao.entries("primary").size)
            Assert.assertEquals(5, dao.history("primary").size)
        }
    }

    @Test fun invalidAndCancelledWritesAreNotSaved() {
        startAccount()
        click("add-entry")
        fill("amount", "0")
        click("entry-save")
        compose.onNodeWithTag("entry-error").assertExists()
        fill("amount", "۱۲۰۰۰")
        fill("date", "1404/01/02")
        click("entry-save")
        awaitText("زودترین زمان مجاز")
        fill("date", "1405/11/01")
        click("entry-save")
        awaitText("−۲٬۰۰۰")
        compose.onNodeWithTag("cancel-change").performClick()
        runBlocking { Assert.assertEquals(1, database.ledgerDao().history("primary").size) }
        click("entry-save")
        awaitText("تأیید مانده منفی")
        compose.onNodeWithTag("confirm-change").performClick()
        awaitClosed()
        awaitText("−۲٬۰۰۰")
    }

    @Test fun incomeAdjustmentAndOpeningCorrectionUseSeparateOperations() {
        startAccount()
        click("add-entry")
        compose.onNodeWithText("درآمد").performClick()
        fill("amount", "۵۰۰")
        click("entry-save")
        awaitClosed()
        awaitText("۱۰٬۵۰۰")
        click("add-entry")
        compose.onNodeWithText("تعدیل").performClick()
        compose.onNodeWithText("کاهش").performClick()
        fill("amount", "200.1")
        click("entry-save")
        awaitClosed()
        awaitText("۱۰٬۲۹۹٫۹")
        click("opening-edit")
        fill("amount", "20000")
        click("entry-save")
        awaitClosed()
        awaitText("۲۰٬۲۹۹٫۹")
        runBlocking {
            val ledger = database.ledgerDao().ledger("primary")
            Assert.assertEquals(Rial(5000), ledger.income)
            Assert.assertEquals(Rial.ZERO, ledger.expenses)
            Assert.assertEquals(2, ledger.entries.size)
        }
    }

    @Test fun repeatedSaveCannotApproveANegativeOpening() {
        awaitText("اولین حساب بانکی")
        val vm = compose.runOnIdle { ViewModelProvider(compose.activity)[AccountSetupViewModel::class.java] }
        compose.runOnIdle {
            val form = vm.state.value as SetupState.Form
            vm.edit(form.draft.copy(name = "حساب", bank = "ملت", amount = "100", negative = true))
            vm.submit()
            val dialog = vm.state.value as SetupState.Form
            Assert.assertNotNull(dialog.confirm)
            vm.submit()
            Assert.assertSame(dialog, vm.state.value)
            vm.edit(dialog.draft)
            vm.confirm(dialog)
            Assert.assertNull((vm.state.value as SetupState.Form).confirm)
        }
        runBlocking { Assert.assertNull(database.ledgerDao().account("primary")) }
    }

    @Test fun repeatedSubmitAndStaleConfirmationCannotApproveAnExpense() {
        startAccount()
        val account = runBlocking { database.ledgerDao().account("primary")!! }
        val draft = EntryDraft.start(Account("primary", "خانه", "ملی", account.opening()),
            CurrencyUnit.TOMAN).copy(amount = "20000", date = "1405/11/01")
        val vm = compose.runOnIdle {
            ViewModelProvider(compose.activity)[EntryViewModel::class.java].also { it.open(draft); it.submit() }
        }
        awaitText("مانده پس از تغییر")
        compose.runOnIdle {
            val warning = vm.state.value!!
            vm.submit()
            Assert.assertSame(warning, vm.state.value)
            vm.edit(draft.copy(amount = "30000"))
            vm.confirm(warning)
            Assert.assertNull(vm.state.value!!.warning)
        }
        runBlocking { Assert.assertEquals(1, database.ledgerDao().history("primary").size) }
    }

    @Test fun cancellingNegativeIncomeDeletionPreservesBothRowsAndHistory() {
        startAccount()
        val at = Instant.parse("2026-12-24T09:00:00Z")
        runBlocking {
            repository.commit("primary", LedgerChange.Add(Entry("in", EntryType.INCOME, Rial(50000), at, "پاداش")))
            repository.commit("primary", LedgerChange.Add(Entry("out", EntryType.EXPENSE, Rial(-140000), at)))
        }
        awaitText("۱٬۰۰۰")
        compose.onNodeWithText("پاداش").performClick()
        click("entry-delete")
        compose.onNodeWithTag("confirm-change").performClick()
        awaitText("−۴٬۰۰۰")
        compose.onNodeWithTag("cancel-change").performClick()
        compose.onNodeWithText("انصراف").performScrollTo().performClick()
        awaitClosed()
        awaitText("۱٬۰۰۰")
        runBlocking {
            val dao = database.ledgerDao()
            Assert.assertEquals(3, dao.history("primary").size)
            Assert.assertTrue(dao.ledger("primary").entries.all { it.isActive })
        }
    }

    @Test fun addAccountAndSwitchWithoutMixingEntries() {
        startAccount()
        click("accounts")
        click("add-account")
        awaitText("افزودن حساب")
        fun input(tag: String, value: String) {
            compose.onNodeWithTag(tag).performScrollTo().performTextReplacement(value)
        }
        input("name", "پس‌انداز")
        input("bank", "ملت")
        input("amount", "2500")
        compose.onNodeWithTag("save").performScrollTo().performClick()
        awaitText("۱۲٬۵۰۰")
        compose.onNodeWithText("پس‌انداز").assertExists()
        val other = runBlocking {
            database.ledgerDao().accountRows().single { it.id != "primary" }
        }
        val expense = Entry("test", EntryType.EXPENSE, Rial(-5000), other.openedAt, "تست دوم")
        runBlocking { repository.commit(other.id, LedgerChange.Add(expense)) }
        awaitText("۱۲٬۰۰۰")
        val list = compose.onNodeWithTag("account-ledger")
        list.performScrollToNode(hasText("تست دوم"))
        compose.onNodeWithText("تست دوم").assertIsDisplayed()
        list.performScrollToIndex(0)
        click("accounts")
        click("account-primary")
        awaitText("خانه")
        list.performScrollToNode(hasTestTag("empty-ledger"))
        compose.onNodeWithText("تست دوم").assertDoesNotExist()
        compose.onNodeWithTag("empty-ledger").assertExists()
        list.performScrollToIndex(0)
        compose.onNodeWithContentDescription("پنهان کردن مانده").performClick()
        compose.onNodeWithText("۱۲٬۰۰۰", substring = true).assertDoesNotExist()
        runBlocking {
            Assert.assertTrue(database.ledgerDao().entries("primary").isEmpty())
            Assert.assertEquals(1, database.ledgerDao().history("primary").size)
            Assert.assertEquals(2, database.ledgerDao().history(other.id).size)
        }
    }

    @Test fun transferFromSelectedAccountChangesTotalOnlyByFee() {
        startAccount()
        runBlocking {
            repository.createAccount(Account("other", "سفر", "ملت", Opening(Rial(20000), Instant.EPOCH)))
        }
        awaitText("۱۲٬۰۰۰")
        click("add-transfer")
        click("transfer-to-other")
        compose.onNodeWithTag("transfer-amount").performScrollTo().performTextReplacement("۱۰۰۰")
        compose.onNodeWithTag("transfer-fee").performScrollTo().performTextReplacement("۵")
        compose.onNodeWithTag("transfer-submit").performScrollTo().performClick()
        awaitText("۱۱٬۹۹۵")
        runBlocking {
            Assert.assertEquals(Rial(89950), database.ledgerDao().ledger("primary").balance)
            Assert.assertEquals(Rial(30000), database.ledgerDao().ledger("other").balance)
        }
    }
}
