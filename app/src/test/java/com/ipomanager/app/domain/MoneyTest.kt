package com.ipomanager.app.domain

import com.ipomanager.app.domain.money.Money
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.math.BigDecimal

class MoneyTest {
    @Test
    fun indianGrouping() {
        assertEquals("14,986.00", Money.formatIndian(Money.of("14986")))
        assertEquals("12,34,567.50", Money.formatIndian(BigDecimal("1234567.5")))
        assertEquals("₹1,00,000.00", Money.formatIndian(BigDecimal("100000"), withSymbol = true))
        assertEquals("-2,50,000.00", Money.formatIndian(BigDecimal("-250000")))
        assertEquals("0.00", Money.formatIndian(BigDecimal.ZERO))
    }

    @Test
    fun roundingHalfUp() {
        assertEquals(BigDecimal("0.01"), Money.round2(BigDecimal("0.005")))
        assertEquals(BigDecimal("0.00"), Money.round2(BigDecimal("-0.004")))
        assertEquals(BigDecimal("2.50"), Money.round2(BigDecimal("2.499999")))
    }

    @Test
    fun percentageAndParsing() {
        assertEquals(BigDecimal("16.54"), Money.percentage(BigDecimal("1050"), BigDecimal("6350")))
        assertNull(Money.percentage(BigDecimal("1050"), BigDecimal.ZERO))
        assertEquals(BigDecimal("14986.00"), Money.parseOrNull("14,986"))
        assertNull(Money.parseOrNull(""))
        assertNull(Money.parseOrNull("abc"))
    }
}
