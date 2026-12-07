package xyz.digitalbank.demo.ui.plan

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.os.bundleOf
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.recyclerview.widget.LinearLayoutManager
import xyz.digitalbank.demo.R
import xyz.digitalbank.demo.data.model.RecurringCharge
import xyz.digitalbank.demo.data.model.RecurringSummary
import xyz.digitalbank.demo.databinding.FragmentRecurringBinding
import xyz.digitalbank.demo.ui.common.EmptySpec
import xyz.digitalbank.demo.ui.common.MoneyFormat
import xyz.digitalbank.demo.ui.common.Nav
import xyz.digitalbank.demo.ui.common.StateView
import xyz.digitalbank.demo.ui.common.TitledScreen
import xyz.digitalbank.demo.ui.common.Tone
import xyz.digitalbank.demo.ui.common.UiState
import xyz.digitalbank.demo.ui.common.bind
import xyz.digitalbank.demo.ui.common.collectWhileStarted
import xyz.digitalbank.demo.ui.more.DisputesFragment
import java.math.BigDecimal

/** Recurring charges detected from transactions (GET api/v1/recurring); "Dispute last charge" opens Disputes. */
class RecurringFragment : Fragment(), TitledScreen {

    private var _binding: FragmentRecurringBinding? = null
    private val binding get() = _binding!!
    private val viewModel: RecurringViewModel by viewModels()
    private lateinit var stateView: StateView
    private lateinit var adapter: RecurringAdapter

    override val screenTitle: CharSequence get() = getString(R.string.title_recurring)

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = FragmentRecurringBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        stateView = StateView(binding.recurringState, binding.recurringContent)
        adapter = RecurringAdapter(onDispute = ::dispute)
        binding.recurringList.layoutManager = LinearLayoutManager(requireContext())
        binding.recurringList.adapter = adapter
        binding.recurringRefresh.setOnRefreshListener { viewModel.load() }

        collectWhileStarted(viewModel.state) { render(it) }
        collectWhileStarted(MoneyFormat.currency) {
            viewModel.state.value.dataOrNull?.let(::bindKpis)
            adapter.notifyDataSetChanged()
        }
        collectWhileStarted(viewModel.events) { if (it is PlanEvent.Message) snackbar(it.text) }
    }

    private fun render(state: UiState<RecurringSummary>) {
        binding.recurringRefresh.isRefreshing = state is UiState.Content && state.refreshing
        stateView.render(
            state,
            empty = EmptySpec(
                title = getString(R.string.recurring_empty_title),
                text = getString(R.string.recurring_empty_text),
                icon = R.drawable.ic_autorenew,
                tone = Tone.WARNING,
                actionText = getString(R.string.action_refresh),
                onAction = viewModel::load,
            ),
            onRetry = viewModel::load,
        ) { summary ->
            bindKpis(summary)
            adapter.submitList(summary.charges.orEmpty())
        }
    }

    private fun bindKpis(summary: RecurringSummary) {
        val increases = summary.priceIncreaseCount ?: 0
        binding.recurringMonthlyTotal.bind(
            label = getString(R.string.recurring_kpi_monthly),
            value = MoneyFormat.format(summary.monthlyTotal ?: BigDecimal.ZERO),
            icon = R.drawable.ic_autorenew,
            tone = Tone.PRIMARY,
            sub = getString(R.string.recurring_kpi_annual, MoneyFormat.format(summary.annualTotal ?: BigDecimal.ZERO)),
        )
        binding.recurringActiveCount.bind(
            getString(R.string.recurring_kpi_active), (summary.activeCount ?: 0).toString(), R.drawable.ic_check, Tone.INFO,
        )
        binding.recurringPriceIncreases.bind(
            getString(R.string.recurring_kpi_increases), increases.toString(), R.drawable.ic_trending_up,
            if (increases > 0) Tone.DANGER else Tone.NEUTRAL,
        )
    }

    private fun dispute(charge: RecurringCharge) {
        val id = charge.lastTransactionId ?: return
        Nav.open(requireActivity(), DisputesFragment().apply { arguments = bundleOf("transactionId" to id) })
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
