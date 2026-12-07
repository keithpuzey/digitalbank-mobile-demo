package xyz.digitalbank.demo.ui.pay

import android.content.Context
import xyz.digitalbank.demo.R
import xyz.digitalbank.demo.data.BankRepository
import xyz.digitalbank.demo.data.model.Account
import xyz.digitalbank.demo.data.model.P2pRequest
import xyz.digitalbank.demo.data.model.PayeeRequest
import xyz.digitalbank.demo.data.model.ScheduledPaymentRequest
import xyz.digitalbank.demo.ui.common.Dates
import xyz.digitalbank.demo.ui.common.DisplayCurrency
import xyz.digitalbank.demo.ui.common.MoneyFormat
import xyz.digitalbank.demo.ui.common.TransactionVisuals
import java.math.BigDecimal
import java.time.LocalDate

/** Form fields of the Pay screens (keys of [Validated.Invalid.errors]). */
enum class PayField { FROM_ACCOUNT, TO_ACCOUNT, RECIPIENT, AMOUNT, MEMO, PAYEE, DATE, FREQUENCY, NAME, ACCOUNT_NUMBER }

/** A client-side validation problem; [message] resolves it for display. */
sealed class FieldError {
    object Required : FieldError()
    object InvalidEmail : FieldError()
    object MemoTooLong : FieldError()
    object SameAccount : FieldError()
    object InvalidReference : FieldError()
    object DateOutOfRange : FieldError()

    /** Amount problem as reported by [MoneyFormat.validateInput]. */
    data class Amount(val text: String) : FieldError()

    fun message(context: Context): String = when (this) {
        Required -> context.getString(R.string.pay_error_required)
        InvalidEmail -> context.getString(R.string.pay_error_email)
        MemoTooLong -> context.getString(R.string.pay_error_memo_length, PayValidation.MEMO_MAX)
        SameAccount -> context.getString(R.string.pay_error_same_account)
        InvalidReference -> context.getString(R.string.pay_error_reference)
        DateOutOfRange -> context.getString(R.string.pay_error_date)
        is Amount -> text
    }
}

/** Result of validating a form: the API request, or the errors per field. */
sealed class Validated<out T> {
    data class Valid<out T>(val value: T) : Validated<T>()
    data class Invalid(val errors: Map<PayField, FieldError>) : Validated<Nothing>()
}

/** Simple client-side checks done before calling the API (business rules stay on the backend). */
object PayValidation {

    const val MEMO_MAX = 140
    const val MAX_SCHEDULE_DAYS = 365L

    private val EMAIL = Regex("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$")
    private val REFERENCE = Regex("^[A-Za-z0-9-]{4,30}$")

    fun email(text: String?): FieldError? = when {
        text.isNullOrBlank() -> FieldError.Required
        !EMAIL.matches(text.trim()) -> FieldError.InvalidEmail
        else -> null
    }

    fun amount(text: String?, currency: DisplayCurrency = MoneyFormat.current): FieldError? = when {
        text.isNullOrBlank() -> FieldError.Required
        else -> MoneyFormat.validateInput(text, currency)?.let { FieldError.Amount(it) }
    }

    fun memo(text: String?): FieldError? = if ((text?.trim()?.length ?: 0) > MEMO_MAX) FieldError.MemoTooLong else null

    fun required(text: String?): FieldError? = if (text.isNullOrBlank()) FieldError.Required else null

    fun payeeReference(text: String?): FieldError? = when {
        text.isNullOrBlank() -> FieldError.Required
        !REFERENCE.matches(text.trim()) -> FieldError.InvalidReference
        else -> null
    }

    fun scheduleDate(date: LocalDate?, today: LocalDate = LocalDate.now()): FieldError? = when {
        date == null -> FieldError.Required
        date.isBefore(today) || date.isAfter(today.plusDays(MAX_SCHEDULE_DAYS)) -> FieldError.DateOutOfRange
        else -> null
    }

    /** Blank memo → null (not sent). */
    fun memoOrNull(text: String?): String? = text?.trim()?.takeIf { it.isNotEmpty() }
}

/** Send Money form → [P2pRequest] (amount converted to USD). */
data class SendMoneyInput(
    val fromAccountId: Long?,
    val recipient: String?,
    val amountText: String?,
    val memo: String?,
) {
    fun validate(currency: DisplayCurrency = MoneyFormat.current): Validated<P2pRequest> {
        val errors = linkedMapOf<PayField, FieldError>()
        if (fromAccountId == null) errors[PayField.FROM_ACCOUNT] = FieldError.Required
        PayValidation.email(recipient)?.let { errors[PayField.RECIPIENT] = it }
        PayValidation.amount(amountText, currency)?.let { errors[PayField.AMOUNT] = it }
        PayValidation.memo(memo)?.let { errors[PayField.MEMO] = it }
        if (errors.isNotEmpty()) return Validated.Invalid(errors)
        return Validated.Valid(
            P2pRequest(
                fromAccountId = fromAccountId!!,
                recipient = recipient!!.trim(),
                amount = MoneyFormat.parseInput(amountText, currency)!!,
                memo = PayValidation.memoOrNull(memo),
            ),
        )
    }
}

