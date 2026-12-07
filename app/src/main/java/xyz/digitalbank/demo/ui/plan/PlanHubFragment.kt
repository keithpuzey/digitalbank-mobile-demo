package xyz.digitalbank.demo.ui.plan

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import xyz.digitalbank.demo.R
import xyz.digitalbank.demo.databinding.FragmentPlanHubBinding
import xyz.digitalbank.demo.ui.common.Destination
import xyz.digitalbank.demo.ui.common.Nav
import xyz.digitalbank.demo.ui.common.TitledScreen
import xyz.digitalbank.demo.ui.common.Tone
import xyz.digitalbank.demo.ui.common.bind

/** Plan tab root: goals, budgets & insights, recurring charges, statements (+ the legacy web dashboard). */
class PlanHubFragment : Fragment(), TitledScreen {

    private var _binding: FragmentPlanHubBinding? = null
    private val binding get() = _binding!!

    override val screenTitle: CharSequence get() = getString(R.string.title_plan)

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = FragmentPlanHubBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        val go = { destination: Destination -> { Nav.go(requireActivity(), destination) } }
        binding.planTileGoals.bind(
            getString(R.string.title_goals), getString(R.string.plan_tile_goals_text), R.drawable.ic_flag, Tone.SUCCESS,
            go(Destination.GOALS),
        )
        binding.planTileBudgets.bind(
            getString(R.string.title_budgets), getString(R.string.plan_tile_budgets_text), R.drawable.ic_pie_chart, Tone.INFO,
            go(Destination.BUDGETS),
        )
        binding.planTileRecurring.bind(
            getString(R.string.title_recurring), getString(R.string.plan_tile_recurring_text), R.drawable.ic_autorenew, Tone.WARNING,
            go(Destination.RECURRING),
        )
        binding.planTileStatements.bind(
            getString(R.string.title_statements), getString(R.string.plan_tile_statements_text), R.drawable.ic_description, Tone.PRIMARY,
            go(Destination.STATEMENTS),
        )
        binding.planTileDashboard.bind(
            title = getString(R.string.title_financial_dashboard),
            subtitle = getString(R.string.plan_tile_dashboard_text),
            icon = R.drawable.outline_bar_chart_24,
            tone = Tone.NEUTRAL,
        )
        binding.planTileDashboard.root.setOnClickListener { Nav.go(requireActivity(), Destination.FINANCIAL_DASHBOARD) }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
