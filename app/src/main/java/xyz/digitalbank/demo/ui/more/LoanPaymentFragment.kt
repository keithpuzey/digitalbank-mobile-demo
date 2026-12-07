package xyz.digitalbank.demo.ui.more

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import androidx.core.view.isVisible
import androidx.core.widget.doAfterTextChanged
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import xyz.digitalbank.demo.R
import xyz.digitalbank.demo.data.model.Account
import xyz.digitalbank.demo.data.model.LoanAccount
import xyz.digitalbank.demo.databinding.LoansPaymentFragmentBinding
import xyz.digitalbank.demo.ui.common.EmptySpec
import xyz.digitalbank.demo.ui.common.MoneyFormat
import xyz.digitalbank.demo.ui.common.Nav
import xyz.digitalbank.demo.ui.common.StateView
import xyz.digitalbank.demo.ui.common.TitledScreen
import xyz.digitalbank.demo.ui.common.Tone
import xyz.digitalbank.demo.ui.common.UiState
import xyz.digitalbank.demo.ui.common.collectWhileStarted
import java.math.BigDecimal

/** Make a loan payment (POST api/v1/loans/{id}/payments) from a checking account. Argument: [ARG_LOAN_ID] (Long). */
class LoanPaymentFragment : Fragment(), TitledScreen {

    private var _binding: LoansPaymentFragmentBinding? = null
    private val binding get() = _binding!!
    private val viewModel: LoanPaymentViewModel by viewModels()
    private lateinit var stateView: StateView
    private var accounts: List<Account> = emptyList()

    override val screenTitle: CharSequence get() = getString(R.string.loans_payment_title)

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = LoansPaymentFragmentBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        stateView = StateView(binding.loansPaymentState, binding.loansPaymentRefresh)
        binding.loansPaymentRefresh.setOnRefreshListener { viewModel.load() }
        binding.loansPaymentOption.setOnCheckedChangeListener { _, checkedId ->
            binding.loansPaymentOptionError.isVisible = false
            viewModel.clearError()
            viewModel.option.value = when (checkedId) {
                R.id.loans_payment_monthly -> LoanRules.PaymentOption.MONTHLY
                R.id.loans_payment_payoff -> LoanRules.PaymentOption.PAYOFF
                R.id.loans_payment_other -> LoanRules.PaymentOption.OTHER
                else -> null
            }
        }
        binding.loansPaymentAmount.doAfterTextChanged { binding.loansPaymentAmountLayout.error = null }
        binding.loansPaymentFrom.setOnItemClickListener { _, _, position, _ ->
            viewModel.fromAccountId = accounts.getOrNull(position)?.id
            binding.loansPaymentFromLayout.error = null
        }
        binding.loansPaymentSubmit.setOnClickListener { submit() }
        binding.loansPaymentDone.setOnClickListener { Nav.back(this) }

