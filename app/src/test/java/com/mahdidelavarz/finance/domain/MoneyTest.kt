package com.mahdidelavarz.finance.domain

import com.mahdidelavarz.finance.domain.CurrencyUnit.RIAL
import com.mahdidelavarz.finance.domain.CurrencyUnit.TOMAN
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MoneyTest {
    @Test
    fun `switching units keeps the amount`() {
        val amount = parseAmount("500000", TOMAN)!!
        assertEquals(Rial(5_000_000), amount)
        assertEquals("۵٬۰۰۰٬۰۰۰", amount.format(RIAL))
        assertEquals("۵۰۰٬۰۰۰", amount.format(TOMAN))
    }

    @Test
    fun `uneven rials survive a round trip through toman`() {
        val amount = Rial(1_234_567)
        assertEquals("۱۲۳٬۴۵۶٫۷", amount.format(TOMAN))
        assertEquals(amount, parseAmount(amount.format(TOMAN), TOMAN))
    }

    @Test
    fun `formats small and negative amounts`() {
        assertEquals("۰", Rial.ZERO.format(TOMAN))
        assertEquals("۰٫۵", Rial(5).format(TOMAN))
        assertEquals("−۰٫۵", Rial(-5).format(TOMAN))
        assertEquals("−۱۰۰٬۰۰۰", Rial(-1_000_000).format(TOMAN))
        assertEquals("−۹٬۲۲۳٬۳۷۲٬۰۳۶٬۸۵۴٬۷۷۵٬۸۰۸", Rial(Long.MIN_VALUE).format(RIAL))
    }

    @Test
    fun `reads Persian, Arabic and Latin digits`() {
        for (text in listOf("۱٬۲۰۰", "١٬٢٠٠", "1,200", " 1200 ")) {
            assertEquals(text, Rial(12_000), parseAmount(text, TOMAN))
        }
    }

    @Test
    fun `rejects invalid input`() {
        for (text in listOf("", "abc", "-5", "1,5", "12,34", "1.", ".5", "123456.75", "1.2.3")) {
            assertNull(text, parseAmount(text, TOMAN))
        }
        assertNull(parseAmount("12.5", RIAL))
    }

    @Test
    fun `rejects amounts that overflow`() {
        assertEquals(Rial(Long.MAX_VALUE), parseAmount("9223372036854775807", RIAL))
        assertNull(parseAmount("9223372036854775808", RIAL))
        assertNull(parseAmount("9223372036854775807", TOMAN))
    }
}
