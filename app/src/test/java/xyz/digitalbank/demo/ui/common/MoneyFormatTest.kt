package xyz.digitalbank.demo.ui.common

import org.testng.Assert.assertEquals
import org.testng.Assert.assertFalse
import org.testng.Assert.assertNotNull
import org.testng.Assert.assertNull
import org.testng.Assert.assertTrue
import org.testng.annotations.AfterMethod
import org.testng.annotations.Test
import xyz.digitalbank.demo.data.model.Currency
import java.math.BigDecimal

class MoneyFormatTest {

    private val eur = DisplayCurrency("EUR", "€", "Euro", "eu", 2, BigDecimal("0.92"))
    private val jpy = DisplayCurrency("JPY", "¥", "Japanese Yen", "jp", 0, BigDecimal("151.37"))
    private val chf = DisplayCurrency("CHF", "CHF", "Swiss Franc", "ch", 2, BigDecimal("0.88"))
    private val idr = DisplayCurrency("IDR", "Rp", "Rupiah", "id", 0, BigDecimal("15000"))

    @AfterMethod
    fun reset() = MoneyFormat.reset()

    @Test
    fun formatsUsdAmountsInTheDisplayCurrency() {
        assertEquals(MoneyFormat.format(BigDecimal("1933.72"), DisplayCurrency.USD), "$1,933.72")
        assertEquals(MoneyFormat.format(BigDecimal("1234.50"), eur), "€1,135.74")
        assertEquals(MoneyFormat.format(BigDecimal("-5"), eur), "-€4.60")
        assertEquals(MoneyFormat.format(BigDecimal("10.00"), jpy), "¥1,514")
        assertEquals(MoneyFormat.format(BigDecimal("10"), chf), "CHF 8.80")
        assertEquals(MoneyFormat.format(null, eur), "")
        assertEquals(MoneyFormat.formatSigned(BigDecimal("25"), eur), "+€23.00")
        assertEquals(MoneyFormat.formatSigned(BigDecimal("-25"), eur), "-€23.00")
    }

    @Test
    fun convertsDisplayInputBackToUsdRoundedToCents() {
        assertEquals(MoneyFormat.toUsd(BigDecimal("92.00"), eur), BigDecimal("100.00"))
        assertEquals(MoneyFormat.toUsd(BigDecimal("1"), eur), BigDecimal("1.09"))
        assertEquals(MoneyFormat.toUsd(BigDecimal("1000"), jpy), BigDecimal("6.61"))
        assertEquals(MoneyFormat.parseInput("€1,000.50", eur), BigDecimal("1087.50"))
        assertEquals(MoneyFormat.parseInput("25.5", DisplayCurrency.USD), BigDecimal("25.50"))
        assertEquals(MoneyFormat.toInputText(BigDecimal("100.00"), eur), "92")
    }

    @Test
    fun validatesInputForTheCurrencyDecimals() {
        assertNull(MoneyFormat.validateInput("10.25", eur))
        assertNotNull(MoneyFormat.validateInput("10.255", eur))
        assertNotNull(MoneyFormat.validateInput("10.5", jpy))
        assertNull(MoneyFormat.validateInput("1", jpy))
        assertNotNull(MoneyFormat.validateInput("0", eur))
        assertNotNull(MoneyFormat.validateInput("-3", eur))
        assertNotNull(MoneyFormat.validateInput("abc", eur))
        assertNotNull(MoneyFormat.validateInput("", eur))
        // 1 IDR is less than half a US cent.
        assertEquals(MoneyFormat.validateInput("1", idr), "Amount is too small")
        assertNull(MoneyFormat.parseInput("1", idr))
    }

    @Test
    fun selectsCachedRatesAndFallsBackToUsd() {
        assertEquals(MoneyFormat.current, DisplayCurrency.USD)
        assertFalse(MoneyFormat.select("EUR"))

        MoneyFormat.setRates(
            listOf(
                Currency("USD", "$", "US Dollar", "us", 2, BigDecimal.ONE),
                Currency("EUR", "€", "Euro", "eu", 2, BigDecimal("0.92")),
                Currency("BAD", "?", "Broken", null, 2, null),
            ),
        )
        assertTrue(MoneyFormat.isLoaded)
        assertEquals(MoneyFormat.available.map { it.code }, listOf("USD", "EUR"))
        assertTrue(MoneyFormat.select("eur"))
        assertEquals(MoneyFormat.currency.value.code, "EUR")
        assertEquals(MoneyFormat.format(BigDecimal("100")), "€92.00")
        assertFalse(MoneyFormat.select("XYZ"))
        assertEquals(MoneyFormat.current.code, "EUR")

        MoneyFormat.reset()
        assertEquals(MoneyFormat.format(BigDecimal("100")), "$100.00")
    }

    @Test
    fun flagEmojiFromTwoLetterCode() {
        assertEquals(eur.flagEmoji, "\uD83C\uDDEA\uD83C\uDDFA")
        assertNull(DisplayCurrency("XAU", "XAU", "Gold", "gold", 2, BigDecimal.ONE).flagEmoji)
    }
}
