package xyz.digitalbank.demo.ui.pay

import org.testng.Assert.assertEquals
import org.testng.Assert.assertFalse
import org.testng.Assert.assertNotEquals
import org.testng.Assert.assertTrue
import org.testng.annotations.Test
import xyz.digitalbank.demo.data.model.P2pRequest
import xyz.digitalbank.demo.ui.common.DisplayCurrency
import java.math.BigDecimal
import java.time.LocalDate

class PayFormsTest {

    private val eur = DisplayCurrency("EUR", "€", "Euro", "eu", 2, BigDecimal("0.92"))
    private val usd = DisplayCurrency.USD
    private val today = LocalDate.of(2026, 12, 7)

    private fun <T> errorsOf(result: Validated<T>): Map<PayField, FieldError> = (result as Validated.Invalid).errors

    @Test
    fun sendMoneyRequiresAccountValidEmailAndPositiveAmount() {
        val errors = errorsOf(SendMoneyInput(null, "not-an-email", "0", null).validate(usd))
        assertEquals(errors[PayField.FROM_ACCOUNT], FieldError.Required)
        assertEquals(errors[PayField.RECIPIENT], FieldError.InvalidEmail)
        assertTrue(errors[PayField.AMOUNT] is FieldError.Amount)

        assertEquals(errorsOf(SendMoneyInput(4, " ", "", null).validate(usd))[PayField.RECIPIENT], FieldError.Required)
        assertEquals(errorsOf(SendMoneyInput(4, "a@b.io", "", null).validate(usd))[PayField.AMOUNT], FieldError.Required)
        assertTrue(errorsOf(SendMoneyInput(4, "a@b.io", "1.005", null).validate(usd))[PayField.AMOUNT] is FieldError.Amount)
        assertEquals(errorsOf(SendMoneyInput(4, "a@b.io", "1", "x".repeat(141)).validate(usd))[PayField.MEMO], FieldError.MemoTooLong)
    }

    @Test
    fun sendMoneyBuildsUsdRequestFromDisplayCurrency() {
        val result = SendMoneyInput(4, " nsmith@demo.io ", "92.00", "  ").validate(eur)
        assertEquals((result as Validated.Valid).value, P2pRequest(4, "nsmith@demo.io", BigDecimal("100.00"), null))
    }

    @Test
    fun billPayButtonSaysPayNowOnlyForOneTimePaymentToday() {
        assertTrue(BillPayRules.isPayNow(today, "ONCE", today))
        assertFalse(BillPayRules.isPayNow(today.plusDays(1), "ONCE", today))
        assertFalse(BillPayRules.isPayNow(today, "MONTHLY", today))
    }

    @Test
    fun billPayDateMustBeWithinNextYear() {
        fun dateError(date: LocalDate) =
            errorsOf(BillPaymentInput(1, 2, "", date, "ONCE", null).validate(usd, today))[PayField.DATE]
        assertEquals(dateError(today.minusDays(1)), FieldError.DateOutOfRange)
        assertEquals(dateError(today.plusDays(366)), FieldError.DateOutOfRange)
        assertEquals(dateError(today.plusDays(365)), null)

        val valid = BillPaymentInput(1, 2, "79.99", today.plusDays(30), "MONTHLY", " Dec ").validate(usd, today) as Validated.Valid
        assertEquals(valid.value.paymentDate, "2027-01-06")
        assertEquals(valid.value.amount, BigDecimal("79.99"))
        assertEquals(valid.value.memo, "Dec")
    }

    @Test
    fun payeeReferenceAllowsFourToThirtyLettersDigitsOrDashes() {
        assertEquals(PayValidation.payeeReference("8155-2210-0044"), null)
        assertEquals(PayValidation.payeeReference("abc"), FieldError.InvalidReference)
        assertEquals(PayValidation.payeeReference("a".repeat(31)), FieldError.InvalidReference)
        assertEquals(PayValidation.payeeReference("12 34"), FieldError.InvalidReference)
        val valid = PayeeInput("Xfinity", "8155-2210-0044", null).validate() as Validated.Valid
        assertEquals(valid.value.categoryCode, "BIL")
    }

    @Test
    fun transferNeedsTwoDifferentAccounts() {
        assertEquals(errorsOf(TransferInput(4, 4, "10").validate(usd))[PayField.TO_ACCOUNT], FieldError.SameAccount)
        assertEquals(errorsOf(TransferInput(4, null, "10").validate(usd))[PayField.TO_ACCOUNT], FieldError.Required)
        val valid = TransferInput(4, 5, "9.20").validate(eur) as Validated.Valid
        assertEquals(valid.value, TransferInput.Request(4, 5, BigDecimal("10.00")))
    }

    @Test
    fun idempotencyKeyIsReusedForRetriesAndRenewedForNewActions() {
        var counter = 0
        val keys = IdempotencyKeys { "key-${++counter}" }
        val request = P2pRequest(4, "a@b.io", BigDecimal("25.00"), "Lunch")

        val first = keys.keyFor(request)
        assertEquals(keys.keyFor(request.copy()), first)
        val changed = keys.keyFor(request.copy(amount = BigDecimal("26.00")))
        assertNotEquals(changed, first)
        keys.reset()
        assertNotEquals(keys.keyFor(request.copy(amount = BigDecimal("26.00"))), changed)
    }

    @Test
    fun p2pAmountsAreSignedByDirection() {
        assertEquals(P2pRules.signedAmount("SENT", BigDecimal("25.00")), BigDecimal("-25.00"))
        assertEquals(P2pRules.signedAmount("RECEIVED", BigDecimal("25.00")), BigDecimal("25.00"))
        assertEquals(P2pRules.signedAmount("received", BigDecimal("-25.00")), BigDecimal("25.00"))
    }
}
