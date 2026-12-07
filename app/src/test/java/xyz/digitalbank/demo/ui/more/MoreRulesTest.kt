package xyz.digitalbank.demo.ui.more

import org.testng.Assert.assertEquals
import org.testng.Assert.assertFalse
import org.testng.Assert.assertNotEquals
import org.testng.Assert.assertNull
import org.testng.Assert.assertTrue
import org.testng.annotations.Test
import xyz.digitalbank.demo.data.model.LoanPaymentRequest
import xyz.digitalbank.demo.data.model.LoanProduct
import xyz.digitalbank.demo.data.model.TransactionSummary
import xyz.digitalbank.demo.ui.common.DisplayCurrency
import xyz.digitalbank.demo.ui.common.Tone
import java.math.BigDecimal

class MoreRulesTest {

    private val personal = LoanProduct(
        code = "PLN", minAmount = BigDecimal("1000"), maxAmount = BigDecimal("50000"),
        minTerm = 12, maxTerm = 60, defaultTerm = 36,
    )
    private val mortgage = LoanProduct(code = "MRG", minAmount = BigDecimal("50000"), maxAmount = BigDecimal("1000000"), minTerm = 120, maxTerm = 360)
    private val eur = DisplayCurrency("EUR", "€", "Euro", "eu", 2, BigDecimal("0.92"))

    @Test
    fun cardStatusMapsToToneAndLiveness() {
        assertEquals(CardRules.tone("ACTIVE"), Tone.SUCCESS)
        assertEquals(CardRules.tone("frozen"), Tone.INFO)
        assertEquals(CardRules.tone("REPLACED"), Tone.NEUTRAL)
        assertEquals(CardRules.tone("CANCELLED"), Tone.NEUTRAL)
        assertTrue(CardRules.isLive("ACTIVE"))
        assertTrue(CardRules.isLive("FROZEN"))
        assertFalse(CardRules.isLive("REPLACED"))
        assertFalse(CardRules.isLive("CANCELLED"))
        assertFalse(CardRules.isLive(null))
    }

    @Test
    fun loanAmountMustBeWithinProductRange() {
        assertEquals(LoanRules.checkAmount(BigDecimal("1000"), personal), LoanRules.AmountCheck.OK)
        assertEquals(LoanRules.checkAmount(BigDecimal("50000"), personal), LoanRules.AmountCheck.OK)
        assertEquals(LoanRules.checkAmount(BigDecimal("999.99"), personal), LoanRules.AmountCheck.TOO_LOW)
        assertEquals(LoanRules.checkAmount(BigDecimal("50000.01"), personal), LoanRules.AmountCheck.TOO_HIGH)
        assertEquals(LoanRules.checkAmount(null, personal), LoanRules.AmountCheck.INVALID)
        assertEquals(LoanRules.checkAmount(BigDecimal.ZERO, personal), LoanRules.AmountCheck.INVALID)
    }

    @Test
    fun loanTermIsValidatedClampedAndStepped() {
        assertTrue(LoanRules.isTermValid(12, personal))
        assertTrue(LoanRules.isTermValid(60, personal))
        assertFalse(LoanRules.isTermValid(61, personal))
        assertFalse(LoanRules.isTermValid(null, personal))
        assertEquals(LoanRules.clampTerm(null, personal), 36)
        assertEquals(LoanRules.clampTerm(6, personal), 12)
        assertEquals(LoanRules.clampTerm(100, personal), 60)

        assertEquals(LoanRules.stepTerm(36, up = true, product = personal), 37)
        assertEquals(LoanRules.stepTerm(12, up = false, product = personal), 12)
        // Mortgages step in whole years and snap to them.
        assertEquals(LoanRules.stepTerm(300, up = true, product = mortgage), 312)
        assertEquals(LoanRules.stepTerm(305, up = false, product = mortgage), 300)
        assertEquals(LoanRules.stepTerm(360, up = true, product = mortgage), 360)
    }

    @Test
    fun monthlyDebtsAcceptZeroAndConvertToUsd() {
        assertEquals(LoanRules.parseNonNegative("0", eur), BigDecimal("0.00"))
        assertEquals(LoanRules.parseNonNegative("0.00", eur), BigDecimal("0.00"))
        assertEquals(LoanRules.parseNonNegative("92", eur), BigDecimal("100.00"))
        assertNull(LoanRules.parseNonNegative("", eur))
        assertNull(LoanRules.parseNonNegative("abc", eur))
        assertNull(LoanRules.parseNonNegative("-5", eur))
    }

