package xyz.digitalbank.demo.ui.more

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.core.os.bundleOf
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import xyz.digitalbank.demo.R
import xyz.digitalbank.demo.data.model.LoanApplication
import xyz.digitalbank.demo.databinding.LoansApplicationDetailBinding
import xyz.digitalbank.demo.ui.common.Dates
import xyz.digitalbank.demo.ui.common.EmptySpec
import xyz.digitalbank.demo.ui.common.MoneyFormat
import xyz.digitalbank.demo.ui.common.Nav
import xyz.digitalbank.demo.ui.common.StateView
import xyz.digitalbank.demo.ui.common.TitledScreen
import xyz.digitalbank.demo.ui.common.UiState
import xyz.digitalbank.demo.ui.common.collectWhileStarted

/** Loan application detail (GET api/v1/loans/applications/{id}). Argument: [ARG_APPLICATION_ID] (Long). */
class LoanApplicationDetailFragment : Fragment(), TitledScreen {

    private var _binding: LoansApplicationDetailBinding? = null
    private val binding get() = _binding!!
    private val viewModel: LoanApplicationDetailViewModel by viewModels()
    private lateinit var stateView: StateView

    override val screenTitle: CharSequence get() = getString(R.string.loans_detail_title)

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = LoansApplicationDetailBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        stateView = StateView(binding.loansDetailState, binding.loansDetailRefresh)
        binding.loansDetailRefresh.setOnRefreshListener { viewModel.load() }
        binding.loansDetailViewLoans.setOnClickListener {
            parentFragmentManager.setFragmentResult(LoansFragment.RESULT_SHOW_TAB, bundleOf(LoansFragment.KEY_TAB to LoansViewModel.TAB_MY))
            Nav.back(this)
        }
        collectWhileStarted(viewModel.state) { render(it) }
        collectWhileStarted(MoneyFormat.currency) { viewModel.state.value.dataOrNull?.let(::bind) }
    }

    private fun render(state: UiState<LoanApplication>) {
        binding.loansDetailRefresh.isRefreshing = state is UiState.Content && state.refreshing
        stateView.render(state, EmptySpec(getString(R.string.loans_applications_empty_title)), viewModel::load) { bind(it) }
    }

    private fun bind(application: LoanApplication) {
        val status = applicationStatusLabel(application)
        binding.loansDetailProduct.text = application.productName ?: application.productCode
        binding.loansDetailStatus.text = status
        LoanRules.applicationTone(application.status).applyPill(binding.loansDetailStatus)
        binding.loansDetailNumber.text = application.id?.let { getString(R.string.loans_detail_number, it.toInt()) }
        binding.loansDetailReason.text = application.decisionReason
        binding.loansDetailReason.isVisible = !application.decisionReason.isNullOrBlank()
        row(binding.loansDetailAmount, MoneyFormat.format(application.amount))
        row(binding.loansDetailTerm, application.termMonths?.let { getString(R.string.loans_term_value, it) })
        row(binding.loansDetailRate, application.rate?.let { requireContext().rateText(it) })
        row(binding.loansDetailMonthly, MoneyFormat.format(application.monthlyPayment))
        row(binding.loansDetailDti, application.dti?.let { "${it.plain(1)}%" })
        row(binding.loansDetailApplied, application.createdDate?.let { Dates.formatDate(it) })
        row(binding.loansDetailDecided, application.decidedDate?.let { Dates.formatDate(it) })
        binding.loansDetailViewLoans.isVisible = application.loanAccountId != null
    }

    private fun row(value: TextView, text: String?) {
        value.text = text
        (value.parent as? View)?.isVisible = !text.isNullOrBlank()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    companion object {
        const val ARG_APPLICATION_ID = "applicationId"
    }
}
