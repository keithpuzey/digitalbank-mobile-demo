package xyz.digitalbank.demo.data.model

import java.math.BigDecimal

// ---- Card controls ----

/** status = ACTIVE/FROZEN/REPLACED/CANCELLED. Full card numbers are never returned. */
data class Card(
    val id: Long? = null,
    val accountId: Long? = null,
    val accountName: String? = null,
    val maskedNumber: String? = null,
    val lastFour: String? = null,
    val network: String? = null,
    val cardholderName: String? = null,
    val expiry: String? = null,
    val status: String? = null,
    val onlineEnabled: Boolean? = null,
    val internationalEnabled: Boolean? = null,
    val atmEnabled: Boolean? = null,
    val contactlessEnabled: Boolean? = null,
    val dailySpendLimit: BigDecimal? = null,
    val dailyAtmLimit: BigDecimal? = null,
)

/** Body of PUT api/v1/cards/{id}/controls; null switches are omitted (unchanged). */
data class CardControlsRequest(
    val online: Boolean? = null,
    val international: Boolean? = null,
    val atm: Boolean? = null,
    val contactless: Boolean? = null,
)

/** Body of PUT api/v1/cards/{id}/limits; null limits are omitted (unchanged). */
data class CardLimitsRequest(
    val dailySpendLimit: BigDecimal? = null,
    val dailyAtmLimit: BigDecimal? = null,
)

// ---- Loans ----

/** GET api/v1/loans/products */
data class LoanProductsResponse(
    val products: List<LoanProduct>? = null,
    val employmentStatuses: Map<String, String>? = null,
)

/** code = PLN/AUT/MRG. */
data class LoanProduct(
    val code: String? = null,
    val name: String? = null,
    val tagline: String? = null,
    val rate: BigDecimal? = null,
    val minAmount: BigDecimal? = null,
    val maxAmount: BigDecimal? = null,
    val minTerm: Int? = null,
    val maxTerm: Int? = null,
    val defaultAmount: BigDecimal? = null,
    val defaultTerm: Int? = null,
)

/** Body of POST api/v1/loans/quote. */
data class LoanQuoteRequest(val productCode: String, val amount: BigDecimal, val termMonths: Int)

data class LoanQuote(
    val productCode: String? = null,
    val rate: BigDecimal? = null,
    val amount: BigDecimal? = null,
    val termMonths: Int? = null,
    val monthlyPayment: BigDecimal? = null,
    val totalPaid: BigDecimal? = null,
    val totalInterest: BigDecimal? = null,
    val schedule: List<LoanScheduleLine>? = null,
)

data class LoanScheduleLine(
    val month: Int? = null,
    val payment: BigDecimal? = null,
    val principal: BigDecimal? = null,
    val interest: BigDecimal? = null,
    val balance: BigDecimal? = null,
)

/** Body of POST api/v1/loans/applications. */
data class LoanApplicationRequest(
    val productCode: String,
    val amount: BigDecimal,
    val termMonths: Int,
    val annualIncome: BigDecimal,
    val monthlyDebts: BigDecimal,
    val employmentStatus: String,
    val depositAccountId: Long,
    val purpose: String? = null,
)

/** status = FUNDED/PENDING_REVIEW/DECLINED (FUNDED = approved and paid into the deposit account). */
data class LoanApplication(
    val id: Long? = null,
    val productCode: String? = null,
    val productName: String? = null,
    val amount: BigDecimal? = null,
    val termMonths: Int? = null,
    val rate: BigDecimal? = null,
    val monthlyPayment: BigDecimal? = null,
    val status: String? = null,
    val statusLabel: String? = null,
    val dti: BigDecimal? = null,
    val decisionReason: String? = null,
    val createdDate: String? = null,
    val decidedDate: String? = null,
    val loanAccountId: Long? = null,
)

/** GET api/v1/loans item. */
data class LoanAccount(
    val id: Long? = null,
    val name: String? = null,
    val accountNumber: String? = null,
    val type: String? = null,
    val balance: BigDecimal? = null,
    val originalAmount: BigDecimal? = null,
    val rate: BigDecimal? = null,
    val monthlyDue: BigDecimal? = null,
    val percentPaid: BigDecimal? = null,
    val dateOpened: String? = null,
)

/** Body of POST api/v1/loans/{id}/payments: either [amount] or [preset] (MONTHLY/PAYOFF). */
data class LoanPaymentRequest(
    val fromAccountId: Long,
    val amount: BigDecimal? = null,
    val preset: String? = null,
)

data class LoanPaymentResult(val message: String? = null, val loan: LoanAccount? = null)

// ---- Notifications ----

/** tone = primary/success/warning/danger/info; link is a web path (map with NotificationLinks). */
data class Notification(
    val id: Long? = null,
    val type: String? = null,
    val typeLabel: String? = null,
    val tone: String? = null,
    val content: String? = null,
    val link: String? = null,
    val read: Boolean? = null,
    val timestamp: String? = null,
)

data class UnreadCount(val unread: Int? = null)

data class UpdatedCount(val updated: Int? = null)

// ---- Disputes ----

/** status = SUBMITTED/REFUNDED/REJECTED/WITHDRAWN. */
data class Dispute(
    val id: Long? = null,
    val transactionId: Long? = null,
    val transactionNumber: String? = null,
    val transactionDescription: String? = null,
    val transactionDate: String? = null,
    val accountId: Long? = null,
    val accountName: String? = null,
    val amount: BigDecimal? = null,
    val reason: String? = null,
    val reasonLabel: String? = null,
    val details: String? = null,
    val status: String? = null,
    val statusLabel: String? = null,
    val resolutionNote: String? = null,
    val refundTransactionNumber: String? = null,
    val createdDate: String? = null,
    val resolvedDate: String? = null,
)

/** Body of POST api/v1/disputes. */
data class DisputeRequest(val transactionId: Long, val reason: String, val details: String? = null)
