package xyz.digitalbank.demo.ui.common

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import xyz.digitalbank.demo.data.model.Currency
import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale

/** A display currency from GET api/v1/currencies. [unitsPerUsd] converts USD → this currency. */
data class DisplayCurrency(
    val code: String,
    val symbol: String,
    val label: String,
    val flag: String?,
    val decimals: Int,
    val unitsPerUsd: BigDecimal,
) {
    /** Flag emoji for a 2-letter [flag] code ("eu" → 🇪🇺), or null. */
    val flagEmoji: String?
        get() {
            val letters = flag?.trim()?.uppercase(Locale.ROOT) ?: return null
            if (letters.length != 2 || !letters.all { it in 'A'..'Z' }) return null
            return letters.map { String(Character.toChars(0x1F1E6 + (it - 'A'))) }.joinToString("")
        }

    companion object {
        val USD = DisplayCurrency("USD", "$", "US Dollar", "us", 2, BigDecimal.ONE)

        /** Null when the API item is unusable (no code or a non-positive rate). */
        fun from(api: Currency): DisplayCurrency? {
            val code = api.code?.trim()?.uppercase(Locale.ROOT)
            val rate = api.unitsPerUsd
            if (code.isNullOrEmpty() || rate == null || rate.signum() <= 0) return null
            return DisplayCurrency(
                code = code,
                symbol = api.symbol?.takeIf { it.isNotBlank() } ?: code,
                label = api.label ?: code,
                flag = api.flag,
                decimals = (api.decimals ?: 2).coerceIn(0, 4),
                unitsPerUsd = rate,
            )
        }
    }
}

/**
 * Money in the user's display currency. API amounts are always USD: format them with [format]; convert user input
 * (typed in the display currency) back to USD with [parseInput] / [toUsd] before sending (rounded to cents).
 *
 * Rates and the selected currency are cached in memory; load them with `MoneyFormat.refresh(repository)`
 * (done by the app shell after sign-in and by Settings). Until then everything is USD.
 */
object MoneyFormat {

    private const val USD_SCALE = 2

    private val selected = MutableStateFlow(DisplayCurrency.USD)

    @Volatile
    private var rates: Map<String, DisplayCurrency> = mapOf(DisplayCurrency.USD.code to DisplayCurrency.USD)

    /** Emits whenever the display currency changes (re-render amounts). */
    val currency: StateFlow<DisplayCurrency> = selected.asStateFlow()

    @JvmStatic
    val current: DisplayCurrency get() = selected.value

    /** Currencies available for the picker (USD first if the server didn't send any). */
    val available: List<DisplayCurrency> get() = rates.values.toList()

    /** True once rates were loaded from the server. */
    @Volatile
    var isLoaded: Boolean = false
        private set

    /** Replaces the cached rates; keeps the selected code if it still exists. */
    fun setRates(currencies: List<Currency>) {
        val parsed = currencies.mapNotNull { DisplayCurrency.from(it) }
        if (parsed.isEmpty()) return
        rates = LinkedHashMap<String, DisplayCurrency>().apply { parsed.forEach { put(it.code, it) } }
        isLoaded = true
        selected.value = rates[selected.value.code] ?: rates[DisplayCurrency.USD.code] ?: parsed.first()
    }

    /** Selects [code] if its rate is known; returns false otherwise (selection unchanged). */
    fun select(code: String?): Boolean {
        val currency = code?.trim()?.uppercase(Locale.ROOT)?.let { rates[it] } ?: return false
        selected.value = currency
        return true
    }

    /** Back to USD and no cached rates (sign-out). */
    fun reset() {
        rates = mapOf(DisplayCurrency.USD.code to DisplayCurrency.USD)
        isLoaded = false
        selected.value = DisplayCurrency.USD
    }

