package xyz.digitalbank.demo.ui.more

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import androidx.core.os.bundleOf
import androidx.core.view.isVisible
import androidx.core.widget.doAfterTextChanged
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.recyclerview.widget.LinearLayoutManager
import com.google.android.material.snackbar.Snackbar
import com.google.android.material.tabs.TabLayout
import xyz.digitalbank.demo.R
import xyz.digitalbank.demo.data.model.Account
import xyz.digitalbank.demo.data.model.LoanApplication
import xyz.digitalbank.demo.data.model.LoanApplicationRequest
import xyz.digitalbank.demo.data.model.LoanProduct
import xyz.digitalbank.demo.data.model.LoanQuote
import xyz.digitalbank.demo.databinding.FragmentLoansBinding
import xyz.digitalbank.demo.databinding.LoansApplyContentBinding
import xyz.digitalbank.demo.databinding.LoansProductItemBinding
import xyz.digitalbank.demo.databinding.LoansScheduleRowBinding
import xyz.digitalbank.demo.ui.common.EmptySpec
import xyz.digitalbank.demo.ui.common.MoneyFormat
import xyz.digitalbank.demo.ui.common.Nav
import xyz.digitalbank.demo.ui.common.StateView
import xyz.digitalbank.demo.ui.common.TitledScreen
import xyz.digitalbank.demo.ui.common.Tone
import xyz.digitalbank.demo.ui.common.UiState
import xyz.digitalbank.demo.ui.common.collectWhileStarted
import java.math.BigDecimal
import java.util.Locale

/**
 * Loans: "My loans" (GET api/v1/loans + payments), "Apply" (products, live quote, application + decision) and
 * "Applications" (GET api/v1/loans/applications). Main loans entry point; the legacy loan screens stay available.
 */
class LoansFragment : Fragment(), TitledScreen {

    private var _binding: FragmentLoansBinding? = null
    private val binding get() = _binding!!
    private val form: LoansApplyContentBinding get() = binding.loansApply
    private val viewModel: LoansViewModel by viewModels()

    private lateinit var loansState: StateView
    private lateinit var applyState: StateView
    private lateinit var applicationsState: StateView
    private lateinit var loansAdapter: LoanAccountsAdapter
    private lateinit var applicationsAdapter: LoanApplicationsAdapter

    private val productViews = LinkedHashMap<String, LoansProductItemBinding>()
    private var boundProductCode: String? = null
    private var boundScheduleFor: LoanQuote? = null
    private var hasCreatedView = false

    override val screenTitle: CharSequence get() = getString(R.string.title_loans)

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = FragmentLoansBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        // Coming back from a payment / application detail: refresh balances and statuses.
        if (hasCreatedView) viewModel.refreshAll()
        hasCreatedView = true
        productViews.clear()
        boundProductCode = null
        boundScheduleFor = null

        setUpTabs()
        parentFragmentManager.setFragmentResultListener(RESULT_SHOW_TAB, viewLifecycleOwner) { _, result ->
            showTab(result.getInt(KEY_TAB, LoansViewModel.TAB_MY))
        }
        setUpMyLoans()
        setUpApply()
        setUpApplications()

