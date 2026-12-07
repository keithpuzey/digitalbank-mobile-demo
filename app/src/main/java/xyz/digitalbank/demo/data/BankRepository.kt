package xyz.digitalbank.demo.data

import android.content.Context
import okhttp3.ResponseBody
import xyz.digitalbank.demo.Services.RetrofitClient
import xyz.digitalbank.demo.data.model.BillPaySummary
import xyz.digitalbank.demo.data.model.BillPaymentHistory
import xyz.digitalbank.demo.data.model.BudgetCategory
import xyz.digitalbank.demo.data.model.BudgetLimitRequest
import xyz.digitalbank.demo.data.model.BudgetSaveResult
import xyz.digitalbank.demo.data.model.Card
import xyz.digitalbank.demo.data.model.CardControlsRequest
import xyz.digitalbank.demo.data.model.CardLimitsRequest
import xyz.digitalbank.demo.data.model.Currency
import xyz.digitalbank.demo.data.model.CurrencyCode
import xyz.digitalbank.demo.data.model.Dispute
import xyz.digitalbank.demo.data.model.DisputeRequest
import xyz.digitalbank.demo.data.model.Goal
import xyz.digitalbank.demo.data.model.GoalContributionResult
import xyz.digitalbank.demo.data.model.GoalMoveRequest
import xyz.digitalbank.demo.data.model.GoalRequest
import xyz.digitalbank.demo.data.model.Insights
import xyz.digitalbank.demo.data.model.LoanAccount
import xyz.digitalbank.demo.data.model.LoanApplication
import xyz.digitalbank.demo.data.model.LoanApplicationRequest
import xyz.digitalbank.demo.data.model.LoanPaymentRequest
import xyz.digitalbank.demo.data.model.LoanPaymentResult
import xyz.digitalbank.demo.data.model.LoanProductsResponse
import xyz.digitalbank.demo.data.model.LoanQuote
import xyz.digitalbank.demo.data.model.LoanQuoteRequest
import xyz.digitalbank.demo.data.model.MeSummary
import xyz.digitalbank.demo.data.model.Notification
import xyz.digitalbank.demo.data.model.P2pLimits
import xyz.digitalbank.demo.data.model.P2pPayment
import xyz.digitalbank.demo.data.model.P2pPreview
import xyz.digitalbank.demo.data.model.P2pRequest
import xyz.digitalbank.demo.data.model.Payee
import xyz.digitalbank.demo.data.model.PayeeRequest
import xyz.digitalbank.demo.data.model.RecurringSummary
import xyz.digitalbank.demo.data.model.ScheduledPayment
import xyz.digitalbank.demo.data.model.ScheduledPaymentRequest
import xyz.digitalbank.demo.data.model.Statement
import xyz.digitalbank.demo.data.model.TransactionSummary
import xyz.digitalbank.demo.data.model.TransferBody
import xyz.digitalbank.demo.data.model.UpdatedCount
import xyz.digitalbank.demo.ui.common.ApiResult
import xyz.digitalbank.demo.ui.common.apiCall
import xyz.digitalbank.demo.ui.common.apiCallNoContent
import java.math.BigDecimal
import java.util.UUID

/**
 * Thin wrapper over [BankApi]: every function returns an [ApiResult] with a friendly error message.
 * Safe to create per ViewModel (`BankRepository(application)`); it always resolves the current base URL.
 *
 * Money-moving calls take an [idempotencyKey]: create it once per user action (e.g. when the review screen
 * opens, `BankRepository.newIdempotencyKey()`) and reuse it on retry so money is never moved twice.
 */
class BankRepository(context: Context) {

    private val appContext = context.applicationContext

    /** Resolved per call so a changed server URL (Settings → Server URLs) is picked up immediately. */
    val api: BankApi get() = RetrofitClient.bankApi(appContext)

    // ---- Session ----
    suspend fun meSummary(): ApiResult<MeSummary> = apiCall("Unable to load your accounts") { api.meSummary() }
    suspend fun createDemoData(): ApiResult<Unit> = apiCallNoContent("Unable to create demo data") { api.createDemoData() }
    suspend fun deleteMyData(): ApiResult<Unit> = apiCallNoContent("Unable to delete your data") { api.deleteMyData() }

    suspend fun transfer(fromAccountId: Long, toAccountId: Long, amountUsd: BigDecimal, idempotencyKey: String = newIdempotencyKey()): ApiResult<Unit> =
        apiCallNoContent("Transfer failed") { api.transfer(fromAccountId, idempotencyKey, TransferBody(toAccountId, amountUsd)) }

