package ir.finosha.domain.sms

import ir.finosha.domain.Rial
import org.junit.Assert.*
import org.junit.Test

class MehrIranTest {
    private val id = "000000000000005678"
    private val debit = "$id\n12,345-\n1404/8/4-7:09\nمانده:0"
    private val group = "پرداخت گروهی\nحساب:$id\nمبلغ:۹۹٬۰۰۰\nمانده:۱۰۰٬۰۰۰\nزمان:11:40-1404/8/2"

    @Test fun debitKeepsOnlyAccountHintAndSeparatesZeroBalance() {
        assertEquals(MehrCandidate("5678", SmsMovement(Direction.DEBIT, Rial(12345)),
            Rial.ZERO, "1404/08/04", "07:09", false), parseMehrIran(debit))
    }

    @Test fun creditSupportsArabicDigitsAndCrLf() {
        val credit = "$id\r\n٢٥٠+\r\n1404/10/12-15:20\r\nمانده: 1,250"
        assertEquals(SmsMovement(Direction.CREDIT, Rial(250)), parseMehrIran(credit)?.movement)
    }

    @Test fun groupPaymentIsCreditWithoutSalaryClassification() {
        val expected = MehrCandidate("5678", SmsMovement(Direction.CREDIT, Rial(99000)),
            Rial(100000), "1404/08/02", "11:40", true)
        assertEquals(expected, parseMehrIran(group))
        assertEquals(expected, parseMehrIran(group.replace("11:40-1404/8/2", "1404/8/2-11:40")))
    }

    @Test fun purchaseChallengeDoesNotCreateAnotherMovement() {
        val challenge = "خرید\nفروشگاه نمونه\n12,345 ریال\nرمز [حذف]\n@example.invalid #[حذف]\nاعتبار 07:11:00"
        assertEquals(1, listOf(challenge, debit).mapNotNull(::parseMehrIran).size)
        assertNull(parseMehrIran(challenge))
        assertNull(parseMehrIran(challenge + "\n" + debit))
    }

    @Test fun rejectsUncertainOrMalformedMessages() {
        listOf("ناموفق\n$debit", "$debit\nتبلیغ", debit.replace(id, "123"),
            debit.replace("12,345-", "500"), debit.replace("12,345-", "0+"),
            debit.replace("12,345-", "12,34-"), debit.replace("12,345-", "9223372036854775808+"),
            debit.replace("مانده", "مبلغ"), debit.replace("7:09", "24:00"),
            debit.replace("/8/4", "/8/31"), group.replace("پرداخت گروهی", "خرید"),
            group.replace("حساب", "کارت"), group.replace("۹۹٬۰۰۰", "-100"))
            .forEach { assertNull(parseMehrIran(it)) }
    }
}
