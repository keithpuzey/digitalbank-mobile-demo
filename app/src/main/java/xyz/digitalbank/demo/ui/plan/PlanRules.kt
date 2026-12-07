package xyz.digitalbank.demo.ui.plan

import androidx.annotation.DrawableRes
import xyz.digitalbank.demo.R
import xyz.digitalbank.demo.data.model.Account
import xyz.digitalbank.demo.data.model.Budget
import xyz.digitalbank.demo.data.model.BudgetCategory
import xyz.digitalbank.demo.data.model.Goal
import xyz.digitalbank.demo.data.model.RecurringCharge
import xyz.digitalbank.demo.ui.common.Tone
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException
import java.time.temporal.ChronoUnit
import java.util.Locale

/** Goal category icon (backend Font Awesome name, e.g. "plane") → app drawable. Unknown names fall back to a flag. */
enum class GoalIcon(@DrawableRes val drawable: Int) {
    TRAVEL(R.drawable.plan_ic_flight),
    HOME(R.drawable.plan_ic_home),
    CAR(R.drawable.plan_ic_car),
    EDUCATION(R.drawable.plan_ic_school),
    GIFT(R.drawable.plan_ic_gift),
    FAMILY(R.drawable.plan_ic_favorite),
    EMERGENCY(R.drawable.plan_ic_shield),
    GENERIC(R.drawable.ic_flag);

    companion object {
        fun of(name: String?): GoalIcon = when (name?.trim()?.lowercase(Locale.ROOT)) {
            "plane", "travel", "flight", "suitcase" -> TRAVEL
            "home", "house", "building" -> HOME
            "car", "automobile", "motorcycle" -> CAR
            "graduation-cap", "education", "school", "book" -> EDUCATION
            "gift", "gifts" -> GIFT
            "heart", "wedding", "family", "child" -> FAMILY
            "shield", "emergency", "umbrella", "medkit" -> EMERGENCY
            else -> GENERIC
        }
    }
}

enum class GoalStatus { ACTIVE, COMPLETED, OVERDUE }

enum class FieldError { REQUIRED, TOO_LONG, BAD_FORMAT, NOT_IN_FUTURE, TOO_LARGE, ORDER, RANGE_TOO_LONG }

enum class PriceTrend { UP, DOWN, NONE }

enum class RecurringStatus { PRICE_INCREASED, ACTIVE, STOPPED }

/** Pure presentation rules for the Plan screens (unit-tested; no Android dependencies besides resource ids). */
object PlanRules {

    const val GOAL_NAME_MAX = 40
    const val STATEMENT_MAX_DAYS = 366L

    private val DATE = DateTimeFormatter.ISO_LOCAL_DATE

    /** API percent (may be null, negative or above 100) → progress bar value 0..100. */
    fun progress(percent: BigDecimal?): Int =
        (percent ?: BigDecimal.ZERO).setScale(0, RoundingMode.DOWN).toInt().coerceIn(0, 100)

    /** Percent computed from amounts when the API didn't send one. */
    fun percentOf(part: BigDecimal?, whole: BigDecimal?): BigDecimal {
        if (part == null || whole == null || whole.signum() <= 0) return BigDecimal.ZERO
        return part.multiply(BigDecimal(100)).divide(whole, 2, RoundingMode.HALF_UP)
    }

    fun goalStatus(goal: Goal): GoalStatus = when {
        goal.status.equals("COMPLETED", ignoreCase = true) -> GoalStatus.COMPLETED
        goal.overdue == true -> GoalStatus.OVERDUE
        else -> GoalStatus.ACTIVE
    }

    fun goalTone(status: GoalStatus): Tone = when (status) {
        GoalStatus.COMPLETED -> Tone.SUCCESS
        GoalStatus.OVERDUE -> Tone.DANGER
        GoalStatus.ACTIVE -> Tone.PRIMARY
    }

    /** Budget status OK/WARNING/OVER → tone (unknown → neutral). */
    fun budgetTone(status: String?): Tone = when (status?.uppercase(Locale.ROOT)) {
        "OK" -> Tone.SUCCESS
        "WARNING" -> Tone.WARNING
        "OVER" -> Tone.DANGER
        else -> Tone.NEUTRAL
    }

    fun isOver(budget: Budget): Boolean =
        budget.status.equals("OVER", ignoreCase = true) || (budget.overBy?.signum() ?: 0) > 0