    // ---- Currency ----
    suspend fun currencies(): ApiResult<List<Currency>> = apiCall("Unable to load currencies") { api.currencies() }
    suspend fun userCurrency(): ApiResult<CurrencyCode> = apiCall("Unable to load your currency") { api.userCurrency() }
    suspend fun setUserCurrency(code: String): ApiResult<CurrencyCode> =
        apiCall("Unable to save your currency") { api.setUserCurrency(CurrencyCode(code)) }

    // ---- Send Money ----
    suspend fun p2pLimits(): ApiResult<P2pLimits> = apiCall("Unable to load your limits") { api.p2pLimits() }
    suspend fun p2pPreview(request: P2pRequest): ApiResult<P2pPreview> = apiCall("Unable to review this payment") { api.p2pPreview(request) }
    suspend fun p2pSend(request: P2pRequest, idempotencyKey: String): ApiResult<P2pPayment> =
        apiCall("Payment failed") { api.p2pSend(idempotencyKey, request) }
    suspend fun p2pHistory(): ApiResult<List<P2pPayment>> = apiCall("Unable to load payments") { api.p2pHistory() }
    suspend fun p2pPayment(reference: String): ApiResult<P2pPayment> = apiCall("Unable to load payment") { api.p2pPayment(reference) }

    // ---- Bill Pay ----
    suspend fun payees(): ApiResult<List<Payee>> = apiCall("Unable to load payees") { api.payees() }
    suspend fun addPayee(request: PayeeRequest): ApiResult<Payee> = apiCall("Unable to add payee") { api.addPayee(request) }
    suspend fun deletePayee(id: Long): ApiResult<Unit> = apiCallNoContent("Unable to delete payee") { api.deletePayee(id) }
    suspend fun scheduledPayments(): ApiResult<List<ScheduledPayment>> = apiCall("Unable to load payments") { api.scheduledPayments() }
    suspend fun schedulePayment(request: ScheduledPaymentRequest, idempotencyKey: String): ApiResult<ScheduledPayment> =
        apiCall("Unable to schedule payment") { api.schedulePayment(idempotencyKey, request) }
    suspend fun cancelPayment(id: Long): ApiResult<ScheduledPayment> = apiCall("Unable to cancel payment") { api.cancelPayment(id) }
    suspend fun billPayHistory(): ApiResult<List<BillPaymentHistory>> = apiCall("Unable to load history") { api.billPayHistory() }
    suspend fun billPaySummary(): ApiResult<BillPaySummary> = apiCall("Unable to load bill pay") { api.billPaySummary() }

    // ---- Goals ----
    suspend fun goals(): ApiResult<List<Goal>> = apiCall("Unable to load goals") { api.goals() }
    suspend fun createGoal(request: GoalRequest): ApiResult<Goal> = apiCall("Unable to create goal") { api.createGoal(request) }
    suspend fun goalIcons(): ApiResult<Map<String, String>> = apiCall("Unable to load goal icons") { api.goalIcons() }
    suspend fun contributeToGoal(id: Long, request: GoalMoveRequest, idempotencyKey: String): ApiResult<GoalContributionResult> =
        apiCall("Unable to add money") { api.contributeToGoal(id, idempotencyKey, request) }
    suspend fun withdrawFromGoal(id: Long, request: GoalMoveRequest, idempotencyKey: String): ApiResult<Goal> =
        apiCall("Unable to withdraw money") { api.withdrawFromGoal(id, idempotencyKey, request) }
    suspend fun deleteGoal(id: Long): ApiResult<Unit> = apiCallNoContent("Unable to delete goal") { api.deleteGoal(id) }

    // ---- Budgets & insights ----
    suspend fun insights(month: String? = null): ApiResult<Insights> = apiCall("Unable to load insights") { api.insights(month) }
    suspend fun insightMonths(): ApiResult<List<String>> = apiCall("Unable to load months") { api.insightMonths() }
    suspend fun budgetCategories(): ApiResult<List<BudgetCategory>> = apiCall("Unable to load categories") { api.budgetCategories() }
    suspend fun setBudget(categoryCode: String, monthlyLimitUsd: BigDecimal): ApiResult<BudgetSaveResult> =
        apiCall("Unable to save budget") { api.setBudget(categoryCode, BudgetLimitRequest(monthlyLimitUsd)) }
    suspend fun deleteBudget(id: Long): ApiResult<Unit> = apiCallNoContent("Unable to delete budget") { api.deleteBudget(id) }
    suspend fun recurring(): ApiResult<RecurringSummary> = apiCall("Unable to load recurring charges") { api.recurring() }

