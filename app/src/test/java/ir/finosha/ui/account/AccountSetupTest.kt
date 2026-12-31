package ir.finosha.ui.account

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import ir.finosha.MainActivity
import ir.finosha.domain.CurrencyUnit
import ir.finosha.domain.Rial
import java.time.Instant
import java.time.ZoneId
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class AccountDraftTest {
    private val zone = ZoneId.of("Asia/Tehran")
    private val draft = AccountDraft(" حقوق ", "ملت", "۱۲۳٬۴۵۶٫۷", date = "۱۴۰۵/۱۰/۰۲", time = "۱۲:۳۰")

    @Test fun exactJalaliOpeningAndOptionalDetails() {
        val account = (draft.copy(card = "۰۰۷۱", suffix = "02", notes = "  مثال  ", color = "blue")
            .validate(zone) as Validation.Valid).account
        assertEquals(Instant.parse("2026-12-23T09:00:00Z"), account.opening.at)
        assertEquals(Rial(1234567), account.opening.balance)
        assertEquals("حقوق", account.name)
        assertEquals("0071", account.cardLastFour)
        assertEquals("02", account.accountSuffix)
        assertEquals("مثال", account.description)
        assertEquals("blue", account.color)
    }

    @Test fun conversionPreservesOddRialsAndZero() {
        val rials = draft.switchUnit()!!
        assertEquals(CurrencyUnit.RIAL, rials.unit)
        assertEquals("۱٬۲۳۴٬۵۶۷", rials.amount)
        assertEquals(draft, rials.switchUnit())
        val zero = draft.copy(amount = "0")
        assertEquals(Rial.ZERO, (zero.validate(zone) as Validation.Valid).account.opening.balance)
        assertNull(draft.copy(amount = "1.23").switchUnit())
    }

    @Test fun invalidFieldsNeverPass() {
        listOf(draft.copy(name = " "), draft.copy(bank = ""), draft.copy(amount = ""),
            draft.copy(amount = "922337203685477581"), draft.copy(card = "۱۲۳"),
            draft.copy(time = "24:00"), draft.copy(date = "1405/07/31"),
            draft.copy(date = "1405/13/05"), draft.copy(date = "1405/01/00")
        ).forEach { assertTrue(it.validate(zone) is Validation.Error) }
    }
}

@RunWith(RobolectricTestRunner::class)
class AccountSetupTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    private fun awaitTag(tag: String) {
        compose.waitUntil(15000) { compose.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty() }
    }

    private fun enterAccount() {
        awaitTag("name")
        compose.onNodeWithTag("name").performTextReplacement("حساب تست")
        compose.onNodeWithTag("bank").performTextReplacement("ملت")
        compose.onNodeWithTag("amount").performTextReplacement("۱۰۰٫۱")
    }

    @Test fun savesAndReopensWithoutSampleTransactions() {
        enterAccount()
        compose.onNodeWithTag("unit").performScrollTo().performClick()
        compose.onNodeWithTag("save").performScrollTo().performClick()
        awaitTag("balance-card")
        compose.activityRule.scenario.recreate()
        awaitTag("balance-card")
        compose.onNodeWithText("حساب تست").assertExists()
        compose.onNodeWithText("ملت").assertExists()
        compose.onNodeWithTag("empty-ledger").assertExists()
        compose.onNodeWithText("مشاهده داشبورد با داده‌های نمونه").assertDoesNotExist()
        compose.onNodeWithText("۱۰۰٫۱", substring = true).assertExists()
        compose.onNodeWithText("خرید کتاب").assertDoesNotExist()
        compose.onNodeWithTag("dashboard-unit").performClick()
        compose.onNodeWithText("۱٬۰۰۱", substring = true).assertExists()
        compose.onNodeWithTag("dashboard-unit").performClick()
        compose.onNodeWithText("۱۰۰٫۱", substring = true).assertExists()
    }

    @Test fun negativeOpeningCanBeCancelledThenConfirmed() {
        enterAccount()
        compose.onNode(isToggleable()).performScrollTo().performClick()
        compose.onNodeWithTag("save").performScrollTo().performClick()
        compose.onNodeWithText("انصراف").performClick()
        compose.onNodeWithTag("balance-card").assertDoesNotExist()
        compose.onNodeWithTag("save").performScrollTo().performClick()
        compose.onNodeWithText("تأیید و ذخیره").performClick()
        awaitTag("balance-card")
        compose.onNodeWithText("−۱۰۰٫۱", substring = true).assertExists()
    }
}
