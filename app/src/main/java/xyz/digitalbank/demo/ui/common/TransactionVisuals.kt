package xyz.digitalbank.demo.ui.common

import androidx.annotation.DrawableRes
import xyz.digitalbank.demo.R
import java.math.BigDecimal
import java.util.Locale

/** Icon + tone for transaction rows and account cards (shared so screens look consistent). */
object TransactionVisuals {

    @DrawableRes
    fun accountIcon(category: String?): Int = when (category?.uppercase(Locale.ROOT)) {
        "SAV" -> R.drawable.outline_savings_24
        "LON" -> R.drawable.ic_account_balance
        else -> R.drawable.ic_wallet
    }

    fun accountTone(category: String?): Tone = when (category?.uppercase(Locale.ROOT)) {
        "SAV" -> Tone.SUCCESS
        "LON" -> Tone.WARNING
        else -> Tone.PRIMARY
    }

    @DrawableRes
    fun transactionIcon(amount: BigDecimal?, typeCode: String? = null): Int = when {
        typeCode.equals("XFR", ignoreCase = true) -> R.drawable.ic_swap_horiz
        amount != null && amount.signum() > 0 -> R.drawable.ic_arrow_downward
        else -> R.drawable.ic_arrow_upward
    }

    fun transactionTone(amount: BigDecimal?): Tone =
        if (amount != null && amount.signum() > 0) Tone.SUCCESS else Tone.NEUTRAL

    /** "•••• 1234" from an account number. */
    fun maskAccountNumber(number: String?): String {
        val digits = number?.filter { it.isLetterOrDigit() }.orEmpty()
        return if (digits.length <= 4) digits else "•••• " + digits.takeLast(4)
    }
}