    /** USD → display currency, rounded half-up to the currency's decimals. */
    @JvmStatic
    @JvmOverloads
    fun toDisplay(usd: BigDecimal, currency: DisplayCurrency = current): BigDecimal =
        usd.multiply(currency.unitsPerUsd).setScale(currency.decimals, RoundingMode.HALF_UP)

    /** Display currency → USD, rounded half-up to cents (what the API expects). */
    @JvmStatic
    @JvmOverloads
    fun toUsd(amount: BigDecimal, currency: DisplayCurrency = current): BigDecimal =
        amount.divide(currency.unitsPerUsd, MathContext.DECIMAL128).setScale(USD_SCALE, RoundingMode.HALF_UP)

    /** Formats a USD API amount in the display currency, e.g. "€1,234.50" / "-€5.00". "" for null. */
    @JvmStatic
    @JvmOverloads
    fun format(usd: BigDecimal?, currency: DisplayCurrency = current): String =
        if (usd == null) "" else formatDisplayAmount(toDisplay(usd, currency), currency)

    /** Like [format] with an explicit "+" for positive amounts (credits). */
    @JvmStatic
    @JvmOverloads
    fun formatSigned(usd: BigDecimal?, currency: DisplayCurrency = current): String {
        if (usd == null) return ""
        val text = format(usd, currency)
        return if (toDisplay(usd, currency).signum() > 0) "+$text" else text
    }

    /** Formats an amount that is already in [currency] (e.g. an input preview). */
    @JvmStatic
    @JvmOverloads
    fun formatDisplayAmount(amount: BigDecimal, currency: DisplayCurrency = current): String {
        val pattern = if (currency.decimals > 0) "#,##0." + "0".repeat(currency.decimals) else "#,##0"
        val number = DecimalFormat(pattern, DecimalFormatSymbols(Locale.US)).apply {
            roundingMode = RoundingMode.HALF_UP
        }.format(amount.abs())
        val symbol = currency.symbol
        val body = if (symbol.length > 1 && symbol.all { it.isLetter() }) "$symbol $number" else symbol + number
        return if (amount.signum() < 0) "-$body" else body
    }

    /**
     * Validates text typed in the display currency. Returns a user-facing message, or null when valid
     * (positive, at most `decimals` places, and at least one US cent after conversion).
     */
    @JvmStatic
    @JvmOverloads
    fun validateInput(text: String?, currency: DisplayCurrency = current): String? {
        val value = parseNumber(text, currency) ?: return "Please enter a valid amount"
        if (value.stripTrailingZeros().scale() > currency.decimals) {
            return if (currency.decimals == 0) {
                "${currency.code} amounts can't have decimals"
            } else {
                "Amount can have at most ${currency.decimals} decimal places"
            }
        }
        if (value.signum() <= 0) return "Amount must be greater than zero"
        if (toUsd(value, currency).signum() <= 0) return "Amount is too small"
        return null
    }

    /** Parses display-currency input and converts it to USD (2 decimals); null if [validateInput] fails. */
    @JvmStatic
    @JvmOverloads
    fun parseInput(text: String?, currency: DisplayCurrency = current): BigDecimal? {
        if (validateInput(text, currency) != null) return null
        return toUsd(parseNumber(text, currency)!!, currency)
    }

    /** USD amount → plain number for prefilling an input in the display currency (e.g. "1234.5"). */
    @JvmStatic
    @JvmOverloads
    fun toInputText(usd: BigDecimal, currency: DisplayCurrency = current): String =
        toDisplay(usd, currency).stripTrailingZeros().let { if (it.scale() < 0) it.setScale(0) else it }.toPlainString()

    private fun parseNumber(text: String?, currency: DisplayCurrency): BigDecimal? {
        var cleaned = text?.trim() ?: return null
        cleaned = cleaned.replace(currency.symbol, "").replace(currency.code, "").replace(",", "").replace(" ", "")
        if (cleaned.isEmpty()) return null
        return try {
            BigDecimal(cleaned)
        } catch (e: NumberFormatException) {
            null
        }
    }
}
