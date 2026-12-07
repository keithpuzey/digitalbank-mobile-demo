package xyz.digitalbank.demo.ui.more

import android.content.Context
import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.core.view.isVisible
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import xyz.digitalbank.demo.R
import xyz.digitalbank.demo.data.model.LoanAccount
import xyz.digitalbank.demo.data.model.LoanApplication
import xyz.digitalbank.demo.databinding.LoansApplicationItemBinding
import xyz.digitalbank.demo.databinding.LoansLoanItemBinding
import xyz.digitalbank.demo.ui.common.Dates
import xyz.digitalbank.demo.ui.common.MoneyFormat
import java.math.BigDecimal
import java.math.RoundingMode

/** "7.99" style number without trailing zeros (rates, DTI, percent). */
internal fun BigDecimal.plain(maxScale: Int = 2): String =
    setScale(maxScale, RoundingMode.HALF_UP).stripTrailingZeros().let { if (it.scale() < 0) it.setScale(0) else it }.toPlainString()

internal fun Context.rateText(rate: BigDecimal?): String = rate?.let { getString(R.string.loans_rate_value, it.plain()) }.orEmpty()

/** Display label for an application status (API label when present). */
internal fun applicationStatusLabel(application: LoanApplication): String =
    application.statusLabel ?: application.status?.replace('_', ' ')?.lowercase()?.replaceFirstChar { it.uppercase() }.orEmpty()

class LoanAccountsAdapter(
    private val onPay: (LoanAccount) -> Unit,
) : ListAdapter<LoanAccount, LoanAccountsAdapter.Holder>(LoanDiff) {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
        Holder(LoansLoanItemBinding.inflate(LayoutInflater.from(parent.context), parent, false))

    override fun onBindViewHolder(holder: Holder, position: Int) = holder.bind(getItem(position))

    inner class Holder(private val binding: LoansLoanItemBinding) : RecyclerView.ViewHolder(binding.root) {
        fun bind(loan: LoanAccount) {
            val context = binding.root.context
            val percent = LoanRules.percent(loan.percentPaid)
            binding.loansLoanItemName.text = loan.name
            binding.loansLoanItemNumber.text = loan.accountNumber
            binding.loansLoanItemBalance.text = MoneyFormat.format(loan.balance ?: BigDecimal.ZERO)
            binding.loansLoanItemOriginal.text = MoneyFormat.format(loan.originalAmount)
            binding.loansLoanItemRate.text = context.rateText(loan.rate)
            binding.loansLoanItemMonthly.text = MoneyFormat.format(loan.monthlyDue)
            binding.loansLoanItemProgress.progress = percent
            binding.loansLoanItemPercent.text = context.getString(R.string.loans_percent_paid, (loan.percentPaid ?: BigDecimal.ZERO).plain(1))
            val owes = (loan.balance ?: BigDecimal.ZERO).signum() > 0
            binding.loansMakePayment.isVisible = owes
            binding.loansMakePayment.contentDescription = "${context.getString(R.string.loans_make_payment)}, ${loan.name.orEmpty()} ${loan.accountNumber.orEmpty()}"
            binding.loansMakePayment.setOnClickListener { onPay(loan) }
            binding.root.contentDescription = context.getString(
                R.string.loans_loan_description,
                loan.name.orEmpty(),
                loan.accountNumber.orEmpty(),
                binding.loansLoanItemBalance.text,
            )
        }
    }

    private object LoanDiff : DiffUtil.ItemCallback<LoanAccount>() {
        override fun areItemsTheSame(oldItem: LoanAccount, newItem: LoanAccount) = oldItem.id == newItem.id
        override fun areContentsTheSame(oldItem: LoanAccount, newItem: LoanAccount) = oldItem == newItem
    }
}

class LoanApplicationsAdapter(
    private val onClick: (LoanApplication) -> Unit,
) : ListAdapter<LoanApplication, LoanApplicationsAdapter.Holder>(ApplicationDiff) {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
        Holder(LoansApplicationItemBinding.inflate(LayoutInflater.from(parent.context), parent, false))

    override fun onBindViewHolder(holder: Holder, position: Int) = holder.bind(getItem(position))

    inner class Holder(private val binding: LoansApplicationItemBinding) : RecyclerView.ViewHolder(binding.root) {
        fun bind(application: LoanApplication) {
            val context = binding.root.context
            val status = applicationStatusLabel(application)
            binding.loansApplicationItemProduct.text = application.productName ?: application.productCode
            binding.loansApplicationItemStatus.text = status
            LoanRules.applicationTone(application.status).applyPill(binding.loansApplicationItemStatus)
            binding.loansApplicationItemAmount.text =
                context.getString(R.string.loans_application_amount_term, MoneyFormat.format(application.amount), application.termMonths ?: 0)
            binding.loansApplicationItemDate.text = context.getString(R.string.loans_application_date, Dates.formatDate(application.createdDate))
            binding.loansApplicationItemDate.isVisible = !application.createdDate.isNullOrBlank()
            binding.loansApplicationItemDti.text = application.dti?.let { context.getString(R.string.loans_application_dti, it.plain(1)) }
            binding.loansApplicationItemDti.isVisible = application.dti != null
            binding.loansApplicationItemReason.text = application.decisionReason
            binding.loansApplicationItemReason.isVisible = !application.decisionReason.isNullOrBlank()
            binding.root.contentDescription = context.getString(
                R.string.loans_application_description,
                application.productName.orEmpty(),
                application.id?.toString().orEmpty(),
                status,
            )
            binding.root.setOnClickListener { onClick(application) }
        }
    }

    private object ApplicationDiff : DiffUtil.ItemCallback<LoanApplication>() {
        override fun areItemsTheSame(oldItem: LoanApplication, newItem: LoanApplication) = oldItem.id == newItem.id
        override fun areContentsTheSame(oldItem: LoanApplication, newItem: LoanApplication) = oldItem == newItem
    }
}