        collectWhileStarted(viewModel.state) { render(it) }
        collectWhileStarted(viewModel.option) { option ->
            binding.loansPaymentAmountLayout.isVisible = option == LoanRules.PaymentOption.OTHER
        }
        collectWhileStarted(viewModel.submitting) { submitting ->
            binding.loansPaymentSubmit.isEnabled = !submitting
            binding.loansPaymentOption.isEnabled = !submitting
        }
        collectWhileStarted(viewModel.error) { error ->
            binding.loansPaymentError.text = error
            binding.loansPaymentError.isVisible = !error.isNullOrBlank()
        }
        collectWhileStarted(viewModel.result) { result ->
            binding.loansPaymentResult.isVisible = result != null
            binding.loansPaymentForm.isVisible = result == null
            if (result != null) {
                binding.loansPaymentResultMessage.text = result.message
                binding.loansPaymentResultMessage.isVisible = !result.message.isNullOrBlank()
                binding.loansPaymentResultBalance.text =
                    getString(R.string.loans_payment_new_balance, MoneyFormat.format(result.loan?.balance ?: BigDecimal.ZERO))
                Nav.refreshNotificationBadge(activity)
            }
        }
        collectWhileStarted(MoneyFormat.currency) { currency ->
            binding.loansPaymentAmountLayout.prefixText = currency.symbol
            viewModel.state.value.dataOrNull?.let { bind(it) }
            viewModel.result.value?.let { result ->
                binding.loansPaymentResultBalance.text =
                    getString(R.string.loans_payment_new_balance, MoneyFormat.format(result.loan?.balance ?: BigDecimal.ZERO))
            }
        }
    }

    private fun render(state: UiState<LoanPaymentData>) {
        binding.loansPaymentRefresh.isRefreshing = state is UiState.Content && state.refreshing
        stateView.render(
            state,
            empty = EmptySpec(
                title = getString(R.string.loans_payment_not_found),
                icon = R.drawable.ic_account_balance,
                tone = Tone.NEUTRAL,
                actionText = getString(R.string.action_back),
                onAction = { Nav.back(this) },
            ),
            onRetry = viewModel::load,
        ) { bind(it) }
    }

    private fun bind(data: LoanPaymentData) {
        bindLoan(data.loan)
        accounts = data.checkingAccounts
        binding.loansPaymentFrom.setAdapter(
            ArrayAdapter(requireContext(), android.R.layout.simple_list_item_1, accounts.map(::accountLabel)),
        )
        binding.loansPaymentFrom.setText(accounts.firstOrNull { it.id == viewModel.fromAccountId }?.let(::accountLabel).orEmpty(), false)
        binding.loansPaymentFromLayout.helperText = if (accounts.isEmpty()) getString(R.string.loans_error_no_checking) else null
        binding.loansPaymentMonthly.text = getString(R.string.loans_payment_monthly, MoneyFormat.format(data.loan.monthlyDue))
        binding.loansPaymentPayoff.text = getString(R.string.loans_payment_payoff, MoneyFormat.format(data.loan.balance))
        binding.loansPaymentMonthly.isEnabled = (data.loan.monthlyDue ?: BigDecimal.ZERO).signum() > 0
    }

    private fun bindLoan(loan: LoanAccount) {
        binding.loansPaymentLoanName.text = listOfNotNull(loan.name, loan.accountNumber).joinToString(" · ")
        val balance = loan.balance ?: BigDecimal.ZERO
        binding.loansPaymentLoanBalance.text = if (balance.signum() > 0) MoneyFormat.format(balance) else getString(R.string.loans_payment_paid_off)
        binding.loansPaymentLoanProgress.progress = LoanRules.percent(loan.percentPaid)
        binding.loansPaymentLoanMeta.text = listOf(
            getString(R.string.loans_percent_paid, (loan.percentPaid ?: BigDecimal.ZERO).plain(1)),
            "${getString(R.string.loans_monthly_due)} ${MoneyFormat.format(loan.monthlyDue)}",
        ).joinToString(" · ")
    }

    private fun accountLabel(account: Account): String {
        val number = account.accountNumber?.takeLast(4)?.let { " (…$it)" }.orEmpty()
        return "${account.name.orEmpty()}$number · ${MoneyFormat.format(account.balance ?: BigDecimal.ZERO)}"
    }

    private fun submit() {
        val data = viewModel.state.value.dataOrNull ?: return
        val fromId = viewModel.fromAccountId?.takeIf { id -> accounts.any { it.id == id } }
        var valid = true
        if (fromId == null) {
            binding.loansPaymentFromLayout.error =
                getString(if (accounts.isEmpty()) R.string.loans_error_no_checking else R.string.loans_payment_error_account)
            valid = false
        }
        val option = viewModel.option.value
        val amountText = binding.loansPaymentAmount.text?.toString()
        val otherUsd = if (option == LoanRules.PaymentOption.OTHER) MoneyFormat.parseInput(amountText) else null
        when (LoanRules.checkPayment(option, otherUsd, data.loan.balance)) {
            LoanRules.PaymentCheck.OK -> Unit
            LoanRules.PaymentCheck.NO_OPTION -> {
                binding.loansPaymentOptionError.isVisible = true
                valid = false
            }
            LoanRules.PaymentCheck.INVALID -> {
                binding.loansPaymentAmountLayout.error = MoneyFormat.validateInput(amountText) ?: getString(R.string.loans_error_amount_invalid)
                valid = false
            }
            LoanRules.PaymentCheck.OVER_BALANCE -> {
                binding.loansPaymentAmountLayout.error =
                    getString(R.string.loans_payment_error_over_balance, MoneyFormat.format(data.loan.balance))
                valid = false
            }
        }
        if (!valid || fromId == null || option == null) return
        viewModel.pay(fromId, option, otherUsd)
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    companion object {
        const val ARG_LOAN_ID = "loanId"
    }
}
