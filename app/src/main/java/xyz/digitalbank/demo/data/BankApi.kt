package xyz.digitalbank.demo.data

import okhttp3.ResponseBody
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.Headers
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Path
import retrofit2.http.Query
import retrofit2.http.Streaming
import xyz.digitalbank.demo.data.model.Account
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
import xyz.digitalbank.demo.data.model.UnreadCount
import xyz.digitalbank.demo.data.model.UpdatedCount

/**
 * Digital Bank mobile API v1 (see mobile-api-contract.md). Obtain it with `RetrofitClient.bankApi(context)`:
 * it shares the OkHttp client, auth interceptor (Bearer token, refresh, 401 → login) and Gson of the legacy
 * [xyz.digitalbank.demo.Services.ServiceApi]. Every call returns a [Response] so callers can read the backend
 * error message; prefer [BankRepository], which wraps calls into an `ApiResult`.
 *
 * Money-moving POSTs take an `Idempotency-Key` (a new UUID per user action; reuse it when retrying the same action).
 */
interface BankApi {

    // ---- Session ----

    @GET("api/v1/me/summary")
    suspend fun meSummary(): Response<MeSummary>

    /** Rebuild the full demo data set for the current user. 204. */
    @POST("api/v1/user/data/create")
    suspend fun createDemoData(): Response<Unit>

    /** Delete the current user's accounts and feature data. 204. */
    @POST("api/v1/user/data/delete")
    suspend fun deleteMyData(): Response<Unit>

    // ---- Accounts ----

    /** Transfer between two of the caller's own accounts (use Send Money for other customers). */
    @POST("api/v1/account/{id}/transfer")
    suspend fun transfer(
        @Path("id") fromAccountId: Long,
        @Header("Idempotency-Key") idempotencyKey: String,
        @Body body: TransferBody,
    ): Response<Unit>

    // ---- Currency ----

    @GET("api/v1/currencies")
    suspend fun currencies(): Response<List<Currency>>

    @GET("api/v1/user/currency")
    suspend fun userCurrency(): Response<CurrencyCode>

    @PUT("api/v1/user/currency")
    suspend fun setUserCurrency(@Body body: CurrencyCode): Response<CurrencyCode>

    // ---- Send Money (P2P) ----

    @GET("api/v1/p2p/limits")
    suspend fun p2pLimits(): Response<P2pLimits>

    /** Validates without moving money (review step). */
    @POST("api/v1/p2p/preview")
    suspend fun p2pPreview(@Body body: P2pRequest): Response<P2pPreview>

    /** → 201 payment. */
    @POST("api/v1/p2p")
    suspend fun p2pSend(
        @Header("Idempotency-Key") idempotencyKey: String,
        @Body body: P2pRequest,
    ): Response<P2pPayment>

    @GET("api/v1/p2p")
    suspend fun p2pHistory(): Response<List<P2pPayment>>

    @GET("api/v1/p2p/{reference}")
    suspend fun p2pPayment(@Path("reference") reference: String): Response<P2pPayment>

    // ---- Bill Pay ----

    @GET("api/v1/billpay/payees")
    suspend fun payees(): Response<List<Payee>>

    @POST("api/v1/billpay/payees")
    suspend fun addPayee(@Body body: PayeeRequest): Response<Payee>

    /** 400 if the payee has active scheduled payments. */
    @DELETE("api/v1/billpay/payees/{id}")
    suspend fun deletePayee(@Path("id") id: Long): Response<Unit>

    @GET("api/v1/billpay/payments")
    suspend fun scheduledPayments(): Response<List<ScheduledPayment>>

    /** → 201. A payment dated today is paid immediately (COMPLETED / FAILED / ACTIVE with paymentsMade). */
    @POST("api/v1/billpay/payments")
    suspend fun schedulePayment(
        @Header("Idempotency-Key") idempotencyKey: String,
        @Body body: ScheduledPaymentRequest,
    ): Response<ScheduledPayment>

    @POST("api/v1/billpay/payments/{id}/cancel")
    suspend fun cancelPayment(@Path("id") id: Long): Response<ScheduledPayment>

    @GET("api/v1/billpay/history")
    suspend fun billPayHistory(): Response<List<BillPaymentHistory>>

    @GET("api/v1/billpay/summary")
    suspend fun billPaySummary(): Response<BillPaySummary>

    // ---- Savings goals ----

    @GET("api/v1/goals")
    suspend fun goals(): Response<List<Goal>>

    @POST("api/v1/goals")
    suspend fun createGoal(@Body body: GoalRequest): Response<Goal>

    /** Icon key → label, e.g. {"plane":"Travel"}. */
    @GET("api/v1/goals/icons")
    suspend fun goalIcons(): Response<Map<String, String>>

    @POST("api/v1/goals/{id}/contribute")
    suspend fun contributeToGoal(
        @Path("id") id: Long,
        @Header("Idempotency-Key") idempotencyKey: String,
        @Body body: GoalMoveRequest,
    ): Response<GoalContributionResult>

    @POST("api/v1/goals/{id}/withdraw")
    suspend fun withdrawFromGoal(
        @Path("id") id: Long,
        @Header("Idempotency-Key") idempotencyKey: String,
        @Body body: GoalMoveRequest,
    ): Response<Goal>

    /** Money stays in savings. */
    @DELETE("api/v1/goals/{id}")
    suspend fun deleteGoal(@Path("id") id: Long): Response<Unit>

    // ---- Budgets & insights ----

