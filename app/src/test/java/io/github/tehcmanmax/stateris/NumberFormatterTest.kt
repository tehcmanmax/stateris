package io.github.tehcmanmax.stateris

import io.github.tehcmanmax.stateris.domain.engine.NumberFormatter
import io.github.tehcmanmax.stateris.domain.model.DisplayCurrency
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigDecimal

class NumberFormatterTest {

    @Test
    fun `non-finite doubles never render as NaN or Infinity`() {
        val badValues = listOf(Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY)
        for (bad in badValues) {
            val money = NumberFormatter.formatMoney(bad, DisplayCurrency.USD, 1.0)
            assertEquals("$0.00", money)
            assertFalse(money.contains("NaN"))
            assertFalse(money.contains("Infinity"))

            val moneyBadRate = NumberFormatter.formatMoney(100.0, DisplayCurrency.EUR, bad)
            assertEquals("€0.00", moneyBadRate)

            val moneyBdBadRate = NumberFormatter.formatMoney(BigDecimal("100.00"), DisplayCurrency.EUR, bad)
            assertEquals("€0.00", moneyBdBadRate)

            val price = NumberFormatter.formatPrice(bad, DisplayCurrency.USD, 1.0)
            assertEquals("$0.00", price)

            val priceBadRate = NumberFormatter.formatPrice(100.0, DisplayCurrency.USD, bad)
            assertEquals("$0.00", priceBadRate)

            val pct = NumberFormatter.formatPercent(bad)
            assertEquals("0.00%", pct)

            val compact = NumberFormatter.formatCompactNumber(bad)
            assertEquals("—", compact)

            assertEquals(0.0, NumberFormatter.safeDouble(bad), 0.0)
        }
    }

    @Test
    fun `formatMoney BigDecimal preserves FX precision without intermediate Double drift`() {
        val exact = BigDecimal("12345678901234.56")
        val formattedUsd = NumberFormatter.formatMoney(exact, DisplayCurrency.USD, 1.0)
        assertEquals("$12,345,678,901,234.56", formattedUsd)

        val eurFormatted = NumberFormatter.formatMoney(BigDecimal("100.00"), DisplayCurrency.EUR, 0.92)
        assertEquals("€92.00", eurFormatted)

        val negativePlus = NumberFormatter.formatMoney(BigDecimal("-25.50"), DisplayCurrency.USD, 1.0, showPlus = true)
        assertEquals("-$25.50", negativePlus)

        val positivePlus = NumberFormatter.formatMoney(BigDecimal("25.50"), DisplayCurrency.USD, 1.0, showPlus = true)
        assertEquals("+$25.50", positivePlus)

        val discreet = NumberFormatter.formatMoney(BigDecimal("999.99"), DisplayCurrency.USD, Double.NaN, discreet = true)
        assertEquals("•••••", discreet)
    }

    @Test
    fun `allocatePercentagesHamilton sums cleanly to 100 across equal and uneven splits`() {
        val thirds = NumberFormatter.allocatePercentagesHamilton(
            listOf(BigDecimal("100"), BigDecimal("100"), BigDecimal("100")),
            decimals = 2
        )
        assertEquals(listOf(33.34, 33.33, 33.33), thirds)
        assertEquals(100.0, thirds.sum(), 1e-9)

        val sevenths = NumberFormatter.allocatePercentagesHamilton(
            listOf(
                BigDecimal("1"), BigDecimal("2"), BigDecimal("3"),
                BigDecimal("4"), BigDecimal("5"), BigDecimal("6"), BigDecimal("7")
            ),
            decimals = 2
        )
        assertEquals(7, sevenths.size)
        assertEquals(100.0, sevenths.sum(), 1e-9)
        assertTrue(sevenths.all { it > 0.0 })

        val withZero = NumberFormatter.allocatePercentagesHamilton(
            listOf(BigDecimal("10"), BigDecimal.ZERO, BigDecimal("20")),
            decimals = 2
        )
        assertEquals(0.0, withZero[1], 0.0)
        assertEquals(100.0, withZero.sum(), 1e-9)

        val allZero = NumberFormatter.allocatePercentagesHamilton(listOf(BigDecimal.ZERO, BigDecimal("-5")))
        assertEquals(listOf(0.0, 0.0), allZero)

        assertTrue(NumberFormatter.allocatePercentagesHamilton(emptyList()).isEmpty())
    }

    @Test
    fun `safeBigDecimal normalizes European and US decimal separators`() {
        assertEquals(0, NumberFormatter.safeBigDecimal("1.234,56").compareTo(BigDecimal("1234.56")))
        assertEquals(0, NumberFormatter.safeBigDecimal("1,234.56").compareTo(BigDecimal("1234.56")))
        assertEquals(0, NumberFormatter.safeBigDecimal("1,5").compareTo(BigDecimal("1.5")))
        assertEquals(0, NumberFormatter.safeBigDecimal("0,25").compareTo(BigDecimal("0.25")))
        assertEquals(0, NumberFormatter.safeBigDecimal("0,001").compareTo(BigDecimal("0.001")))
        assertEquals(0, NumberFormatter.safeBigDecimal("-0,001").compareTo(BigDecimal("-0.001")))
        assertEquals(0, NumberFormatter.safeBigDecimal(",500").compareTo(BigDecimal("0.5")))
        assertEquals(0, NumberFormatter.safeBigDecimal("1,000").compareTo(BigDecimal("1000")))
        assertEquals(0, NumberFormatter.safeBigDecimal("1,000,000").compareTo(BigDecimal("1000000")))
        assertEquals(0, NumberFormatter.safeBigDecimal("1,2345").compareTo(BigDecimal("1.2345")))
        assertEquals(0, NumberFormatter.safeBigDecimal("invalid").compareTo(BigDecimal.ZERO))
    }

    @Test
    fun `formatting prevents negative zero and plus zero`() {
        assertEquals("0.00%", NumberFormatter.formatPercent(-0.001))
        assertEquals("0.00%", NumberFormatter.formatPercent(0.001, showPlus = true))
        assertEquals("0.00%", NumberFormatter.formatPercent(-0.0))

        assertEquals("$0.000000", NumberFormatter.formatMoney(BigDecimal("-0.000000001"), DisplayCurrency.USD, 1.0))
        assertEquals("$0.000000", NumberFormatter.formatMoney(BigDecimal("0.000000001"), DisplayCurrency.USD, 1.0, showPlus = true))
        assertEquals("₿0", NumberFormatter.formatMoney(BigDecimal("-0.000000001"), DisplayCurrency.BTC, 1.0))

        assertEquals("0", NumberFormatter.formatQuantity(BigDecimal("-0.000000001")))

        assertEquals("0", NumberFormatter.formatCompactNumber(-0.001))
        assertEquals("0", NumberFormatter.formatCompactNumber(-0.0049))
        assertEquals("0", NumberFormatter.formatCompactNumber(0.001))
    }

    @Test
    fun `formatPrice preserves significant digits for tiny non-zero prices`() {
        val tinyFiat = NumberFormatter.formatPrice(1.23e-12, DisplayCurrency.USD, 1.0)
        assertTrue("Expected tiny fiat price to preserve digits, got $tinyFiat", tinyFiat.contains("123"))
        assertFalse(tinyFiat.endsWith("$0"))

        val tinyCrypto = NumberFormatter.formatPrice(5e-9, DisplayCurrency.BTC, 1.0)
        assertTrue("Expected tiny crypto price to preserve digits, got $tinyCrypto", tinyCrypto.contains("5"))
        assertFalse(tinyCrypto.endsWith("₿0"))
    }
}
