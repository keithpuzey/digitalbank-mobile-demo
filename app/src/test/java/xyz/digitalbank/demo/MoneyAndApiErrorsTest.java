package xyz.digitalbank.demo;

import static org.testng.Assert.assertEquals;
import static org.testng.Assert.assertNotNull;
import static org.testng.Assert.assertNull;
import static org.testng.Assert.assertTrue;
import static org.testng.Assert.assertFalse;

import java.math.BigDecimal;

import org.testng.annotations.Test;

import xyz.digitalbank.demo.Extras.Money;
import xyz.digitalbank.demo.Services.ApiErrors;

public class MoneyAndApiErrorsTest {

    @Test
    public void validateAmountRejectsNonPositiveAndTooManyDecimals() {
        assertNull(Money.validateAmount("25.50"));
        assertNull(Money.validateAmount("25.500"));
        assertNotNull(Money.validateAmount("0"));
        assertNotNull(Money.validateAmount("-1"));
        assertNotNull(Money.validateAmount("1.234"));
        assertNotNull(Money.validateAmount("abc"));
        assertNotNull(Money.validateAmount(""));
        assertTrue(Money.isWellFormed("0"));
        assertFalse(Money.isWellFormed("1.234"));
        assertEquals(Money.parseAmount("25.5"), new BigDecimal("25.50"));
    }

    @Test
    public void formatUsesUsCurrency() {
        assertEquals(Money.format(new BigDecimal("1933.72")), "$1,933.72");
        assertEquals(Money.format(null), "");
    }

    @Test
    public void errorMessageFromObjectOrArray() {
        assertEquals(ApiErrors.fromBody("{\"status\":400,\"error\":\"Bad Request\",\"message\":\"Invalid credentials\"}"),
                "Invalid credentials");
        assertEquals(ApiErrors.fromBody("[\"Password format\",\"SSN format\"]"), "Password format\nSSN format");
        assertNull(ApiErrors.fromBody("<html>oops</html>"));
        assertNull(ApiErrors.fromBody("{\"status\":500}"));
    }
}