/** Bill payment form → [ScheduledPaymentRequest]. */
data class BillPaymentInput(
    val payeeId: Long?,
    val fromAccountId: Long?,
    val amountText: String?,
    val date: LocalDate?,
    val frequency: String?,
    val memo: String?,
) {
    fun validate(currency: DisplayCurrency = MoneyFormat.current, today: LocalDate = LocalDate.now()): Validated<ScheduledPaymentRequest> {
        val errors = linkedMapOf<PayField, FieldError>()
        if (payeeId == null) errors[PayField.PAYEE] = FieldError.Required
        if (fromAccountId == null) errors[PayField.FROM_ACCOUNT] = FieldError.Required
        PayValidation.amount(amountText, currency)?.let { errors[PayField.AMOUNT] = it }
        PayValidation.scheduleDate(date, today)?.let { errors[PayField.DATE] = it }
        if (frequency !in BillPayRules.FREQUENCIES) errors[PayField.FREQUENCY] = FieldError.Required
        PayValidation.memo(memo)?.let { errors[PayField.MEMO] = it }
        if (errors.isNotEmpty()) return Validated.Invalid(errors)
        return Validated.Valid(
            ScheduledPaymentRequest(
                payeeId = payeeId!!,
                fromAccountId = fromAccountId!!,
                amount = MoneyFormat.parseInput(amountText, currency)!!,
                paymentDate = Dates.toApi(date!!),
                frequency = frequency!!,
                memo = PayValidation.memoOrNull(memo),
            ),
        )
    }
}

/** Add payee form → [PayeeRequest]. */
data class PayeeInput(val name: String?, val accountReference: String?, val categoryCode: String?) {
    fun validate(): Validated<PayeeRequest> {
        val errors = linkedMapOf<PayField, FieldError>()
        PayValidation.required(name)?.let { errors[PayField.NAME] = it }
        PayValidation.payeeReference(accountReference)?.let { errors[PayField.ACCOUNT_NUMBER] = it }
        if (errors.isNotEmpty()) return Validated.Invalid(errors)
        return Validated.Valid(
            PayeeRequest(
                name = name!!.trim(),
                accountReference = accountReference!!.trim(),
                categoryCode = categoryCode?.takeIf { it.isNotBlank() } ?: BillPayRules.DEFAULT_CATEGORY,
            ),
        )
    }
}

/** Transfer between own accounts form. */
data class TransferInput(val fromAccountId: Long?, val toAccountId: Long?, val amountText: String?) {

    data class Request(val fromAccountId: Long, val toAccountId: Long, val amountUsd: BigDecimal)

    fun validate(currency: DisplayCurrency = MoneyFormat.current): Validated<Request> {
        val errors = linkedMapOf<PayField, FieldError>()
        if (fromAccountId == null) errors[PayField.FROM_ACCOUNT] = FieldError.Required
        when {
            toAccountId == null -> errors[PayField.TO_ACCOUNT] = FieldError.Required
            toAccountId == fromAccountId -> errors[PayField.TO_ACCOUNT] = FieldError.SameAccount
        }
        PayValidation.amount(amountText, currency)?.let { errors[PayField.AMOUNT] = it }
        if (errors.isNotEmpty()) return Validated.Invalid(errors)
        return Validated.Valid(Request(fromAccountId!!, toAccountId!!, MoneyFormat.parseInput(amountText, currency)!!))
    }
}

object P2pRules {
    const val SENT = "SENT"
    const val RECEIVED = "RECEIVED"

    fun isReceived(direction: String?): Boolean = direction.equals(RECEIVED, ignoreCase = true)

    /** Payments are positive in the API: sent → negative, received → positive. */
    fun signedAmount(direction: String?, amount: BigDecimal?): BigDecimal? =
        amount?.abs()?.let { if (isReceived(direction)) it else it.negate() }
}

object BillPayRules {
    const val ONCE = "ONCE"
    val FREQUENCIES = listOf(ONCE, "WEEKLY", "BIWEEKLY", "MONTHLY")
    const val DEFAULT_CATEGORY = "BIL"
    const val CHECKING = "CHK"
    const val SAVINGS = "SAV"

    /** "Pay now" for a one-time payment dated today (the backend pays it immediately), else "Schedule payment". */
    fun isPayNow(date: LocalDate?, frequency: String?, today: LocalDate = LocalDate.now()): Boolean =
        frequency == ONCE && (date == null || date == today)

    fun canCancel(status: String?): Boolean = status.equals("ACTIVE", ignoreCase = true)
}

/**
 * One Idempotency-Key per user action: the same key is returned while the request is unchanged (retries),
 * a new one when the request changes or after [reset] (action completed / abandoned).
 */
class IdempotencyKeys(private val generator: () -> String = { BankRepository.newIdempotencyKey() }) {
    private var request: Any? = null
    private var key: String? = null

    @Synchronized
    fun keyFor(request: Any): String {
        val current = key
        if (current != null && this.request == request) return current
        return generator().also {
            this.request = request
            key = it
        }
    }

    @Synchronized
    fun reset() {
        request = null
        key = null
    }
}

/** Account label for pickers: "Checking •••• 1234 · $1,200.00". */
fun Account.pickerLabel(): String = listOfNotNull(
    name ?: type ?: "#$id",
    TransactionVisuals.maskAccountNumber(accountNumber).takeIf { it.isNotBlank() },
).joinToString(" ") + (balance?.let { " · " + MoneyFormat.format(it) } ?: "")
