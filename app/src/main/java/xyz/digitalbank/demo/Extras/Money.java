package xyz.digitalbank.demo.Extras;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.NumberFormat;
import java.util.Locale;

/** Money parsing/formatting. API amounts are USD with at most 2 decimals. */
public final class Money {

    private static final int MAX_DECIMALS = 2;

    private Money() {
    }

    /** Formats a USD amount for display, e.g. "$1,933.72" / "-$5.00". Returns "" for null. */
    public static String format(BigDecimal amount) {
        if (amount == null) {
            return "";
        }
        return NumberFormat.getCurrencyInstance(Locale.US).format(amount);
    }

    /** True if the input is a number with at most 2 decimals (sign not checked). Use for as-you-type checks. */
    public static boolean isWellFormed(String input) {
        BigDecimal value = toBigDecimal(input);
        return value != null && value.stripTrailingZeros().scale() <= MAX_DECIMALS;
    }

    /** Returns a user-facing validation message, or null when the input is a valid positive amount. */
    public static String validateAmount(String input) {
        BigDecimal value = toBigDecimal(input);
        if (value == null) {
            return "Please enter a valid amount";
        }
        if (value.stripTrailingZeros().scale() > MAX_DECIMALS) {
            return "Amount can have at most 2 decimal places";
        }
        if (value.signum() <= 0) {
            return "Amount must be greater than zero";
        }
        return null;
    }

    /** Parses an amount already accepted by {@link #validateAmount(String)}; scale is normalised to 2. */
    public static BigDecimal parseAmount(String input) {
        BigDecimal value = toBigDecimal(input);
        if (value == null) {
            throw new NumberFormatException("Invalid amount");
        }
        return value.setScale(MAX_DECIMALS, RoundingMode.UNNECESSARY);
    }

    private static BigDecimal toBigDecimal(String input) {
        if (input == null) {
            return null;
        }
        String cleaned = input.trim().replace("$", "").replace(",", "");
        if (cleaned.isEmpty()) {
            return null;
        }
        try {
            return new BigDecimal(cleaned);
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