    // ---- Statements ----
    suspend fun statementMonths(): ApiResult<List<String>> = apiCall("Unable to load statement months") { api.statementMonths() }
    suspend fun statement(accountId: Long, month: String? = null, from: String? = null, to: String? = null): ApiResult<Statement> =
        apiCall("Unable to load statement") { api.statement(accountId, month, from, to) }
    /** The caller must close the returned body. */
    suspend fun statementCsv(accountId: Long, month: String? = null, from: String? = null, to: String? = null): ApiResult<ResponseBody> =
        apiCall("Unable to download statement") { api.statementCsv(accountId, month, from, to) }

    // ---- Cards ----
    suspend fun cards(): ApiResult<List<Card>> = apiCall("Unable to load cards") { api.cards() }
    suspend fun freezeCard(id: Long): ApiResult<Card> = apiCall("Unable to freeze card") { api.freezeCard(id) }
    suspend fun unfreezeCard(id: Long): ApiResult<Card> = apiCall("Unable to unfreeze card") { api.unfreezeCard(id) }
    suspend fun setCardControls(id: Long, request: CardControlsRequest): ApiResult<Card> =
        apiCall("Unable to update card controls") { api.setCardControls(id, request) }
    suspend fun setCardLimits(id: Long, request: CardLimitsRequest): ApiResult<Card> =
        apiCall("Unable to update card limits") { api.setCardLimits(id, request) }
    suspend fun replaceCard(id: Long): ApiResult<Card> = apiCall("Unable to replace card") { api.replaceCard(id) }

    // ---- Loans ----
    suspend fun loanProducts(): ApiResult<LoanProductsResponse> = apiCall("Unable to load loan products") { api.loanProducts() }
    suspend fun loanQuote(request: LoanQuoteRequest): ApiResult<LoanQuote> = apiCall("Unable to get a quote") { api.loanQuote(request) }
    suspend fun applyForLoan(request: LoanApplicationRequest): ApiResult<LoanApplication> =
        apiCall("Unable to submit application") { api.applyForLoan(request) }
    suspend fun loanApplications(): ApiResult<List<LoanApplication>> = apiCall("Unable to load applications") { api.loanApplications() }
    suspend fun loanApplication(id: Long): ApiResult<LoanApplication> = apiCall("Unable to load application") { api.loanApplication(id) }
    suspend fun loans(): ApiResult<List<LoanAccount>> = apiCall("Unable to load loans") { api.loans() }
    suspend fun payLoan(loanId: Long, request: LoanPaymentRequest, idempotencyKey: String): ApiResult<LoanPaymentResult> =
        apiCall("Loan payment failed") { api.payLoan(loanId, idempotencyKey, request) }

    // ---- Notifications ----
    suspend fun notifications(unreadOnly: Boolean = false): ApiResult<List<Notification>> =
        apiCall("Unable to load notifications") { api.notifications(if (unreadOnly) true else null) }
    suspend fun unreadNotificationCount(): ApiResult<Int> =
        apiCall("Unable to load notifications") { api.notificationCount() }.map { it.unread ?: 0 }
    suspend fun markNotificationRead(id: Long, read: Boolean = true): ApiResult<Unit> =
        apiCallNoContent("Unable to update notification") { api.markNotificationRead(id, if (read) null else false) }
    suspend fun markAllNotificationsRead(): ApiResult<UpdatedCount> =
        apiCall("Unable to update notifications") { api.markAllNotificationsRead() }
    suspend fun deleteNotification(id: Long): ApiResult<Unit> =
        apiCallNoContent("Unable to delete notification") { api.deleteNotification(id) }

    // ---- Disputes ----
    suspend fun disputes(): ApiResult<List<Dispute>> = apiCall("Unable to load disputes") { api.disputes() }
    suspend fun disputeEligibleTransactions(): ApiResult<List<TransactionSummary>> =
        apiCall("Unable to load transactions") { api.disputeEligibleTransactions() }
    suspend fun disputeReasons(): ApiResult<Map<String, String>> = apiCall("Unable to load reasons") { api.disputeReasons() }
    suspend fun createDispute(request: DisputeRequest): ApiResult<Dispute> = apiCall("Unable to submit dispute") { api.createDispute(request) }
    suspend fun withdrawDispute(id: Long): ApiResult<Dispute> = apiCall("Unable to withdraw dispute") { api.withdrawDispute(id) }

    companion object {
        /** New Idempotency-Key for one user action. */
        fun newIdempotencyKey(): String = UUID.randomUUID().toString()
    }
}
