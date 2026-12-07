package xyz.digitalbank.demo.data.model

import java.math.BigDecimal

// Field names match the JSON of the mobile API contract exactly (Gson maps them by name).
// All properties are nullable with defaults: Gson does not enforce Kotlin nullability.

/** Account summary shape (me/summary, p2p limits, …). `category` = CHK / SAV / LON. */
data class Account(
    val id: Long? = null,
    val name: String? = null,
    val accountNumber: String? = null,
    val type: String? = null,
    val category: String? = null,
    val ownership: String? = null,
    val balance: BigDecimal? = null,
)

/** Transaction summary shape (me/summary recentTransactions, disputes/eligible). `transactionDate` is a timestamp. */
data class TransactionSummary(
    val id: Long? = null,
    val transactionNumber: String? = null,
    val description: String? = null,
    val amount: BigDecimal? = null,
    val runningBalance: BigDecimal? = null,
    val transactionDate: String? = null,
    val accountId: Long? = null,
    val accountName: String? = null,
    val typeCode: String? = null,
    val categoryCode: String? = null,
    val categoryName: String? = null,
)

/** GET api/v1/me/summary */
data class MeSummary(
    val firstName: String? = null,
    val totalBalance: BigDecimal? = null,
    val accounts: List<Account>? = null,
    val unreadNotifications: Int? = null,
    val displayCurrency: String? = null,
    val recentTransactions: List<TransactionSummary>? = null,
)

/** Item of GET api/v1/currencies */
data class Currency(
    val code: String? = null,
    val symbol: String? = null,
    val label: String? = null,
    val flag: String? = null,
    val decimals: Int? = null,
    val unitsPerUsd: BigDecimal? = null,
)

/** GET/PUT api/v1/user/currency */
data class CurrencyCode(val code: String? = null)

/** POST api/v1/account/{id}/transfer (between the caller's own accounts). */
data class TransferBody(val toAccountId: Long, val amount: BigDecimal)
