package xyz.digitalbank.demo.ui.plan

import org.testng.Assert.assertEquals
import org.testng.Assert.assertFalse
import org.testng.Assert.assertNull
import org.testng.Assert.assertTrue
import org.testng.annotations.Test
import xyz.digitalbank.demo.data.model.Budget
import xyz.digitalbank.demo.data.model.BudgetCategory
import xyz.digitalbank.demo.data.model.Goal
import xyz.digitalbank.demo.data.model.RecurringCharge
import xyz.digitalbank.demo.ui.common.Tone
import java.math.BigDecimal
import java.time.LocalDate

class PlanRulesTest {

    @Test
    fun mapsBackendGoalIconsAndFallsBackToGeneric() {
        assertEquals(GoalIcon.of("plane"), GoalIcon.TRAVEL)
        assertEquals(GoalIcon.of("graduation-cap"), GoalIcon.EDUCATION)
        assertEquals(GoalIcon.of(" Shield "), GoalIcon.EMERGENCY)
        assertEquals(GoalIcon.of("heart"), GoalIcon.FAMILY)
        assertEquals(GoalIcon.of("rocket"), GoalIcon.GENERIC)
        assertEquals(GoalIcon.of(null), GoalIcon.GENERIC)
    }

    @Test
    fun clampsProgressToZeroHundred() {
        assertEquals(PlanRules.progress(BigDecimal("15.9")), 15)
        assertEquals(PlanRules.progress(BigDecimal("140")), 100)
        assertEquals(PlanRules.progress(BigDecimal("-3")), 0)
        assertEquals(PlanRules.progress(null), 0)
        assertEquals(PlanRules.percentOf(BigDecimal("450"), BigDecimal("3000")), BigDecimal("15.00"))
        assertEquals(PlanRules.percentOf(BigDecimal("10"), BigDecimal.ZERO), BigDecimal.ZERO)
    }

    @Test
    fun goalStatusAndToneFollowCompletionAndOverdue() {
        assertEquals(PlanRules.goalStatus(Goal(status = "COMPLETED", overdue = true)), GoalStatus.COMPLETED)
        assertEquals(PlanRules.goalStatus(Goal(status = "ACTIVE", overdue = true)), GoalStatus.OVERDUE)
        assertEquals(PlanRules.goalStatus(Goal(status = "ACTIVE")), GoalStatus.ACTIVE)
        assertEquals(PlanRules.goalTone(GoalStatus.COMPLETED), Tone.SUCCESS)
        assertEquals(PlanRules.goalTone(GoalStatus.OVERDUE), Tone.DANGER)
    }

    @Test
    fun goalsKpisSumSavedAndCountStatuses() {
        val data = GoalsData.of(
            listOf(
                Goal(id = 1, savedAmount = BigDecimal("100.50"), targetAmount = BigDecimal("500"), status = "ACTIVE"),
                Goal(id = 2, savedAmount = BigDecimal("300"), targetAmount = BigDecimal("300"), status = "COMPLETED"),
                Goal(id = 3, status = "ACTIVE"),
            ),
        )
        assertEquals(data.totalSaved, BigDecimal("400.50"))
        assertEquals(data.totalTarget, BigDecimal("800"))
        assertEquals(data.activeCount, 2)
        assertEquals(data.completedCount, 1)
    }

    @Test
    fun budgetToneMapsStatuses() {
        assertEquals(PlanRules.budgetTone("OK"), Tone.SUCCESS)
        assertEquals(PlanRules.budgetTone("warning"), Tone.WARNING)
        assertEquals(PlanRules.budgetTone("OVER"), Tone.DANGER)
        assertEquals(PlanRules.budgetTone(null), Tone.NEUTRAL)
        assertTrue(PlanRules.isOver(Budget(status = "OK", overBy = BigDecimal("1.00"))))
        assertFalse(PlanRules.isOver(Budget(status = "WARNING", overBy = BigDecimal.ZERO)))
    }

