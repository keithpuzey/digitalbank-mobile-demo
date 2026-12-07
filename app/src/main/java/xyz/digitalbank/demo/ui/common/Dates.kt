package xyz.digitalbank.demo.ui.common

import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException
import java.util.Locale

/** Parsing/formatting for API dates (YYYY-MM-DD), months (YYYY-MM) and ISO-8601 timestamps. */
object Dates {

    private val DATE = DateTimeFormatter.ofPattern("MMM d, yyyy", Locale.US)
    private val DATE_SHORT = DateTimeFormatter.ofPattern("MMM d", Locale.US)
    private val MONTH = DateTimeFormatter.ofPattern("MMM yyyy", Locale.US)
    private val MONTH_LONG = DateTimeFormatter.ofPattern("MMMM yyyy", Locale.US)
    private val TIME = DateTimeFormatter.ofPattern("h:mm a", Locale.US)

    /** "2026-12-07" or a timestamp → LocalDate (in the device zone for timestamps); null if unparseable. */
    @JvmStatic
    fun parseDate(value: String?): LocalDate? {
        val text = value?.trim().orEmpty()
        if (text.isEmpty()) return null
        if (text.length == 10) {
            try {
                return LocalDate.parse(text)
            } catch (ignored: DateTimeParseException) {
            }
        }
        return parseInstant(text)?.atZone(ZoneId.systemDefault())?.toLocalDate()
            ?: runCatching { LocalDate.parse(text.take(10)) }.getOrNull()
    }

    /** ISO-8601 timestamp with offset ("…+00:00", "…Z") or without (treated as UTC). */
    @JvmStatic
    fun parseInstant(value: String?): Instant? {
        val text = value?.trim().orEmpty()
        if (text.isEmpty()) return null
        return try {
            OffsetDateTime.parse(text).toInstant()
        } catch (e: DateTimeParseException) {
            try {
                LocalDateTime.parse(text).atZone(ZoneId.of("UTC")).toInstant()
            } catch (e2: DateTimeParseException) {
                null
            }
        }
    }

    /** "Dec 7, 2026" (falls back to the raw value). */
    @JvmStatic
    fun formatDate(value: String?): String = parseDate(value)?.format(DATE) ?: value.orEmpty()

    /** "Dec 7" in the current year, otherwise "Dec 7, 2026". */
    @JvmStatic
    fun formatShortDate(value: String?, today: LocalDate = LocalDate.now()): String {
        val date = parseDate(value) ?: return value.orEmpty()
        return if (date.year == today.year) date.format(DATE_SHORT) else date.format(DATE)
    }

    /** "2026-12" → "Dec 2026" ([long] = "December 2026"). */
    @JvmStatic
    @JvmOverloads
    fun formatMonth(value: String?, long: Boolean = false): String = try {
        YearMonth.parse(value?.trim().orEmpty()).format(if (long) MONTH_LONG else MONTH)
    } catch (e: DateTimeParseException) {
        value.orEmpty()
    }

    /** LocalDate → API format "2026-12-07". */
    @JvmStatic
    fun toApi(date: LocalDate): String = date.toString()

    /** "Just now", "5m ago", "3h ago", "Yesterday", "Dec 7" / "Dec 7, 2025". */
    @JvmStatic
    @JvmOverloads
    fun relative(timestamp: String?, now: Instant = Instant.now(), zone: ZoneId = ZoneId.systemDefault()): String {
        val instant = parseInstant(timestamp) ?: return formatShortDate(timestamp)
        val elapsed = Duration.between(instant, now)
        return when {
            elapsed.isNegative || elapsed.toMinutes() < 1 -> "Just now"
            elapsed.toMinutes() < 60 -> "${elapsed.toMinutes()}m ago"
            elapsed.toHours() < 24 && instant.atZone(zone).toLocalDate() == now.atZone(zone).toLocalDate() ->
                "${elapsed.toHours()}h ago"
            instant.atZone(zone).toLocalDate() == now.atZone(zone).toLocalDate().minusDays(1) ->
                "Yesterday " + instant.atZone(zone).format(TIME)
            else -> {
                val date = instant.atZone(zone).toLocalDate()
                if (date.year == now.atZone(zone).year) date.format(DATE_SHORT) else date.format(DATE)
            }
        }
    }
}
