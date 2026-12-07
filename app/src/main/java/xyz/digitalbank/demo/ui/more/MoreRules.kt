package xyz.digitalbank.demo.ui.more

import xyz.digitalbank.demo.data.model.LoanProduct
import xyz.digitalbank.demo.data.model.TransactionSummary
import xyz.digitalbank.demo.ui.common.DisplayCurrency
import xyz.digitalbank.demo.ui.common.MoneyFormat
import xyz.digitalbank.demo.ui.common.Tone
import java.math.BigDecimal
import java.util.Locale

private fun String?.code(): String = this?.trim()?.uppercase(Locale.ROOT).orEmpty()

/** Card status rules (ACTIVE / FROZEN / REPLACED / CANCELLED). */
object CardRules {
    const val ACTIVE = "ACTIVE"
    const val FROZEN = "FROZEN"

    fun tone(status: String?): Tone = when (status.code()) {
        ACTIVE -> Tone.SUCCESS
        FROZEN -> Tone.INFO
        else -> Tone.NEUTRAL
    }

    /** Only active or frozen cards can be controlled; replaced/cancelled cards are read-only. */
    fun isLive(status: String?): Boolean = status.code() == ACTIVE || status.code() == FROZEN

    fun isFrozen(status: String?): Boolean = status.code() == FROZEN
}

/** Loan application/payment validation and status rules. */
object LoanRules {
    const val PURPOSE_MAX = 200
    const val PRESET_MONTHLY = "MONTHLY"
    const val PRESET_PAYOFF = "PAYOFF"

    enum class AmountCheck { OK, INVALID, TOO_LOW, TOO_HIGH }

    enum class PaymentOption { MONTHLY, PAYOFF, OTHER }

    enum class PaymentCheck { OK, NO_OPTION, INVALID, OVER_BALANCE }

    fun applicationTone(status: String?): Tone = when (status.code()) {
        "FUNDED", "APPROVED" -> Tone.SUCCESS
        "PENDING_REVIEW", "PENDING" -> Tone.WARNING
        "DECLINED" -> Tone.DANGER
        else -> Tone.NEUTRAL
    }

    /** [usd] = the requested amount in USD (null when the input couldn't be parsed). */
    fun checkAmount(usd: BigDecimal?, product: LoanProduct): AmountCheck = when {
        usd == null || usd.signum() <= 0 -> AmountCheck.INVALID
        product.minAmount != null && usd < product.minAmount -> AmountCheck.TOO_LOW
        product.maxAmount != null && usd > product.maxAmount -> AmountCheck.TOO_HIGH
        else -> AmountCheck.OK
    }

    fun minTerm(product: LoanProduct): Int = product.minTerm ?: 1

    fun maxTerm(product: LoanProduct): Int = maxOf(product.maxTerm ?: minTerm(product), minTerm(product))

    fun isTermValid(term: Int?, product: LoanProduct): Boolean = term != null && term in minTerm(product)..maxTerm(product)

    fun clampTerm(term: Int?, product: LoanProduct): Int =
        (term ?: product.defaultTerm ?: minTerm(product)).coerceIn(minTerm(product), maxTerm(product))

    /** Stepper increment: whole years for long products (mortgages), single months otherwise. */
    fun termStep(product: LoanProduct): Int = if (maxTerm(product) - minTerm(product) >= 120) 12 else 1

    fun stepTerm(term: Int, up: Boolean, product: LoanProduct): Int {
        val step = termStep(product)
        val next = if (step == 1) {
            term + if (up) 1 else -1
        } else if (up) {
            (term / step + 1) * step
        } else {
            ((term + step - 1) / step - 1) * step
        }
        return next.coerceIn(minTerm(product), maxTerm(product))
    }

    /**
     * Parses a non-negative display-currency amount (e.g. monthly debts, where 0 is valid) to USD.
     * Returns null when the text isn't a valid amount.
     */
    fun parseNonNegative(text: String?, currency: DisplayCurrency = MoneyFormat.current): BigDecimal? {
        val trimmed = text?.trim().orEmpty()
        if (trimmed.isEmpty()) return null
        val plain = trimmed.replace(",", "").replace(currency.symbol, "").replace(currency.code, "").trim()
        val number = plain.toBigDecimalOrNull() ?: return null
        if (number.signum() == 0) return BigDecimal.ZERO.setScale(2)
        return MoneyFormat.parseInput(trimmed, currency)
    }

    fun checkPayment(option: PaymentOption?, otherUsd: BigDecimal?, balance: BigDecimal?): PaymentCheck = when (option) {
        null -> PaymentCheck.NO_OPTION
        PaymentOption.OTHER -> when {
            otherUsd == null || otherUsd.signum() <= 0 -> PaymentCheck.INVALID
            balance != null && otherUsd > balance -> PaymentCheck.OVER_BALANCE
            else -> PaymentCheck.OK
        }
        else -> PaymentCheck.OK
    }

    /** Percent paid 0–100 for a progress bar. */
    fun percent(value: BigDecimal?): Int = value?.toInt()?.coerceIn(0, 100) ?: 0
}

/** Dispute status, form and preselection rules. */
object DisputeRules {
    const val SUBMITTED = "SUBMITTED"
    const val OTHER = "OTHER"
    const val DETAILS_MAX = 500

    enum class DetailsCheck { OK, REQUIRED, TOO_LONG }

    sealed class Preselect {
        /** No transaction was requested. */
        object None : Preselect()
        data class Found(val transaction: TransactionSummary) : Preselect()
        /** A transaction was requested but isn't in the eligible list. */
        object NotEligible : Preselect()
    }

    fun tone(status: String?): Tone = when (status.code()) {
        SUBMITTED -> Tone.WARNING
        "REFUNDED" -> Tone.SUCCESS
        "REJECTED" -> Tone.DANGER
        else -> Tone.NEUTRAL
    }

    fun canWithdraw(status: String?): Boolean = status.code() == SUBMITTED

    fun isUnderReview(status: String?): Boolean = status.code() == SUBMITTED

    fun requiresDetails(reason: String?): Boolean = reason.code() == OTHER

    fun checkDetails(reason: String?, details: String?): DetailsCheck {
        val text = details?.trim().orEmpty()
        return when {
            text.length > DETAILS_MAX -> DetailsCheck.TOO_LONG
            requiresDetails(reason) && text.isEmpty() -> DetailsCheck.REQUIRED
            else -> DetailsCheck.OK
        }
    }

    fun preselect(eligible: List<TransactionSummary>, transactionId: Long?): Preselect {
        if (transactionId == null) return Preselect.None
        return eligible.firstOrNull { it.id == transactionId }?.let { Preselect.Found(it) } ?: Preselect.NotEligible
    }

    /** Reads the "transactionId" argument (Long, Int or numeric String); null when absent/invalid. */
    fun transactionIdArg(value: Any?): Long? = longArg(value)
}

/** Positive id from a fragment argument that may arrive as Long, Int or a numeric String; null otherwise. */
fun longArg(value: Any?): Long? = when (value) {
    is Number -> value.toLong()
    is String -> value.trim().toLongOrNull()
    else -> null
}?.takeIf { it > 0 }
