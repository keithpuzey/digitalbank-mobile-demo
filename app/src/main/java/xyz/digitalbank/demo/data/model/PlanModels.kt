package xyz.digitalbank.demo.data.model

import java.math.BigDecimal

// ---- Savings goals ----

/** status = ACTIVE/COMPLETED. */
data class Goal(
    val id: Long? = null,
    val name: String? = null,
    val icon: String? = null,
    val iconLabel: String? = null,
    val targetAmount: BigDecimal? = null,
    val savedAmount: BigDecimal? = null,
    val percent: BigDecimal? = null,
    val remaining: BigDecimal? = null,
    val targetDate: String? = null,
    val daysRemaining: Int? = null,
    val monthlyNeeded: BigDecimal? = null,
    val overdue: Boolean? = null,
    val status: String? = null,
    val accountId: Long? = null,
    val accountName: String? = null,
)

/** Body of POST api/v1/goals (targetDate optional, YYYY-MM-DD). */
data class GoalRequest(
    val name: String,
    val icon: String,
    val targetAmount: BigDecimal,
    val targetDate: String? = null,
    val savingsAccountId: Long,
)

/** Body of POST api/v1/goals/{id}/contribute and …/withdraw. */
data class GoalMoveRequest(val checkingAccountId: Long, val amount: BigDecimal)

/** POST api/v1/goals/{id}/contribute */
data class GoalContributionResult(val goal: Goal? = null, val justCompleted: Boolean? = null)

// ---- Budgets & insights ----

/** GET api/v1/insights */
data class Insights(
    val month: String? = null,
    val monthLabel: String? = null,
    val totalSpent: BigDecimal? = null,
    val totalIncome: BigDecimal? = null,
    val netCashFlow: BigDecimal? = null,
    val transactionCount: Int? = null,
    val budgets: List<Budget>? = null,
    val spendingByCategory: List<CategorySpend>? = null,
    val topMerchants: List<MerchantSpend>? = null,
    val trend: List<TrendPoint>? = null,
)

/** status = OK/WARNING/OVER. */
data class Budget(
    val id: Long? = null,
    val categoryCode: String? = null,
    val categoryName: String? = null,
    val limit: BigDecimal? = null,
    val spent: BigDecimal? = null,
    val remaining: BigDecimal? = null,
    val overBy: BigDecimal? = null,
    val percent: BigDecimal? = null,
    val status: String? = null,
)

data class CategorySpend(
    val code: String? = null,
    val name: String? = null,
    val amount: BigDecimal? = null,
    val count: Int? = null,
)

data class MerchantSpend(
    val name: String? = null,
    val amount: BigDecimal? = null,
    val count: Int? = null,
)

data class TrendPoint(
    val month: String? = null,
    val label: String? = null,
    val spending: BigDecimal? = null,
    val income: BigDecimal? = null,
)

/** GET api/v1/budgets/categories item. */
data class BudgetCategory(val code: String? = null, val name: String? = null)

/** Body of PUT api/v1/budgets/{categoryCode}. */
data class BudgetLimitRequest(val monthlyLimit: BigDecimal)

/** PUT api/v1/budgets/{categoryCode} → 201 created / 200 updated. */
data class BudgetSaveResult(
    val categoryCode: String? = null,
    val monthlyLimit: BigDecimal? = null,
    val created: Boolean? = null,
)

/** GET api/v1/recurring */
data class RecurringSummary(
    val activeCount: Int? = null,
    val priceIncreaseCount: Int? = null,
    val monthlyTotal: BigDecimal? = null,
    val annualTotal: BigDecimal? = null,
    val charges: List<RecurringCharge>? = null,
)

/** frequency = WEEKLY/BIWEEKLY/MONTHLY/QUARTERLY; nextExpectedDate is null when stopped. */
data class RecurringCharge(
    val name: String? = null,
    val categoryName: String? = null,
    val accountName: String? = null,
    val frequency: String? = null,
    val frequencyLabel: String? = null,
    val occurrences: Int? = null,
    val lastAmount: BigDecimal? = null,
    val averageAmount: BigDecimal? = null,
    val priceChange: BigDecimal? = null,
    val priceIncreased: Boolean? = null,
    val firstDate: String? = null,
    val lastDate: String? = null,
    val nextExpectedDate: String? = null,
    val active: Boolean? = null,
    val monthlyCost: BigDecimal? = null,
    val annualCost: BigDecimal? = null,
    val lastTransactionId: Long? = null,
)

// ---- Statements ----

/** GET api/v1/account/{id}/statement (JSON). */
data class Statement(
    val accountId: Long? = null,
    val accountName: String? = null,
    val maskedAccountNumber: String? = null,
    val from: String? = null,
    val to: String? = null,
    val periodLabel: String? = null,
    val openingBalance: BigDecimal? = null,
    val totalCredits: BigDecimal? = null,
    val totalDebits: BigDecimal? = null,
    val closingBalance: BigDecimal? = null,
    val creditCount: Int? = null,
    val debitCount: Int? = null,
    val transactions: List<StatementLine>? = null,
)

/** Statement transaction, oldest first. */
data class StatementLine(
    val date: String? = null,
    val transactionNumber: String? = null,
    val description: String? = null,
    val type: String? = null,
    val category: String? = null,
    val amount: BigDecimal? = null,
    val balance: BigDecimal? = null,
)