    /** [month] = YYYY-MM (optional, default current; last 12 months only). */
    @GET("api/v1/insights")
    suspend fun insights(@Query("month") month: String? = null): Response<Insights>

    @GET("api/v1/insights/months")
    suspend fun insightMonths(): Response<List<String>>

    @GET("api/v1/budgets/categories")
    suspend fun budgetCategories(): Response<List<BudgetCategory>>

    /** 201 created / 200 updated. INC can't be budgeted. */
    @PUT("api/v1/budgets/{categoryCode}")
    suspend fun setBudget(
        @Path("categoryCode") categoryCode: String,
        @Body body: BudgetLimitRequest,
    ): Response<BudgetSaveResult>

    @DELETE("api/v1/budgets/{id}")
    suspend fun deleteBudget(@Path("id") id: Long): Response<Unit>

    @GET("api/v1/recurring")
    suspend fun recurring(): Response<RecurringSummary>

    // ---- Statements ----

    @GET("api/v1/statements/months")
    suspend fun statementMonths(): Response<List<String>>

    /** Pass either [month] (YYYY-MM) or [from]/[to] (YYYY-MM-DD, max 366 days). 404 if not your account. */
    @GET("api/v1/account/{id}/statement")
    suspend fun statement(
        @Path("id") accountId: Long,
        @Query("month") month: String? = null,
        @Query("from") from: String? = null,
        @Query("to") to: String? = null,
    ): Response<Statement>

    /** Same statement as a CSV file (stream [ResponseBody.byteStream] to a file; close the body). */
    @Streaming
    @Headers("Accept: text/csv")
    @GET("api/v1/account/{id}/statement")
    suspend fun statementCsv(
        @Path("id") accountId: Long,
        @Query("month") month: String? = null,
        @Query("from") from: String? = null,
        @Query("to") to: String? = null,
    ): Response<ResponseBody>

    // ---- Card controls ----

    @GET("api/v1/cards")
    suspend fun cards(): Response<List<Card>>

    @POST("api/v1/cards/{id}/freeze")
    suspend fun freezeCard(@Path("id") id: Long): Response<Card>

    @POST("api/v1/cards/{id}/unfreeze")
    suspend fun unfreezeCard(@Path("id") id: Long): Response<Card>

    @PUT("api/v1/cards/{id}/controls")
    suspend fun setCardControls(@Path("id") id: Long, @Body body: CardControlsRequest): Response<Card>

    @PUT("api/v1/cards/{id}/limits")
    suspend fun setCardLimits(@Path("id") id: Long, @Body body: CardLimitsRequest): Response<Card>

    /** Report lost/stolen → the new card. */
    @POST("api/v1/cards/{id}/replace")
    suspend fun replaceCard(@Path("id") id: Long): Response<Card>

    // ---- Loans ----

    @GET("api/v1/loans/products")
    suspend fun loanProducts(): Response<LoanProductsResponse>

    @POST("api/v1/loans/quote")
    suspend fun loanQuote(@Body body: LoanQuoteRequest): Response<LoanQuote>

    @POST("api/v1/loans/applications")
    suspend fun applyForLoan(@Body body: LoanApplicationRequest): Response<LoanApplication>

    @GET("api/v1/loans/applications")
    suspend fun loanApplications(): Response<List<LoanApplication>>

    @GET("api/v1/loans/applications/{id}")
    suspend fun loanApplication(@Path("id") id: Long): Response<LoanApplication>

    @GET("api/v1/loans")
    suspend fun loans(): Response<List<LoanAccount>>

    @POST("api/v1/loans/{id}/payments")
    suspend fun payLoan(
        @Path("id") loanId: Long,
        @Header("Idempotency-Key") idempotencyKey: String,
        @Body body: LoanPaymentRequest,
    ): Response<LoanPaymentResult>

    // ---- Notifications ----

    /** Newest first. [unread] = true for unread only. */
    @GET("api/v1/notifications")
    suspend fun notifications(@Query("unread") unread: Boolean? = null): Response<List<Notification>>

    @GET("api/v1/notifications/count")
    suspend fun notificationCount(): Response<UnreadCount>

    /** 204. Pass read = false to mark unread. */
    @POST("api/v1/notifications/{id}/read")
    suspend fun markNotificationRead(
        @Path("id") id: Long,
        @Query("read") read: Boolean? = null,
    ): Response<Unit>

    @POST("api/v1/notifications/read-all")
    suspend fun markAllNotificationsRead(): Response<UpdatedCount>

    @DELETE("api/v1/notifications/{id}")
    suspend fun deleteNotification(@Path("id") id: Long): Response<Unit>

    // ---- Disputes ----

    @GET("api/v1/disputes")
    suspend fun disputes(): Response<List<Dispute>>

    /** Transactions that can be disputed (last 120 days, debits, not transfers, not already disputed). */
    @GET("api/v1/disputes/eligible")
    suspend fun disputeEligibleTransactions(): Response<List<TransactionSummary>>

    /** Reason code → label. */
    @GET("api/v1/disputes/reasons")
    suspend fun disputeReasons(): Response<Map<String, String>>

    @POST("api/v1/disputes")
    suspend fun createDispute(@Body body: DisputeRequest): Response<Dispute>

    /** Only while SUBMITTED. */
    @POST("api/v1/disputes/{id}/withdraw")
    suspend fun withdrawDispute(@Path("id") id: Long): Response<Dispute>
}

/** Accounts helper used by several screens. */
fun List<Account>.ofCategory(category: String): List<Account> = filter { it.category == category }
