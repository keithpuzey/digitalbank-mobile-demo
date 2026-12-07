package xyz.digitalbank.demo.ui.pay

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.view.isVisible
import androidx.core.widget.doAfterTextChanged
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import kotlinx.coroutines.flow.combine
import xyz.digitalbank.demo.R
import xyz.digitalbank.demo.data.model.Account
import xyz.digitalbank.demo.databinding.TransferBetweenAccountsBinding
import xyz.digitalbank.demo.ui.common.Destination
import xyz.digitalbank.demo.ui.common.EmptySpec
import xyz.digitalbank.demo.ui.common.MoneyFormat
import xyz.digitalbank.demo.ui.common.Nav
import xyz.digitalbank.demo.ui.common.StateView
import xyz.digitalbank.demo.ui.common.TitledScreen
import xyz.digitalbank.demo.ui.common.Tone
import xyz.digitalbank.demo.ui.common.UiState
import xyz.digitalbank.demo.ui.common.collectWhileStarted

/** Transfer between the user's own checking / savings accounts; shows the new balances afterwards. */
class TransferBetweenAccountsFragment : Fragment(), TitledScreen {

    private var _binding: TransferBetweenAccountsBinding? = null
    private val binding get() = _binding!!
    private val viewModel: TransferBetweenAccountsViewModel by viewModels()
    private lateinit var stateView: StateView

    override val screenTitle: CharSequence get() = getString(R.string.title_transfer)

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = TransferBetweenAccountsBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        stateView = StateView(binding.transferState, binding.transferContent)
        binding.transferRefresh.setOnRefreshListener { viewModel.load() }
        binding.transferAmount.doAfterTextChanged { viewModel.clearFieldError(PayField.AMOUNT) }
        binding.transferSwap.setOnClickListener { viewModel.swap() }
        binding.transferSubmit.setOnClickListener { viewModel.submit(binding.transferAmount.text?.toString()) }
        binding.transferAnother.setOnClickListener {
            binding.transferAmount.text = null
            viewModel.newTransfer()
        }
        binding.transferViewAccounts.setOnClickListener {
            val id = viewModel.form.value.result?.to?.id ?: viewModel.form.value.toAccountId
            if (id != null) Nav.openAccount(requireActivity(), id) else Nav.go(requireActivity(), Destination.ACCOUNTS)
        }

        collectWhileStarted(
            combine(viewModel.accounts, viewModel.form, MoneyFormat.currency) { a, f, _ -> a to f },
        ) { (accounts, form) -> render(accounts, form) }
    }

    private fun render(state: UiState<List<Account>>, form: TransferBetweenAccountsViewModel.Form) {
        binding.transferRefresh.isRefreshing = state is UiState.Content && state.refreshing
        stateView.render(
            state,
            EmptySpec(getString(R.string.transfer_empty_title), getString(R.string.transfer_empty_text), R.drawable.ic_wallet, Tone.PRIMARY),
            viewModel::load,
        )
        val accounts = state.dataOrNull.orEmpty()
        val labels = accounts.map { it.pickerLabel() }
        binding.transferFromAccount.bindChoices(labels, accounts.indexOfFirst { it.id == form.fromAccountId }) { index ->
            viewModel.selectFrom(accounts[index].id)
        }
        binding.transferToAccount.bindChoices(labels, accounts.indexOfFirst { it.id == form.toAccountId }) { index ->
            viewModel.selectTo(accounts[index].id)
        }
        binding.transferToAccountLayout.helperText = if (accounts.size < 2) getString(R.string.transfer_need_two_accounts) else null
        binding.transferAmountLayout.prefixText = MoneyFormat.current.symbol
        binding.transferFromAccountLayout.showFieldError(form.fieldErrors[PayField.FROM_ACCOUNT])
        binding.transferToAccountLayout.showFieldError(form.fieldErrors[PayField.TO_ACCOUNT])
        binding.transferAmountLayout.showFieldError(form.fieldErrors[PayField.AMOUNT])
        binding.transferError.textOrGone(form.error)
        binding.transferSubmit.isEnabled = !form.busy && accounts.size >= 2
        binding.transferSwap.isEnabled = !form.busy
        binding.transferProgress.isVisible = form.busy

        val result = form.result
        binding.transferForm.isVisible = result == null
        binding.transferSuccess.isVisible = result != null
        if (result != null) {
            Tone.SUCCESS.applyBubble(binding.transferSuccessIcon)
            binding.transferSuccessAmount.text = MoneyFormat.format(result.amountUsd)
            binding.transferSuccessBalances.isVisible = result.from != null || result.to != null
            binding.transferSuccessFromName.text = result.from?.let { accountName(it) }
            binding.transferSuccessFromBalance.text = MoneyFormat.format(result.from?.balance)
            binding.transferSuccessToName.text = result.to?.let { accountName(it) }
            binding.transferSuccessToBalance.text = MoneyFormat.format(result.to?.balance)
        }
    }

    private fun accountName(account: Account): String = account.copy(balance = null).pickerLabel()

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
