package xyz.digitalbank.demo.ui.plan

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.appcompat.app.AlertDialog
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.recyclerview.widget.LinearLayoutManager
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import xyz.digitalbank.demo.R
import xyz.digitalbank.demo.data.BankRepository
import xyz.digitalbank.demo.data.model.Account
import xyz.digitalbank.demo.data.model.Goal
import xyz.digitalbank.demo.databinding.FragmentGoalsBinding
import xyz.digitalbank.demo.databinding.GoalsDialogMoveBinding
import xyz.digitalbank.demo.databinding.GoalsDialogNewBinding
import xyz.digitalbank.demo.ui.common.EmptySpec
import xyz.digitalbank.demo.ui.common.MoneyFormat
import xyz.digitalbank.demo.ui.common.StateView
import xyz.digitalbank.demo.ui.common.TitledScreen
import xyz.digitalbank.demo.ui.common.Tone
import xyz.digitalbank.demo.ui.common.UiState
import xyz.digitalbank.demo.ui.common.bind
import xyz.digitalbank.demo.ui.common.collectWhileStarted
import java.math.BigDecimal

/** Savings goals: KPIs, goal cards, create / add money / withdraw / delete (api/v1/goals). */
class GoalsFragment : Fragment(), TitledScreen {

    private var _binding: FragmentGoalsBinding? = null
    private val binding get() = _binding!!
    private val viewModel: GoalsViewModel by viewModels()
    private lateinit var stateView: StateView
    private lateinit var adapter: GoalsAdapter

    private var form: FormDialog? = null
    private var newGoalForm: NewGoalForm? = null

    override val screenTitle: CharSequence get() = getString(R.string.title_goals)

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = FragmentGoalsBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        stateView = StateView(binding.goalsState, binding.goalsContent)
        adapter = GoalsAdapter(
            onAddMoney = { openMoveForm(it, withdraw = false) },
            onWithdraw = { openMoveForm(it, withdraw = true) },
            onDelete = ::confirmDelete,
        )
        binding.goalsList.layoutManager = LinearLayoutManager(requireContext())
        binding.goalsList.adapter = adapter
        binding.goalsRefresh.setOnRefreshListener { viewModel.load() }
        binding.goalsNewButton.setOnClickListener { openNewGoalForm() }