    @Test
    fun validatesGoalNameAndTargetDate() {
        val today = LocalDate.of(2026, 12, 7)
        assertEquals(PlanRules.validateGoalName("   "), FieldError.REQUIRED)
        assertEquals(PlanRules.validateGoalName("x".repeat(41)), FieldError.TOO_LONG)
        assertNull(PlanRules.validateGoalName("  ${"x".repeat(40)}  "))
        assertNull(PlanRules.validateTargetDate("", today))
        assertNull(PlanRules.validateTargetDate("2026-12-08", today))
        assertEquals(PlanRules.validateTargetDate("2026-12-07", today), FieldError.NOT_IN_FUTURE)
        assertEquals(PlanRules.validateTargetDate("12/08/2026", today), FieldError.BAD_FORMAT)
        assertEquals(PlanRules.validateTargetDate("2026-02-30", today), FieldError.BAD_FORMAT)
    }

    @Test
    fun withdrawCannotExceedSavedAmount() {
        assertNull(PlanRules.validateWithdraw(BigDecimal("50.00"), BigDecimal("50")))
        assertEquals(PlanRules.validateWithdraw(BigDecimal("50.01"), BigDecimal("50")), FieldError.TOO_LARGE)
        assertEquals(PlanRules.validateWithdraw(BigDecimal("1"), null), FieldError.TOO_LARGE)
    }

    @Test
    fun statementRangeMirrorsBackendRules() {
        val from = LocalDate.of(2026, 1, 1)
        assertNull(PlanRules.validateRange(from, from))
        assertNull(PlanRules.validateRange(from, from.plusDays(365)))
        assertEquals(PlanRules.validateRange(from, from.plusDays(366)), FieldError.RANGE_TOO_LONG)
        assertEquals(PlanRules.validateRange(from, from.minusDays(1)), FieldError.ORDER)
        assertEquals(PlanRules.validateRange(null, from), FieldError.REQUIRED)
    }

    @Test
    fun recurringStatusAndPriceTrend() {
        val increased = RecurringCharge(active = true, priceIncreased = true, priceChange = BigDecimal("2.00"))
        assertEquals(PlanRules.recurringStatus(increased), RecurringStatus.PRICE_INCREASED)
        assertEquals(PlanRules.priceTrend(increased), PriceTrend.UP)
        assertEquals(PlanRules.recurringStatus(increased.copy(active = false)), RecurringStatus.STOPPED)
        assertEquals(PlanRules.recurringStatus(RecurringCharge(active = true)), RecurringStatus.ACTIVE)
        assertEquals(PlanRules.priceTrend(RecurringCharge(priceChange = BigDecimal("-1.5"))), PriceTrend.DOWN)
        assertEquals(PlanRules.priceTrend(RecurringCharge(priceChange = BigDecimal.ZERO)), PriceTrend.NONE)
        assertEquals(PlanRules.recurringTone(RecurringStatus.PRICE_INCREASED), Tone.DANGER)
        assertEquals(PlanRules.recurringTone(RecurringStatus.ACTIVE), Tone.INFO)
    }

    @Test
    fun budgetCategoriesExcludeExistingAndIncome() {
        val all = listOf(BudgetCategory("GRC", "Groceries"), BudgetCategory("INC", "Income"), BudgetCategory("ENT", "Entertainment"))
        val available = PlanRules.availableBudgetCategories(all, listOf(Budget(categoryCode = "grc")))
        assertEquals(available.map { it.code }, listOf("ENT"))
    }

    @Test
    fun formatsMonthsAccountNumbersAndCsvNames() {
        assertEquals(PlanRules.shortMonth("2026-07"), "Jul")
        assertEquals(PlanRules.shortMonth("bad", "Aug 2026"), "Aug")
        assertEquals(PlanRules.maskedNumber("486130004"), "…0004")
        assertEquals(PlanRules.csvFileName("XXXX0004", "2026-11-01", "2026-11-30"), "statement-XXXX0004-2026-11.csv")
        assertEquals(PlanRules.csvFileName("XXXX0004", "2026-10-15", "2026-11-14"), "statement-XXXX0004-2026-10-15_2026-11-14.csv")
    }
}
