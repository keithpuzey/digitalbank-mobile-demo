package xyz.digitalbank.demo.ui.home

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.view.isNotEmpty
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import com.google.android.material.snackbar.Snackbar
import xyz.digitalbank.demo.R
import xyz.digitalbank.demo.data.model.MeSummary
import xyz.digitalbank.demo.databinding.ComponentAccountCardBinding
import xyz.digitalbank.demo.databinding.ComponentListRowBinding
import xyz.digitalbank.demo.databinding.FragmentHomeBinding
import xyz.digitalbank.demo.ui.common.Dates
import xyz.digitalbank.demo.ui.common.Destination
import xyz.digitalbank.demo.ui.common.EmptySpec
import xyz.digitalbank.demo.ui.common.MoneyFormat
import xyz.digitalbank.demo.ui.common.Nav
import xyz.digitalbank.demo.ui.common.ShellHost
import xyz.digitalbank.demo.ui.common.StateView
import xyz.digitalbank.demo.ui.common.Tab
import xyz.digitalbank.demo.ui.common.TitledScreen
import xyz.digitalbank.demo.ui.common.TransactionVisuals
import xyz.digitalbank.demo.ui.common.UiState
import xyz.digitalbank.demo.ui.common.bind
import xyz.digitalbank.demo.ui.common.collectWhileStarted
import java.time.LocalTime

/** Home tab: navy hero (greeting, total balance, quick actions), account cards, recent activity. */
class HomeFragment : Fragment(), TitledScreen {

    private var _binding: FragmentHomeBinding? = null
    private val binding get() = _binding!!
    private val viewModel: HomeViewModel by viewModels()
    private lateinit var stateView: StateView

    override val screenTitle: CharSequence get() = getString(R.string.title_home)

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = FragmentHomeBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        stateView = StateView(binding.homeState, binding.homeContent)

        binding.homeRefresh.setOnRefreshListener { viewModel.load() }
        binding.homeActionSend.setOnClickListener { Nav.go(requireActivity(), Destination.SEND_MONEY) }
        binding.homeActionPayBill.setOnClickListener { Nav.go(requireActivity(), Destination.BILL_PAY) }
        binding.homeActionTransfer.setOnClickListener { Nav.go(requireActivity(), Destination.TRANSFER) }
        binding.homeActionGoals.setOnClickListener { Nav.go(requireActivity(), Destination.GOALS) }
        binding.homeAccountsHeader.bind(getString(R.string.home_section_accounts))
        binding.homeActivityHeader.bind(getString(R.string.home_section_recent), getString(R.string.action_see_all)) {
            Nav.openTab(requireActivity(), Tab.ACCOUNTS)
        }
        binding.homeActivityHeader.sectionAction.id = R.id.home_see_all_activity

        collectWhileStarted(viewModel.state) { render(it) }
        collectWhileStarted(MoneyFormat.currency) { viewModel.state.value.dataOrNull?.let { bindSummary(it) } }
        collectWhileStarted(viewModel.unreadNotifications) { (activity as? ShellHost)?.setNotificationBadge(it) }
        collectWhileStarted(viewModel.messages) { Snackbar.make(binding.root, it, Snackbar.LENGTH_LONG).show() }
    }

    override fun onResume() {
        super.onResume()
        viewModel.refreshIfStale()
    }

    private fun render(state: UiState<MeSummary>) {
        binding.homeRefresh.isRefreshing = state is UiState.Content && state.refreshing
        stateView.render(
            state,
            empty = EmptySpec(getString(R.string.home_empty_title)),
            onRetry = viewModel::load,
        ) { bindSummary(it) }
        if (state !is UiState.Content) {
            binding.homeTotalBalance.text = getString(R.string.placeholder_amount)
        }
    }

    private fun bindSummary(summary: MeSummary) {
        val name = summary.firstName?.takeIf { it.isNotBlank() }
        val greeting = getString(greetingRes())
        binding.homeGreeting.text = if (name != null) getString(R.string.home_greeting_named, greeting, name) else greeting
        binding.homeTotalBalance.text = MoneyFormat.format(summary.totalBalance ?: java.math.BigDecimal.ZERO)
        binding.homeBalanceCaption.text = getString(R.string.home_balance_caption_currency, MoneyFormat.current.code)
        bindAccounts(summary)
        bindRecent(summary)
    }

    private fun bindAccounts(summary: MeSummary) {
        val list = binding.homeAccountsList
        list.removeAllViews()
        summary.accounts.orEmpty().forEach { account ->
            val card = ComponentAccountCardBinding.inflate(layoutInflater, list, false)
            card.accountCardName.text = account.name
            card.accountCardNumber.text = TransactionVisuals.maskAccountNumber(account.accountNumber)
            card.accountCardBalance.text = MoneyFormat.format(account.balance)
            card.accountCardIcon.setImageResource(TransactionVisuals.accountIcon(account.category))
            TransactionVisuals.accountTone(account.category).applyBubble(card.accountCardIcon)
            card.accountCardType.text = account.type ?: account.category
            card.accountCardType.isVisible = !card.accountCardType.text.isNullOrBlank()
            TransactionVisuals.accountTone(account.category).applyPill(card.accountCardType)
            card.root.contentDescription = getString(
                R.string.home_account_card_description, account.name.orEmpty(), card.accountCardBalance.text,
            )
            account.id?.let { id -> card.root.setOnClickListener { Nav.openAccount(requireActivity(), id) } }
            list.addView(card.root)
        }
        binding.homeAccountsHeader.root.isVisible = list.isNotEmpty()
    }

    private fun bindRecent(summary: MeSummary) {
        val list = binding.homeRecentList
        list.removeAllViews()
        val transactions = summary.recentTransactions.orEmpty().take(5)
        transactions.forEach { txn ->
            val row = ComponentListRowBinding.inflate(layoutInflater, list, false)
            val subtitle = listOfNotNull(
                txn.accountName?.takeIf { it.isNotBlank() },
                Dates.formatShortDate(txn.transactionDate).takeIf { it.isNotBlank() },
            ).joinToString(" · ")
            row.bind(
                title = txn.description,
                subtitle = subtitle,
                icon = TransactionVisuals.transactionIcon(txn.amount, txn.typeCode),
                tone = TransactionVisuals.transactionTone(txn.amount),
                amountUsd = txn.amount,
                meta = txn.categoryName,
            )
            txn.accountId?.let { id -> row.root.setOnClickListener { Nav.openAccount(requireActivity(), id) } }
            list.addView(row.root)
        }
        binding.homeRecentCard.isVisible = transactions.isNotEmpty()
        binding.homeRecentEmpty.isVisible = transactions.isEmpty()
    }

    private fun greetingRes(): Int {
        val hour = LocalTime.now().hour
        return when {
            hour < 12 -> R.string.home_greeting_morning
            hour < 18 -> R.string.home_greeting_afternoon
            else -> R.string.home_greeting_evening
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
