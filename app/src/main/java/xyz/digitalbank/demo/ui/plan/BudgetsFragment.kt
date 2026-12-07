package xyz.digitalbank.demo.ui.plan

import android.content.res.ColorStateList
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.recyclerview.widget.LinearLayoutManager
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import xyz.digitalbank.demo.R
import xyz.digitalbank.demo.data.model.Budget
import xyz.digitalbank.demo.data.model.BudgetCategory
import xyz.digitalbank.demo.data.model.Insights
import xyz.digitalbank.demo.databinding.BudgetsCategoryRowBinding
import xyz.digitalbank.demo.databinding.BudgetsDialogBinding
import xyz.digitalbank.demo.databinding.BudgetsMerchantRowBinding
import xyz.digitalbank.demo.databinding.FragmentBudgetsBinding
import xyz.digitalbank.demo.ui.common.Dates
import xyz.digitalbank.demo.ui.common.EmptySpec
import xyz.digitalbank.demo.ui.common.MoneyFormat
import xyz.digitalbank.demo.ui.common.StateView
import xyz.digitalbank.demo.ui.common.TitledScreen
import xyz.digitalbank.demo.ui.common.Tone
import xyz.digitalbank.demo.ui.common.UiState
import xyz.digitalbank.demo.ui.common.bind
import xyz.digitalbank.demo.ui.common.bindEmpty
import xyz.digitalbank.demo.ui.common.collectWhileStarted
import java.math.BigDecimal

/** Budgets & insights for a month: KPIs, budgets (add/edit/delete), category donut, 6-month trend, top merchants. */
class BudgetsFragment : Fragment(), TitledScreen {

    private var _binding: FragmentBudgetsBinding? = null
    private val binding get() = _binding!!
    private val viewModel: BudgetsViewModel by viewModels()
    private lateinit var stateView: StateView
    private lateinit var adapter: BudgetsAdapter

    private var form: FormDialog? = null
    private var addForm: (() -> Unit)? = null

    override val screenTitle: CharSequence get() = getString(R.string.title_budgets)

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = FragmentBudgetsBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        stateView = StateView(binding.budgetsState, binding.budgetsContent)
        adapter = BudgetsAdapter(onEdit = { openForm(it) }, onDelete = ::confirmDelete)
        binding.budgetsList.layoutManager = LinearLayoutManager(requireContext())
        binding.budgetsList.adapter = adapter
        binding.budgetsListEmpty.bindEmpty(
            EmptySpec(
                title = getString(R.string.budgets_list_empty_title),
                text = getString(R.string.budgets_list_empty_text),
                icon = R.drawable.ic_pie_chart,
                tone = Tone.INFO,
            ),
        )
        binding.budgetsRefresh.setOnRefreshListener { viewModel.load() }
        binding.budgetsAddButton.setOnClickListener { openForm(null) }