        collectWhileStarted(viewModel.state) { render(it) }
        collectWhileStarted(MoneyFormat.currency) {
            viewModel.state.value.dataOrNull?.let(::bindKpis)
            adapter.notifyDataSetChanged()
        }
        collectWhileStarted(viewModel.submission) { form?.render(it) }
        collectWhileStarted(viewModel.icons) { newGoalForm?.bindOptions() }
        collectWhileStarted(viewModel.accounts) { newGoalForm?.bindOptions() }
        collectWhileStarted(viewModel.events) { event ->
            when (event) {
                is PlanEvent.Message -> snackbar(event.text)
                is PlanEvent.FormDone -> {
                    closeForm()
                    snackbar(event.text)
                }
                is PlanEvent.GoalReached -> {
                    closeForm()
                    celebrate(event.goal)
                }
            }
        }
    }

    private fun render(state: UiState<GoalsData>) {
        binding.goalsRefresh.isRefreshing = state is UiState.Content && state.refreshing
        stateView.render(
            state,
            empty = EmptySpec(
                title = getString(R.string.goals_empty_title),
                text = getString(R.string.goals_empty_text),
                icon = R.drawable.ic_flag,
                tone = Tone.SUCCESS,
                actionText = getString(R.string.goals_new_button),
                onAction = ::openNewGoalForm,
            ),
            onRetry = viewModel::load,
        ) { data ->
            bindKpis(data)
            adapter.submitList(data.goals)
        }
        if (state is UiState.Empty) adapter.submitList(emptyList())
    }

    private fun bindKpis(data: GoalsData) {
        binding.goalsKpiSaved.bind(
            label = getString(R.string.goals_kpi_saved),
            value = MoneyFormat.format(data.totalSaved),
            icon = R.drawable.outline_savings_24,
            tone = Tone.SUCCESS,
            sub = getString(R.string.goals_kpi_saved_sub, MoneyFormat.format(data.totalTarget)),
        )
        binding.goalsKpiActive.bind(getString(R.string.goals_kpi_active), data.activeCount.toString(), R.drawable.ic_flag, Tone.PRIMARY)
        binding.goalsKpiCompleted.bind(getString(R.string.goals_kpi_completed), data.completedCount.toString(), R.drawable.ic_check, Tone.SUCCESS)
    }

    // ---- New goal ----

    private fun openNewGoalForm() {
        viewModel.resetSubmission()
        viewModel.ensureFormData()
        val b = GoalsDialogNewBinding.inflate(layoutInflater)
        val newForm = NewGoalForm(b)
        val dialog = showForm(b.root)
        newGoalForm = newForm
        form = FormDialog(
            dialog, b.goalsCreateSubmit, b.goalsFormError,
            listOf(b.goalsCategoryLayout, b.goalsNameLayout, b.goalsTargetAmountLayout, b.goalsTargetDateLayout, b.goalsAccountLayout),
        )
        dialog.setOnDismissListener {
            if (newGoalForm === newForm) newGoalForm = null
            onFormDismissed(dialog)
        }
        newForm.bindOptions()
        b.goalsTargetAmountLayout.prefixText = MoneyFormat.current.symbol
        b.goalsTargetDateLayout.setEndIconOnClickListener {
            pickDate(b.goalsTargetDateLayout, futureOnly = true, tag = "goals_target_date_picker")
        }
        b.goalsCreateCancel.setOnClickListener { dialog.dismiss() }
        b.goalsCreateSubmit.setOnClickListener { newForm.submit() }
    }

    private inner class NewGoalForm(val b: GoalsDialogNewBinding) {
        var icon: String? = null
        var accountId: Long? = null

        fun bindOptions() {
            val icons = viewModel.icons.value.entries.toList()
            b.goalsCategoryInput.setOptions(icons.map { it.value }, icons.indexOfFirst { it.key == icon }) { index ->
                icon = icons[index].key
                b.goalsCategoryLayout.setErrorOrNull(null)
                b.goalsCategoryLayout.setStartIconDrawable(GoalIcon.of(icon).drawable)
            }
            val accounts = viewModel.savingsAccounts
            if (accountId == null && accounts.size == 1) accountId = accounts.first().id
            b.goalsAccountInput.setOptions(
                accounts.map { accountLabel(requireContext(), it) },
                accounts.indexOfFirst { it.id == accountId },
            ) { index ->
                accountId = accounts[index].id
                b.goalsAccountLayout.setErrorOrNull(null)
            }
        }

        fun submit() {
            val iconKey = icon
            b.goalsCategoryLayout.setErrorOrNull(if (iconKey == null) getString(R.string.goals_error_category) else null)

            val name = b.goalsNameInput.text?.toString().orEmpty()
            val nameError = when (PlanRules.validateGoalName(name)) {
                FieldError.REQUIRED -> getString(R.string.goals_error_name_required)
                FieldError.TOO_LONG -> getString(R.string.goals_error_name_long)
                else -> null
            }
            b.goalsNameLayout.setErrorOrNull(nameError)

            val amountText = b.goalsTargetAmount.text?.toString()
            val amountError = MoneyFormat.validateInput(amountText)
            b.goalsTargetAmountLayout.setErrorOrNull(amountError)

            val dateText = b.goalsTargetDate.text?.toString()?.trim()
            val dateError = when (PlanRules.validateTargetDate(dateText)) {
                FieldError.BAD_FORMAT -> getString(R.string.goals_error_date_format)
                FieldError.NOT_IN_FUTURE -> getString(R.string.goals_error_date_past)
                else -> null
            }
            b.goalsTargetDateLayout.setErrorOrNull(dateError)

            val account = accountId
            b.goalsAccountLayout.setErrorOrNull(
                when {
                    account != null -> null
                    viewModel.savingsAccounts.isEmpty() -> getString(R.string.plan_no_accounts_savings)
                    else -> getString(R.string.goals_error_account)
                },
            )

            val targetUsd = MoneyFormat.parseInput(amountText)
            if (iconKey == null || nameError != null || targetUsd == null || dateError != null || account == null) return
            viewModel.createGoal(name, iconKey, targetUsd, dateText, account)
        }
    }

    // ---- Add money / withdraw ----

    private fun openMoveForm(goal: Goal, withdraw: Boolean) {
        viewModel.resetSubmission()
        viewModel.ensureFormData()
        // One idempotency key per user action; reused if the user retries from the same dialog.
        val idempotencyKey = BankRepository.newIdempotencyKey()
        val b = GoalsDialogMoveBinding.inflate(layoutInflater)
        val saved = goal.savedAmount ?: BigDecimal.ZERO
        b.goalsMoveTitle.text = getString(if (withdraw) R.string.goals_withdraw_title else R.string.goals_add_title, goal.name.orEmpty())
        b.goalsMoveSubtitle.text = if (withdraw) {
            getString(R.string.goals_withdraw_subtitle, MoneyFormat.format(saved))
        } else {
            getString(
                R.string.goals_add_subtitle, MoneyFormat.format(saved), MoneyFormat.format(goal.targetAmount ?: BigDecimal.ZERO),
                MoneyFormat.format(goal.remaining ?: BigDecimal.ZERO),
            )
        }
        b.goalsMoveAccountLayout.hint = getString(if (withdraw) R.string.goals_to_account_label else R.string.goals_from_account_label)
        b.goalsMoveAmountLayout.prefixText = MoneyFormat.current.symbol
        b.goalsMoveSubmit.text = getString(if (withdraw) R.string.goals_withdraw_submit else R.string.goals_add_submit)

        val accounts = viewModel.checkingAccounts
        var selected: Account? = accounts.singleOrNull()
        b.goalsMoveAccount.setOptions(accounts.map { accountLabel(requireContext(), it) }, accounts.indexOf(selected)) { index ->
            selected = accounts[index]
            b.goalsMoveAccountLayout.setErrorOrNull(null)
        }

        val dialog = showForm(b.root)
        form = FormDialog(dialog, b.goalsMoveSubmit, b.goalsMoveError, listOf(b.goalsMoveAccountLayout, b.goalsMoveAmountLayout))
        dialog.setOnDismissListener { onFormDismissed(dialog) }
        b.goalsMoveCancel.setOnClickListener { dialog.dismiss() }
        b.goalsMoveSubmit.setOnClickListener {
            val account = selected
            val accountId = account?.id
            b.goalsMoveAccountLayout.setErrorOrNull(
                when {
                    accountId != null -> null
                    accounts.isEmpty() -> getString(R.string.plan_no_accounts_checking)
                    else -> getString(R.string.goals_error_from_account)
                },
            )
            val text = b.goalsMoveAmount.text?.toString()
            val usd = MoneyFormat.parseInput(text)
            val balance = account?.balance
            val amountError = MoneyFormat.validateInput(text) ?: when {
                usd == null -> null
                withdraw && saved.signum() <= 0 -> getString(R.string.goals_error_nothing_saved)
                withdraw && PlanRules.validateWithdraw(usd, saved) != null ->
                    getString(R.string.goals_error_withdraw_max, MoneyFormat.format(saved))
                !withdraw && balance != null && usd > balance ->
                    getString(R.string.goals_error_insufficient, MoneyFormat.format(balance))
                else -> null
            }
            b.goalsMoveAmountLayout.setErrorOrNull(amountError)
            if (accountId == null || amountError != null || usd == null) return@setOnClickListener
            if (withdraw) {
                viewModel.withdraw(goal, accountId, usd, idempotencyKey)
            } else {
                viewModel.contribute(goal, accountId, usd, idempotencyKey)
            }
        }
    }

    private fun confirmDelete(goal: Goal) {
        MaterialAlertDialogBuilder(requireContext())
            .setTitle(getString(R.string.goals_delete_title, goal.name.orEmpty()))
            .setMessage(R.string.goals_delete_message)
            .setNegativeButton(R.string.action_cancel, null)
            .setPositiveButton(R.string.action_delete) { _, _ -> viewModel.delete(goal) }
            .show()
    }

    private fun celebrate(goal: Goal) {
        MaterialAlertDialogBuilder(requireContext())
            .setIcon(R.drawable.ic_check)
            .setTitle(R.string.goals_celebrate_title)
            .setMessage(
                getString(R.string.goals_celebrate_message, MoneyFormat.format(goal.savedAmount ?: goal.targetAmount), goal.name.orEmpty()),
            )
            .setPositiveButton(R.string.goals_celebrate_ok, null)
            .show()
    }

    private fun closeForm() {
        form?.dialog?.dismiss()
        form = null
        newGoalForm = null
    }

    private fun onFormDismissed(dialog: AlertDialog) {
        if (form?.dialog === dialog) form = null
    }

    override fun onDestroyView() {
        closeForm()
        super.onDestroyView()
        _binding = null
    }
}
