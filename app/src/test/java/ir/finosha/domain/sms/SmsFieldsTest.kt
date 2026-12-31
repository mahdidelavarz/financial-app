package ir.finosha.domain.sms

import ir.finosha.domain.Rial
import org.junit.Assert.*
import org.junit.Test

class SmsFieldsTest {
    @Test fun keepsIdentifiersAndLineBoundaries() {
        val text = normalizeSms("  بانك نمونه\r\nحساب: ۰۰١٢\rمانده: −۳۰۰ ريال\n")
        assertEquals("بانک نمونه\nحساب: 0012\nمانده: −300 ریال", text)
        assertEquals(text, normalizeSms(text))
    }

    @Test fun separatesPurchaseFromBalanceAndTime() {
        val lines = normalizeSms("برداشت: ۱۲٬۳۴۵ ریال\nمانده: ۹۰۰۰۰ ریال\n۱۴۰۵/۰۲/۰۱ ۱۲:۱۰").lines()
        assertEquals(listOf(SmsMovement(Direction.DEBIT, Rial(12345))), lines.mapNotNull(::parseMovementField))
    }

    @Test fun convertsTomanWithoutRounding() {
        assertEquals(SmsMovement(Direction.CREDIT, Rial(10205)),
            parseMovementField("واريز:١،٠٢٠٫٥\u00a0تومان"))
    }

    @Test fun rejectsMissingContextAndOtherFields() {
        listOf("رمز: 1234", "مانده: 100 ریال", "واریز: 100", "100 تومان",
            "برداشت: 1 ریال ناموفق", "برداشت: 1 ریال\nواریز: 2 ریال")
            .forEach { assertNull(it, parseMovementField(it)) }
    }

    @Test fun rejectsInvalidOrOverflowingAmounts() {
        listOf("1,20 ریال", "1.5 ریال", "0 تومان", "-1 ریال", "1 2 ریال",
            "922337203685477581 تومان", "9".repeat(200) + " ریال")
            .forEach { assertNull(it, parseMovementField("واریز: $it")) }
    }
}