        collectWhileStarted(viewModel.state) { render(it) }
        collectWhileStarted(viewModel.months) { bindMonths() }
        collectWhileStarted(viewModel.selectedMonth) { bindMonths() }
        collectWhileStarted(viewModel.categories) { addForm?.invoke() }
        collectWhileStarted(MoneyFormat.currency) {
            viewModel.state.value.dataOrNull?.let(::bindInsights)
        }
        collectWhileStarted(viewModel.submission) { form?.render(it) }
        collectWhileStarted(viewModel.events) { event ->
            when (event) {
                is PlanEvent.Message -> snackbar(event.text)
                is PlanEvent.FormDone -> {
                    closeForm()
                    snackbar(event.text)
                }
                is PlanEvent.GoalReached -> Unit
            }
        }
    }

    private fun bindMonths() {
        val months = viewModel.months.value
        val selected = viewModel.selectedMonth.value
        binding.budgetsMonthSelector.setOptions(months.map { Dates.formatMonth(it, long = true) }, months.indexOf(selected)) { index ->
            viewModel.selectMonth(months[index])
        }
        if (selected != null && selected !in months) {
            binding.budgetsMonthSelector.setText(Dates.formatMonth(selected, long = true), false)
        }
    }

    private fun render(state: UiState<Insights>) {
        binding.budgetsRefresh.isRefreshing = state is UiState.Content && state.refreshing
        stateView.render(
            state,
            empty = EmptySpec(getString(R.string.budgets_list_empty_title), icon = R.drawable.ic_pie_chart, tone = Tone.INFO),
            onRetry = viewModel::load,
        ) { bindInsights(it) }
    }

    private fun bindInsights(insights: Insights) {
        val budgets = insights.budgets.orEmpty()
        val over = budgets.count { PlanRules.isOver(it) }
        val onTrack = budgets.size - over
        val net = insights.netCashFlow ?: BigDecimal.ZERO

        binding.budgetsKpiSpent.bind(
            getString(R.string.budgets_kpi_spent), MoneyFormat.format(insights.totalSpent ?: BigDecimal.ZERO),
            R.drawable.ic_arrow_upward, Tone.DANGER,
            insights.transactionCount?.let { getString(R.string.budgets_kpi_transactions, it) },
        )
        binding.budgetsKpiIncome.bind(
            getString(R.string.budgets_kpi_income), MoneyFormat.format(insights.totalIncome ?: BigDecimal.ZERO),
            R.drawable.ic_arrow_downward, Tone.SUCCESS,
        )
        binding.budgetsKpiNet.bind(
            getString(R.string.budgets_kpi_net), MoneyFormat.formatSigned(net), R.drawable.ic_trending_up,
            if (net.signum() < 0) Tone.DANGER else Tone.SUCCESS,
        )
        if (budgets.isEmpty()) {
            binding.budgetsKpiStatus.bind(getString(R.string.budgets_kpi_status), getString(R.string.budgets_kpi_none), R.drawable.ic_pie_chart, Tone.NEUTRAL)
        } else {
            binding.budgetsKpiStatus.bind(
                getString(R.string.budgets_kpi_status), getString(R.string.budgets_kpi_status_value, onTrack),
                R.drawable.ic_pie_chart, if (over > 0) Tone.WARNING else Tone.SUCCESS,
                getString(R.string.budgets_kpi_status_sub, over),
            )
        }

        adapter.submitList(budgets)
        adapter.notifyDataSetChanged()
        binding.budgetsList.isVisible = budgets.isNotEmpty()
        binding.budgetsListEmpty.root.isVisible = budgets.isEmpty()

        bindCategories(insights)
        PlanCharts.bindTrend(
            binding.budgetsTrendChart, insights.trend.orEmpty(),
            getString(R.string.budgets_trend_spending), getString(R.string.budgets_trend_income), getString(R.string.budgets_trend_empty),
        )
        bindMerchants(insights)
    }

    private fun bindCategories(insights: Insights) {
        val categories = insights.spendingByCategory.orEmpty().filter { (it.amount?.signum() ?: 0) > 0 }.sortedByDescending { it.amount }
        val hasData = categories.isNotEmpty()
        binding.budgetsCategoryChart.isVisible = hasData
        binding.budgetsCategoryEmpty.isVisible = !hasData
        binding.budgetsCategoryList.removeAllViews()
        if (!hasData) return
        val total = categories.fold(BigDecimal.ZERO) { sum, c -> sum + (c.amount ?: BigDecimal.ZERO) }
        PlanCharts.bindDonut(binding.budgetsCategoryChart, categories, total)
        categories.forEachIndexed { index, category ->
            val row = BudgetsCategoryRowBinding.inflate(layoutInflater, binding.budgetsCategoryList, true)
            val share = PlanRules.progress(PlanRules.percentOf(category.amount, total))
            row.budgetsCategoryColor.backgroundTintList = ColorStateList.valueOf(PlanCharts.color(requireContext(), index))
            row.budgetsCategoryName.text = category.name
            row.budgetsCategoryCount.text = getString(R.string.budgets_category_count, category.count ?: 0, share)
            row.budgetsCategoryAmount.text = MoneyFormat.format(category.amount)
            row.root.contentDescription = "${category.name}, ${row.budgetsCategoryAmount.text}, ${row.budgetsCategoryCount.text}"
        }
    }

    private fun bindMerchants(insights: Insights) {
        val merchants = insights.topMerchants.orEmpty()
        binding.budgetsMerchantsList.removeAllViews()
        binding.budgetsMerchantsEmpty.isVisible = merchants.isEmpty()
        merchants.forEachIndexed { index, merchant ->
            val row = BudgetsMerchantRowBinding.inflate(layoutInflater, binding.budgetsMerchantsList, true)
            val count = merchant.count ?: 0
            row.budgetsMerchantRank.text = (index + 1).toString()
            row.budgetsMerchantName.text = merchant.name
            row.budgetsMerchantCount.text = resources.getQuantityString(R.plurals.budgets_merchant_count, count, count)
            row.budgetsMerchantAmount.text = MoneyFormat.format(merchant.amount)
            row.root.contentDescription = "${merchant.name}, ${row.budgetsMerchantAmount.text}, ${row.budgetsMerchantCount.text}"
        }
    }

    /** Add ([budget] = null) or edit a budget's monthly limit. */
    private fun openForm(budget: Budget?) {
        viewModel.resetSubmission()
        val b = BudgetsDialogBinding.inflate(layoutInflater)
        var selected: BudgetCategory? = budget?.let { BudgetCategory(it.categoryCode, it.categoryName) }
        b.budgetsLimitLayout.prefixText = MoneyFormat.current.symbol

        if (budget != null) {
            b.budgetsDialogTitle.text = getString(R.string.budgets_edit_title, budget.categoryName.orEmpty())
            b.budgetsCategoryLayout.isVisible = false
            budget.limit?.let { b.budgetsLimitInput.setText(MoneyFormat.toInputText(it)) }
        } else {
            viewModel.ensureCategories()
            b.budgetsDialogTitle.text = getString(R.string.budgets_add_title)
        }

        val dialog = showForm(b.root)
        form = FormDialog(dialog, b.budgetsDialogSubmit, b.budgetsDialogError, listOf(b.budgetsCategoryLayout, b.budgetsLimitLayout))

        if (budget == null) {
            val bindCategories = {
                val options = PlanRules.availableBudgetCategories(viewModel.categories.value, viewModel.budgets)
                b.budgetsCategoryInput.setOptions(options.map { it.name ?: it.code.orEmpty() }, options.indexOfFirst { it.code == selected?.code }) {
                    selected = options[it]
                    b.budgetsCategoryLayout.setErrorOrNull(null)
                }
                if (options.isEmpty() && viewModel.categories.value.isNotEmpty()) {
                    form?.showError(getString(R.string.budgets_all_categories_used))
                    b.budgetsDialogSubmit.isEnabled = false
                }
            }
            addForm = bindCategories
            bindCategories()
        }
        dialog.setOnDismissListener {
            if (form?.dialog === dialog) form = null
            addForm = null
        }
        b.budgetsDialogCancel.setOnClickListener { dialog.dismiss() }
        b.budgetsDialogSubmit.setOnClickListener {
            val category = selected
            b.budgetsCategoryLayout.setErrorOrNull(if (category?.code == null) getString(R.string.budgets_error_category) else null)
            val text = b.budgetsLimitInput.text?.toString()
            val error = MoneyFormat.validateInput(text)
            b.budgetsLimitLayout.setErrorOrNull(error)
            val usd = MoneyFormat.parseInput(text)
            val code = category?.code
            if (code == null || usd == null) return@setOnClickListener
            viewModel.saveBudget(code, category.name ?: code, usd)
        }
    }

    private fun confirmDelete(budget: Budget) {
        MaterialAlertDialogBuilder(requireContext())
            .setTitle(getString(R.string.budgets_delete_title, budget.categoryName.orEmpty()))
            .setMessage(R.string.budgets_delete_message)
            .setNegativeButton(R.string.action_cancel, null)
            .setPositiveButton(R.string.action_delete) { _, _ -> viewModel.deleteBudget(budget) }
            .show()
    }

    private fun closeForm() {
        form?.dialog?.dismiss()
        form = null
        addForm = null
    }

    override fun onDestroyView() {
        closeForm()
        super.onDestroyView()
        _binding = null
    }
}