        collectWhileStarted(viewModel.messages) { Snackbar.make(binding.root, it, Snackbar.LENGTH_LONG).show() }
        collectWhileStarted(MoneyFormat.currency) {
            loansAdapter.notifyDataSetChanged()
            applicationsAdapter.notifyDataSetChanged()
            viewModel.applyData.value.dataOrNull?.let { data ->
                bindProducts(data.products)
                bindAccounts(data.checkingAccounts)
            }
            bindSelectedProduct(force = false)
            boundScheduleFor = null
            renderQuote(viewModel.quote.value)
            viewModel.result.value?.let { renderResult(it) }
            onAmountChanged()
        }
    }

    // ---- Tabs ----

    private fun setUpTabs() {
        val tabs = binding.loansTabs
        listOf(
            R.id.loans_tab_my to R.string.loans_tab_my_label,
            R.id.loans_tab_apply to R.string.loans_tab_apply_label,
            R.id.loans_tab_applications to R.string.loans_tab_applications_label,
        ).forEach { (id, label) ->
            val tab = tabs.newTab().setText(label).setContentDescription(label)
            tabs.addTab(tab, false)
            tab.view.id = id
        }
        tabs.getTabAt(viewModel.tab.value)?.select()
        tabs.addOnTabSelectedListener(object : TabLayout.OnTabSelectedListener {
            override fun onTabSelected(tab: TabLayout.Tab) {
                viewModel.tab.value = tab.position
            }

            override fun onTabUnselected(tab: TabLayout.Tab) = Unit
            override fun onTabReselected(tab: TabLayout.Tab) = Unit
        })
        collectWhileStarted(viewModel.tab) { position ->
            binding.loansPaneMy.isVisible = position == LoansViewModel.TAB_MY
            binding.loansPaneApply.isVisible = position == LoansViewModel.TAB_APPLY
            binding.loansPaneApplications.isVisible = position == LoansViewModel.TAB_APPLICATIONS
            if (tabs.selectedTabPosition != position) tabs.getTabAt(position)?.select()
        }
    }

    private fun showTab(position: Int) {
        viewModel.tab.value = position
    }

    // ---- My loans ----

    private fun setUpMyLoans() {
        loansState = StateView(binding.loansMyState, binding.loansMyRefresh)
        loansAdapter = LoanAccountsAdapter(onPay = { loan ->
            val id = loan.id ?: return@LoanAccountsAdapter
            Nav.open(this, LoanPaymentFragment().apply { arguments = bundleOf(LoanPaymentFragment.ARG_LOAN_ID to id) })
        })
        binding.loansList.layoutManager = LinearLayoutManager(requireContext())
        binding.loansList.adapter = loansAdapter
        binding.loansMyRefresh.setOnRefreshListener { viewModel.loadLoans() }
        collectWhileStarted(viewModel.loans) { state ->
            binding.loansMyRefresh.isRefreshing = state is UiState.Content && state.refreshing
            loansState.render(
                state,
                empty = EmptySpec(
                    title = getString(R.string.loans_empty_title),
                    text = getString(R.string.loans_empty_text),
                    icon = R.drawable.ic_account_balance,
                    tone = Tone.PRIMARY,
                    actionText = getString(R.string.loans_apply_for_loan),
                    onAction = { showTab(LoansViewModel.TAB_APPLY) },
                ),
                onRetry = viewModel::loadLoans,
            ) { loansAdapter.submitList(it) }
        }
    }

    // ---- Applications ----

    private fun setUpApplications() {
        applicationsState = StateView(binding.loansApplicationsState, binding.loansApplicationsRefresh)
        applicationsAdapter = LoanApplicationsAdapter(onClick = { application ->
            val id = application.id ?: return@LoanApplicationsAdapter
            Nav.open(
                this,
                LoanApplicationDetailFragment().apply { arguments = bundleOf(LoanApplicationDetailFragment.ARG_APPLICATION_ID to id) },
            )
        })
        binding.loansApplicationsList.layoutManager = LinearLayoutManager(requireContext())
        binding.loansApplicationsList.adapter = applicationsAdapter
        binding.loansApplicationsRefresh.setOnRefreshListener { viewModel.loadApplications() }
        collectWhileStarted(viewModel.applications) { state ->
            binding.loansApplicationsRefresh.isRefreshing = state is UiState.Content && state.refreshing
            applicationsState.render(
                state,
                empty = EmptySpec(
                    title = getString(R.string.loans_applications_empty_title),
                    text = getString(R.string.loans_applications_empty_text),
                    icon = R.drawable.ic_description,
                    tone = Tone.PRIMARY,
                    actionText = getString(R.string.loans_apply_for_loan),
                    onAction = { showTab(LoansViewModel.TAB_APPLY) },
                ),
                onRetry = viewModel::loadApplications,
            ) { applicationsAdapter.submitList(it) }
        }
    }

    // ---- Apply ----

    private fun setUpApply() {
        applyState = StateView(binding.loansApplyState, binding.loansApplyRefresh)
        binding.loansApplyRefresh.setOnRefreshListener { viewModel.loadApplyData() }

        form.loansAmount.doAfterTextChanged { onAmountChanged() }
        form.loansTermMinus.setOnClickListener { viewModel.stepTerm(up = false) }
        form.loansTermPlus.setOnClickListener { viewModel.stepTerm(up = true) }
        form.loansTerm.addOnChangeListener { _, value, fromUser -> if (fromUser) viewModel.setTerm(value.toInt()) }
        form.loansScheduleToggle.setOnClickListener { viewModel.scheduleExpanded.value = !viewModel.scheduleExpanded.value }
        form.loansAnnualIncome.doAfterTextChanged { form.loansAnnualIncomeLayout.error = null }
        form.loansMonthlyDebts.doAfterTextChanged { form.loansMonthlyDebtsLayout.error = null }
        form.loansPurpose.doAfterTextChanged { form.loansPurposeLayout.error = null }
        form.loansSubmitApplication.setOnClickListener { submitApplication() }
        form.loansResultNew.setOnClickListener { startNewApplication() }

        collectWhileStarted(viewModel.applyData) { state ->
            binding.loansApplyRefresh.isRefreshing = state is UiState.Content && state.refreshing
            applyState.render(
                state,
                empty = EmptySpec(getString(R.string.loans_empty_title), icon = R.drawable.ic_account_balance),
                onRetry = viewModel::loadApplyData,
            ) { data ->
                bindProducts(data.products)
                bindEmployment(data.employmentStatuses)
                bindAccounts(data.checkingAccounts)
                bindSelectedProduct(force = false)
            }
        }
        collectWhileStarted(viewModel.productCode) { bindSelectedProduct(force = true) }
        collectWhileStarted(viewModel.term) { term ->
            val product = viewModel.selectedProduct
            if (term != null && product != null) {
                form.loansTermValue.text = getString(R.string.loans_term_value, term)
                val slider = form.loansTerm
                if (slider.isVisible && term.toFloat() in slider.valueFrom..slider.valueTo) slider.value = term.toFloat()
                form.loansTermMinus.isEnabled = term > LoanRules.minTerm(product)
                form.loansTermPlus.isEnabled = term < LoanRules.maxTerm(product)
            }
            requestQuote()
        }
        collectWhileStarted(viewModel.quote) { renderQuote(it) }
        collectWhileStarted(viewModel.scheduleExpanded) { renderSchedule() }
        collectWhileStarted(viewModel.submitting) { submitting ->
            form.loansSubmitApplication.isEnabled = !submitting
        }
        collectWhileStarted(viewModel.applyError) { error ->
            form.loansApplyError.text = error
            form.loansApplyError.isVisible = !error.isNullOrBlank()
        }
        collectWhileStarted(viewModel.result) { result ->
            form.loansResult.isVisible = result != null
            form.loansApplyForm.isVisible = result == null
            if (result != null) {
                renderResult(result)
                binding.loansApplyScroll.scrollTo(0, 0)
            }
        }
    }

    private fun bindProducts(products: List<LoanProduct>) {
        val list = form.loansProductList
        val codes = products.mapNotNull { it.code }
        if (codes != productViews.keys.toList()) {
            list.removeAllViews()
            productViews.clear()
            products.forEach { product ->
                val code = product.code ?: return@forEach
                val item = LoansProductItemBinding.inflate(layoutInflater, list, true)
                item.root.setOnClickListener {
                    form.loansProductError.isVisible = false
                    viewModel.selectProduct(code)
                }
                productViews[code] = item
            }
        }
        products.forEach { product ->
            val item = productViews[product.code] ?: return@forEach
            item.loansProductItemName.text = product.name
            item.loansProductItemTagline.text = product.tagline
            item.loansProductItemTagline.isVisible = !product.tagline.isNullOrBlank()
            item.loansProductItemRate.text = requireContext().rateText(product.rate)
            item.loansProductItemRate.isVisible = product.rate != null
            item.loansProductItemRange.text = getString(
                R.string.loans_product_range,
                MoneyFormat.format(product.minAmount ?: BigDecimal.ZERO),
                MoneyFormat.format(product.maxAmount ?: BigDecimal.ZERO),
                LoanRules.minTerm(product),
                LoanRules.maxTerm(product),
            )
            item.root.contentDescription = listOfNotNull(product.name, product.tagline, item.loansProductItemRate.text).joinToString(", ")
            item.root.isChecked = product.code == viewModel.productCode.value
        }
    }

    /** Applies the selected product to the amount/term controls. [force] = the selection itself changed. */
    private fun bindSelectedProduct(force: Boolean) {
        val product = viewModel.selectedProduct
        productViews.forEach { (code, item) -> item.root.isChecked = code == product?.code }
        form.loansConfigure.isVisible = product != null
        if (product == null) {
            boundProductCode = null
            return
        }
        form.loansAmountLayout.prefixText = MoneyFormat.current.symbol
        form.loansAmountLayout.helperText = getString(
            R.string.loans_amount_helper,
            MoneyFormat.format(product.minAmount ?: BigDecimal.ZERO),
            MoneyFormat.format(product.maxAmount ?: BigDecimal.ZERO),
        )
        val min = LoanRules.minTerm(product)
        val max = LoanRules.maxTerm(product)
        val term = viewModel.term.value ?: LoanRules.clampTerm(null, product)
        form.loansTerm.isVisible = max > min
        if (max > min) {
            form.loansTerm.valueFrom = min.toFloat()
            form.loansTerm.valueTo = max.toFloat()
            form.loansTerm.stepSize = 1f
            form.loansTerm.value = term.toFloat()
        }
        form.loansTermValue.text = getString(R.string.loans_term_value, term)
        form.loansTermMinus.isEnabled = term > min
        form.loansTermPlus.isEnabled = term < max

        if (product.code != boundProductCode) {
            val firstBind = boundProductCode == null && !force
            boundProductCode = product.code
            val text = form.loansAmount.text?.toString()
            val current = MoneyFormat.parseInput(text)
            val outOfRange = LoanRules.checkAmount(current, product) != LoanRules.AmountCheck.OK
            if (text.isNullOrBlank() || (!firstBind && outOfRange)) {
                (product.defaultAmount ?: product.minAmount)?.let { form.loansAmount.setText(MoneyFormat.toInputText(it)) }
            }
            onAmountChanged()
        }
    }

    private fun onAmountChanged() {
        val binding = _binding ?: return
        val product = viewModel.selectedProduct ?: return
        val text = binding.loansApply.loansAmount.text?.toString()
        binding.loansApply.loansAmountLayout.error = if (text.isNullOrBlank()) null else amountError(text, product)
        requestQuote()
    }

    private fun requestQuote() {
        val text = _binding?.loansApply?.loansAmount?.text?.toString()
        viewModel.requestQuote(MoneyFormat.parseInput(text))
    }

    private fun amountError(text: String?, product: LoanProduct): String? {
        MoneyFormat.validateInput(text)?.let { return it }
        return when (LoanRules.checkAmount(MoneyFormat.parseInput(text), product)) {
            LoanRules.AmountCheck.OK -> null
            LoanRules.AmountCheck.INVALID -> getString(R.string.loans_error_amount_invalid)
            LoanRules.AmountCheck.TOO_LOW -> getString(R.string.loans_error_amount_low, MoneyFormat.format(product.minAmount))
            LoanRules.AmountCheck.TOO_HIGH -> getString(R.string.loans_error_amount_high, MoneyFormat.format(product.maxAmount))
        }
    }

    private fun renderQuote(state: QuoteState) {
        val binding = _binding ?: return
        val form = binding.loansApply
        form.loansQuoteProgress.isVisible = state is QuoteState.Loading
        when (state) {
            is QuoteState.Ready -> {
                val quote = state.quote
                form.loansQuoteHint.isVisible = false
                form.loansQuoteValues.isVisible = true
                form.loansQuoteMonthlyPayment.text = MoneyFormat.format(quote.monthlyPayment)
                form.loansQuoteRate.text = quote.rate?.let { getString(R.string.loans_quote_rate, it.plain()) }
                form.loansQuoteTotalInterest.text = MoneyFormat.format(quote.totalInterest)
                form.loansQuoteTotalPaid.text = MoneyFormat.format(quote.totalPaid)
                renderSchedule()
            }
            is QuoteState.Error -> {
                form.loansQuoteHint.isVisible = true
                form.loansQuoteHint.text = state.message
                form.loansQuoteValues.isVisible = false
            }
            QuoteState.Loading -> {
                // Keep the previous numbers visible while updating.
                if (!form.loansQuoteValues.isVisible) {
                    form.loansQuoteHint.isVisible = true
                    form.loansQuoteHint.text = getString(R.string.loans_quote_loading)
                }
            }
            QuoteState.Idle -> {
                form.loansQuoteHint.isVisible = true
                form.loansQuoteHint.text = getString(R.string.loans_quote_hint)
                form.loansQuoteValues.isVisible = false
            }
        }
    }

    private fun renderSchedule() {
        val binding = _binding ?: return
        val form = binding.loansApply
        val quote = (viewModel.quote.value as? QuoteState.Ready)?.quote
        val schedule = quote?.schedule.orEmpty()
        val expanded = viewModel.scheduleExpanded.value && schedule.isNotEmpty()
        form.loansScheduleToggle.isVisible = schedule.isNotEmpty()
        form.loansScheduleToggle.text =
            if (expanded) getString(R.string.loans_schedule_hide) else getString(R.string.loans_schedule_show, schedule.size)
        form.loansScheduleToggle.rotation = 0f
        form.loansSchedule.isVisible = expanded
        if (!expanded) return
        if (boundScheduleFor === quote) return
        boundScheduleFor = quote
        val list = form.loansScheduleList
        list.removeAllViews()
        schedule.forEach { line ->
            val row = LoansScheduleRowBinding.inflate(layoutInflater, list, true)
            row.loansScheduleRowMonth.text = line.month?.toString().orEmpty()
            row.loansScheduleRowPayment.text = MoneyFormat.format(line.payment)
            row.loansScheduleRowPrincipal.text = MoneyFormat.format(line.principal)
            row.loansScheduleRowInterest.text = MoneyFormat.format(line.interest)
            row.loansScheduleRowBalance.text = MoneyFormat.format(line.balance)
        }
    }

    private fun bindEmployment(statuses: Map<String, String>) {
        val codes = statuses.keys.toList()
        form.loansEmployment.setAdapter(ArrayAdapter(requireContext(), android.R.layout.simple_list_item_1, statuses.values.toList()))
        form.loansEmployment.setOnItemClickListener { _, _, position, _ ->
            viewModel.employmentStatus = codes.getOrNull(position)
            form.loansEmploymentLayout.error = null
        }
        form.loansEmployment.setText(viewModel.employmentStatus?.let { statuses[it] }.orEmpty(), false)
    }

    private fun accountLabel(account: Account): String {
        val number = account.accountNumber?.takeLast(4)?.let { " (…$it)" }.orEmpty()
        return "${account.name.orEmpty()}$number · ${MoneyFormat.format(account.balance ?: BigDecimal.ZERO)}"
    }

    private fun bindAccounts(accounts: List<Account>) {
        form.loansDepositAccount.setAdapter(ArrayAdapter(requireContext(), android.R.layout.simple_list_item_1, accounts.map(::accountLabel)))
        form.loansDepositAccount.setOnItemClickListener { _, _, position, _ ->
            viewModel.depositAccountId = accounts.getOrNull(position)?.id
            form.loansDepositAccountLayout.error = null
        }
        form.loansDepositAccount.setText(accounts.firstOrNull { it.id == viewModel.depositAccountId }?.let(::accountLabel).orEmpty(), false)
        form.loansDepositAccountLayout.helperText = if (accounts.isEmpty()) getString(R.string.loans_error_no_checking) else null
    }

    private fun submitApplication() {
        val data = viewModel.applyData.value.dataOrNull ?: return
        val product = viewModel.selectedProduct
        var valid = true
        if (product == null) {
            form.loansProductError.isVisible = true
            showFixFields()
            return
        }
        val amountText = form.loansAmount.text?.toString()
        amountError(amountText, product)?.let {
            form.loansAmountLayout.error = it
            valid = false
        }
        val term = viewModel.term.value
        if (!LoanRules.isTermValid(term, product)) {
            Snackbar.make(binding.root, getString(R.string.loans_error_term, LoanRules.minTerm(product), LoanRules.maxTerm(product)), Snackbar.LENGTH_LONG).show()
            valid = false
        }
        val incomeText = form.loansAnnualIncome.text?.toString()
        val income = MoneyFormat.validateInput(incomeText)?.let {
            form.loansAnnualIncomeLayout.error = it
            valid = false
            null
        } ?: MoneyFormat.parseInput(incomeText)
        val debts = LoanRules.parseNonNegative(form.loansMonthlyDebts.text?.toString())
        if (debts == null) {
            form.loansMonthlyDebtsLayout.error = getString(R.string.loans_error_debts)
            valid = false
        }
        val employment = viewModel.employmentStatus?.takeIf { it in data.employmentStatuses }
        if (employment == null) {
            form.loansEmploymentLayout.error = getString(R.string.loans_error_employment)
            valid = false
        }
        val purpose = form.loansPurpose.text?.toString()?.trim().orEmpty()
        if (purpose.length > LoanRules.PURPOSE_MAX) {
            form.loansPurposeLayout.error = getString(R.string.loans_error_purpose, LoanRules.PURPOSE_MAX)
            valid = false
        }
        val accountId = viewModel.depositAccountId?.takeIf { id -> data.checkingAccounts.any { it.id == id } }
        if (accountId == null) {
            form.loansDepositAccountLayout.error =
                getString(if (data.checkingAccounts.isEmpty()) R.string.loans_error_no_checking else R.string.loans_error_account)
            valid = false
        }
        val amount = MoneyFormat.parseInput(amountText)
        if (!valid || amount == null || term == null || income == null || debts == null || employment == null || accountId == null) {
            showFixFields()
            return
        }
        viewModel.submit(
            LoanApplicationRequest(
                productCode = product.code!!,
                amount = amount,
                termMonths = term,
                annualIncome = income,
                monthlyDebts = debts,
                employmentStatus = employment,
                depositAccountId = accountId,
                purpose = purpose.takeIf { it.isNotEmpty() },
            ),
        )
    }

    private fun showFixFields() {
        Snackbar.make(binding.root, R.string.loans_error_fix_fields, Snackbar.LENGTH_SHORT).show()
    }

    private fun renderResult(application: LoanApplication) {
        val status = application.status?.uppercase(Locale.ROOT)
        val tone = LoanRules.applicationTone(status)
        val amount = MoneyFormat.format(application.amount)
        val accountName = viewModel.applyData.value.dataOrNull?.checkingAccounts
            ?.firstOrNull { it.id == viewModel.depositAccountId }?.name ?: getString(R.string.loans_deposit_account).lowercase()
        form.loansResultStatus.text = applicationStatusLabel(application)
        tone.applyPill(form.loansResultStatus)
        tone.applyBubble(form.loansResultIcon)
        when (status) {
            "FUNDED" -> {
                form.loansResultIcon.setImageResource(R.drawable.ic_check)
                form.loansResultTitle.setText(R.string.loans_result_funded_title)
                form.loansResultMessage.text =
                    getString(R.string.loans_result_funded_message, amount, accountName, MoneyFormat.format(application.monthlyPayment))
                form.loansResultPrimary.setText(R.string.loans_result_view_loans)
            }
            "PENDING_REVIEW" -> {
                form.loansResultIcon.setImageResource(R.drawable.ic_info)
                form.loansResultTitle.setText(R.string.loans_result_pending_title)
                form.loansResultMessage.text = getString(R.string.loans_result_pending_message, amount)
                form.loansResultPrimary.setText(R.string.loans_result_view_applications)
            }
            else -> {
                form.loansResultIcon.setImageResource(R.drawable.ic_error_outline)
                form.loansResultTitle.setText(R.string.loans_result_declined_title)
                form.loansResultMessage.text = application.decisionReason ?: getString(R.string.loans_result_declined_message)
                form.loansResultPrimary.setText(R.string.loans_result_view_applications)
            }
        }
        form.loansResultDetails.text = listOfNotNull(
            application.productName,
            amount.takeIf { it.isNotEmpty() },
            application.termMonths?.let { getString(R.string.loans_term_value, it) },
            application.rate?.let { requireContext().rateText(it) },
        ).joinToString(" · ")
        form.loansResultPrimary.setOnClickListener {
            startNewApplication()
            showTab(if (status == "FUNDED") LoansViewModel.TAB_MY else LoansViewModel.TAB_APPLICATIONS)
        }
        Nav.refreshNotificationBadge(activity)
    }

    private fun startNewApplication() {
        viewModel.newApplication()
        form.loansAnnualIncome.text = null
        form.loansMonthlyDebts.text = null
        form.loansPurpose.text = null
        listOf(form.loansAnnualIncomeLayout, form.loansMonthlyDebtsLayout, form.loansPurposeLayout).forEach { it.error = null }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        productViews.clear()
        _binding = null
    }

    companion object {
        /** Fragment result (from sub-screens) asking this screen to show a tab ([KEY_TAB] = LoansViewModel.TAB_*). */
        const val RESULT_SHOW_TAB = "loans_show_tab"
        const val KEY_TAB = "tab"
    }
}