    @Test
    fun loanPaymentValidation() {
        val balance = BigDecimal("500.00")
        assertEquals(LoanRules.checkPayment(null, null, balance), LoanRules.PaymentCheck.NO_OPTION)
        assertEquals(LoanRules.checkPayment(LoanRules.PaymentOption.MONTHLY, null, balance), LoanRules.PaymentCheck.OK)
        assertEquals(LoanRules.checkPayment(LoanRules.PaymentOption.PAYOFF, null, balance), LoanRules.PaymentCheck.OK)
        assertEquals(LoanRules.checkPayment(LoanRules.PaymentOption.OTHER, null, balance), LoanRules.PaymentCheck.INVALID)
        assertEquals(LoanRules.checkPayment(LoanRules.PaymentOption.OTHER, BigDecimal("500.01"), balance), LoanRules.PaymentCheck.OVER_BALANCE)
        assertEquals(LoanRules.checkPayment(LoanRules.PaymentOption.OTHER, BigDecimal("500.00"), balance), LoanRules.PaymentCheck.OK)
    }

    @Test
    fun loanApplicationStatusTones() {
        assertEquals(LoanRules.applicationTone("FUNDED"), Tone.SUCCESS)
        assertEquals(LoanRules.applicationTone("PENDING_REVIEW"), Tone.WARNING)
        assertEquals(LoanRules.applicationTone("DECLINED"), Tone.DANGER)
    }

    @Test
    fun idempotencyKeyIsReusedOnlyForTheSameRequest() {
        var counter = 0
        val keys = IdempotencyKeys { "key-${++counter}" }
        assertEquals(keys.keyFor(LoanPaymentRequest(4, preset = "MONTHLY")), "key-1")
        assertEquals(keys.keyFor(LoanPaymentRequest(4, preset = "MONTHLY")), "key-1")
        assertEquals(keys.keyFor(LoanPaymentRequest(4, amount = BigDecimal("25"))), "key-2")
        keys.reset()
        assertNotEquals(keys.keyFor(LoanPaymentRequest(4, amount = BigDecimal("25"))), "key-2")
    }

    @Test
    fun disputeStatusTonesAndWithdraw() {
        assertEquals(DisputeRules.tone("SUBMITTED"), Tone.WARNING)
        assertEquals(DisputeRules.tone("REFUNDED"), Tone.SUCCESS)
        assertEquals(DisputeRules.tone("REJECTED"), Tone.DANGER)
        assertEquals(DisputeRules.tone("WITHDRAWN"), Tone.NEUTRAL)
        assertTrue(DisputeRules.canWithdraw("SUBMITTED"))
        assertFalse(DisputeRules.canWithdraw("REFUNDED"))
    }

    @Test
    fun otherReasonRequiresDetails() {
        assertEquals(DisputeRules.checkDetails("OTHER", "  "), DisputeRules.DetailsCheck.REQUIRED)
        assertEquals(DisputeRules.checkDetails("OTHER", "Card was skimmed"), DisputeRules.DetailsCheck.OK)
        assertEquals(DisputeRules.checkDetails("DUPLICATE", null), DisputeRules.DetailsCheck.OK)
        assertEquals(DisputeRules.checkDetails("DUPLICATE", "x".repeat(501)), DisputeRules.DetailsCheck.TOO_LONG)
        assertEquals(DisputeRules.checkDetails("OTHER", "x".repeat(500)), DisputeRules.DetailsCheck.OK)
    }

    @Test
    fun preselectsAnEligibleTransactionOrFlagsIt() {
        val eligible = listOf(TransactionSummary(id = 68, description = "Netflix"), TransactionSummary(id = 70))
        assertEquals(DisputeRules.preselect(eligible, null), DisputeRules.Preselect.None)
        assertEquals(DisputeRules.preselect(eligible, 68), DisputeRules.Preselect.Found(eligible[0]))
        assertEquals(DisputeRules.preselect(eligible, 99), DisputeRules.Preselect.NotEligible)
        assertEquals(DisputeRules.preselect(emptyList(), 68), DisputeRules.Preselect.NotEligible)
    }

    @Test
    fun transactionIdArgumentAcceptsLongIntAndString() {
        assertEquals(DisputeRules.transactionIdArg(68L), 68L)
        assertEquals(DisputeRules.transactionIdArg(68), 68L)
        assertEquals(DisputeRules.transactionIdArg(" 68 "), 68L)
        assertNull(DisputeRules.transactionIdArg(null))
        assertNull(DisputeRules.transactionIdArg("abc"))
        assertNull(DisputeRules.transactionIdArg(0L))
    }
}