    fun validateGoalName(name: String?): FieldError? {
        val trimmed = name?.trim().orEmpty()
        return when {
            trimmed.isEmpty() -> FieldError.REQUIRED
            trimmed.length > GOAL_NAME_MAX -> FieldError.TOO_LONG
            else -> null
        }
    }

    /** Parses "YYYY-MM-DD"; null for blank or invalid text. */
    fun parseDate(text: String?): LocalDate? {
        val value = text?.trim().orEmpty()
        if (value.isEmpty()) return null
        return try {
            LocalDate.parse(value, DATE)
        } catch (e: DateTimeParseException) {
            null
        }
    }

    /** Optional goal target date: blank is fine, otherwise a valid date after [today]. */
    fun validateTargetDate(text: String?, today: LocalDate = LocalDate.now()): FieldError? {
        if (text.isNullOrBlank()) return null
        val date = parseDate(text) ?: return FieldError.BAD_FORMAT
        return if (date.isAfter(today)) null else FieldError.NOT_IN_FUTURE
    }

    /** Withdraw amount (USD) must not exceed what's saved. */
    fun validateWithdraw(amountUsd: BigDecimal, savedUsd: BigDecimal?): FieldError? =
        if (amountUsd > (savedUsd ?: BigDecimal.ZERO)) FieldError.TOO_LARGE else null

    /** Statement custom range: both dates, from ≤ to, at most 366 days (inclusive) – mirrors the backend rules. */
    fun validateRange(from: LocalDate?, to: LocalDate?): FieldError? = when {
        from == null || to == null -> FieldError.REQUIRED
        from.isAfter(to) -> FieldError.ORDER
        ChronoUnit.DAYS.between(from, to) + 1 > STATEMENT_MAX_DAYS -> FieldError.RANGE_TOO_LONG
        else -> null
    }

    fun priceTrend(charge: RecurringCharge): PriceTrend {
        val change = charge.priceChange?.signum() ?: 0
        return when {
            change > 0 || (change == 0 && charge.priceIncreased == true) -> PriceTrend.UP
            change < 0 -> PriceTrend.DOWN
            else -> PriceTrend.NONE
        }
    }

    fun recurringStatus(charge: RecurringCharge): RecurringStatus = when {
        charge.active != true -> RecurringStatus.STOPPED
        charge.priceIncreased == true -> RecurringStatus.PRICE_INCREASED
        else -> RecurringStatus.ACTIVE
    }

    fun recurringTone(status: RecurringStatus): Tone = when (status) {
        RecurringStatus.PRICE_INCREASED -> Tone.DANGER
        RecurringStatus.ACTIVE -> Tone.INFO
        RecurringStatus.STOPPED -> Tone.NEUTRAL
    }

    /** Categories that can still get a budget: not already budgeted, and never income (INC). */
    fun availableBudgetCategories(all: List<BudgetCategory>, budgets: List<Budget>): List<BudgetCategory> {
        val used = budgets.mapNotNull { it.categoryCode?.uppercase(Locale.ROOT) }.toSet()
        return all.filter { category ->
            val code = category.code?.uppercase(Locale.ROOT) ?: return@filter false
            code != "INC" && code !in used
        }
    }

    /** "2026-07" → "Jul" (falls back to the first word of [label]). */
    fun shortMonth(month: String?, label: String? = null): String = try {
        YearMonth.parse(month?.trim().orEmpty()).format(DateTimeFormatter.ofPattern("MMM", Locale.US))
    } catch (e: DateTimeParseException) {
        label?.substringBefore(' ').orEmpty()
    }

    fun accountsOf(accounts: List<Account>, category: String): List<Account> =
        accounts.filter { it.category.equals(category, ignoreCase = true) }

    /** "…0004" for an account number. */
    fun maskedNumber(accountNumber: String?): String {
        val digits = accountNumber?.trim().orEmpty()
        return if (digits.length <= 4) digits else "…" + digits.takeLast(4)
    }

    /** File name for a statement CSV, e.g. "statement-XXXX0004-2026-11.csv". */
    fun csvFileName(maskedAccount: String?, from: String?, to: String?): String {
        val period = if (from != null && to != null && from.length >= 7 && to.length >= 7 &&
            from.endsWith("-01") && from.take(7) == to.take(7)
        ) from.take(7) else listOfNotNull(from, to).joinToString("_")
        val raw = listOf("statement", maskedAccount.orEmpty(), period).filter { it.isNotBlank() }.joinToString("-")
        return raw.replace(Regex("[^A-Za-z0-9._-]"), "_") + ".csv"
    }
}
