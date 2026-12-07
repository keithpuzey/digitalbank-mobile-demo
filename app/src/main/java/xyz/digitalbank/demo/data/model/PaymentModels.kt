package xyz.digitalbank.demo.data.model

import java.math.BigDecimal

// ---- Send Money (P2P) ----

/** GET api/v1/p2p/limits */
data class P2pLimits(
    val perPayment: BigDecimal? = null,
    val dailyLimit: BigDecimal? = null,
    val remainingToday: BigDecimal? = null,
    val fundingAccounts: List<Account>? = null,
)

/** Body of POST api/v1/p2p/preview and POST api/v1/p2p. */
data class P2pRequest(
    val fromAccountId: Long,
    val recipient: String,
    val amount: BigDecimal,
    val memo: String? = null,
)

/** POST api/v1/p2p/preview */
data class P2pPreview(
    val fromAccount: Account? = null,
    val recipientName: String? = null,
    val amount: BigDecimal? = null,
    val memo: String? = null,
    val remainingTodayAfter: BigDecimal? = null,
)

/** Payment (history item / created payment). direction = SENT / RECEIVED. */
data class P2pPayment(
    val reference: String? = null,
    val direction: String? = null,
    val counterpartyName: String? = null,
    val amount: BigDecimal? = null,
    val memo: String? = null,
    val accountId: Long? = null,
    val createdDate: String? = null,
    val status: String? = null,
)

// ---- Bill Pay ----

data class Payee(
    val id: Long? = null,
    val name: String? = null,
    val accountReference: String? = null,
    val maskedReference: String? = null,
    val categoryCode: String? = null,
)

/** Body of POST api/v1/billpay/payees (categoryCode optional, default BIL). */
data class PayeeRequest(
    val name: String,
    val accountReference: String,
    val categoryCode: String? = null,
)

/** Scheduled payment. frequency = ONCE/WEEKLY/BIWEEKLY/MONTHLY; status = ACTIVE/COMPLETED/FAILED/CANCELLED. */
data class ScheduledPayment(
    val id: Long? = null,
    val payeeId: Long? = null,
    val payeeName: String? = null,
    val fromAccountId: Long? = null,
    val fromAccountName: String? = null,
    val amount: BigDecimal? = null,
    val frequency: String? = null,
    val frequencyLabel: String? = null,
    val nextPaymentDate: String? = null,
    val lastPaymentDate: String? = null,
    val paymentsMade: Int? = null,
    val status: String? = null,
    val lastResult: String? = null,
    val memo: String? = null,
)

/** Body of POST api/v1/billpay/payments. paymentDate = YYYY-MM-DD. */
data class ScheduledPaymentRequest(
    val payeeId: Long,
    val fromAccountId: Long,
    val amount: BigDecimal,
    val paymentDate: String,
    val frequency: String,
    val memo: String? = null,
)

/** GET api/v1/billpay/history item. status = PAID/FAILED. */
data class BillPaymentHistory(
    val id: Long? = null,
    val payeeName: String? = null,
    val amount: BigDecimal? = null,
    val paymentDate: String? = null,
    val status: String? = null,
    val message: String? = null,
    val transactionNumber: String? = null,
)

/** GET api/v1/billpay/summary */
data class BillPaySummary(
    val activeCount: Int? = null,
    val dueNext30Days: BigDecimal? = null,
    val paidThisMonth: BigDecimal? = null,
)
