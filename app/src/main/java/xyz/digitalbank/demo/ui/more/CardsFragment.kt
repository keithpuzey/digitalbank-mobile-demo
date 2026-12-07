package xyz.digitalbank.demo.ui.more

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.materialswitch.MaterialSwitch
import com.google.android.material.snackbar.Snackbar
import com.google.android.material.textfield.TextInputLayout
import xyz.digitalbank.demo.R
import xyz.digitalbank.demo.data.model.Card
import xyz.digitalbank.demo.databinding.CardsItemBinding
import xyz.digitalbank.demo.databinding.FragmentCardsBinding
import xyz.digitalbank.demo.ui.common.DisplayCurrency
import xyz.digitalbank.demo.ui.common.EmptySpec
import xyz.digitalbank.demo.ui.common.MoneyFormat
import xyz.digitalbank.demo.ui.common.StateView
import xyz.digitalbank.demo.ui.common.TitledScreen
import xyz.digitalbank.demo.ui.common.Tone
import xyz.digitalbank.demo.ui.common.UiState
import xyz.digitalbank.demo.ui.common.collectWhileStarted
import java.math.BigDecimal
import java.util.Locale

/**
 * Card controls (GET api/v1/cards): freeze/unfreeze, usage switches, daily limits and report lost/stolen.
 * Cards are few, so each card is a bound `cards_item` view (kept across updates so typed limits aren't lost).
 */
class CardsFragment : Fragment(), TitledScreen {

    private var _binding: FragmentCardsBinding? = null
    private val binding get() = _binding!!
    private val viewModel: CardsViewModel by viewModels()
    private lateinit var stateView: StateView

    /** Bound card views by card id, in list order. */
    private val items = LinkedHashMap<Long, CardsItemBinding>()

    /** Limits last written into each card's fields (user input is only overwritten when the server value changes). */
    private val boundLimits = HashMap<Long, Pair<BigDecimal?, BigDecimal?>>()
    private var boundCurrency: DisplayCurrency? = null

    override val screenTitle: CharSequence get() = getString(R.string.title_cards)

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = FragmentCardsBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        items.clear()
        boundLimits.clear()
        stateView = StateView(binding.cardsState, binding.cardsRefresh)
        binding.cardsRefresh.setOnRefreshListener { viewModel.load() }

        collectWhileStarted(viewModel.state) { render(it) }
        collectWhileStarted(viewModel.busy) { renderCards(viewModel.state.value.dataOrNull.orEmpty()) }
        collectWhileStarted(MoneyFormat.currency) { currency ->
            if (boundCurrency != null && boundCurrency != currency) {
                boundLimits.clear()
                renderCards(viewModel.state.value.dataOrNull.orEmpty())
            }
        }
        collectWhileStarted(viewModel.events) { handle(it) }
    }

    private fun render(state: UiState<List<Card>>) {
        binding.cardsRefresh.isRefreshing = state is UiState.Content && state.refreshing
        stateView.render(
            state,
            empty = EmptySpec(
                title = getString(R.string.cards_empty_title),
                text = getString(R.string.cards_empty_text),
                icon = R.drawable.baseline_credit_card_24,
                tone = Tone.PRIMARY,
                actionText = getString(R.string.action_refresh),
                onAction = viewModel::load,
            ),
            onRetry = viewModel::load,
        ) { renderCards(it) }
    }

    private fun renderCards(cards: List<Card>) {
        val binding = _binding ?: return
        val ids = cards.mapNotNull { it.id }
        if (ids != items.keys.toList()) {
            binding.cardsList.removeAllViews()
            items.clear()
            boundLimits.clear()
            ids.forEach { id ->
                items[id] = CardsItemBinding.inflate(layoutInflater, binding.cardsList, true).also { setUpItem(it, id) }
            }
        }
        val busy = viewModel.busy.value
        cards.forEach { card -> card.id?.let { id -> items[id]?.let { bindItem(it, card, id in busy) } } }
        boundCurrency = MoneyFormat.current
    }

    private fun setUpItem(item: CardsItemBinding, cardId: Long) {
        item.cardsFreezeToggle.setOnClickListener { viewModel.toggleFreeze(cardId) }
        item.cardsSaveLimits.setOnClickListener { saveLimits(item, cardId) }
        item.cardsReportLost.setOnClickListener { confirmReportLost(cardId) }
        item.cardsSpendLimit.setOnFocusChangeListener { _, _ -> item.cardsSpendLimitLayout.error = null }
        item.cardsAtmLimit.setOnFocusChangeListener { _, _ -> item.cardsAtmLimitLayout.error = null }
    }

    private fun bindItem(item: CardsItemBinding, card: Card, busy: Boolean) {
        val id = card.id ?: return
        val live = CardRules.isLive(card.status)
        val frozen = CardRules.isFrozen(card.status)
        val lastFour = card.lastFour ?: card.maskedNumber?.takeLast(4).orEmpty()
        val statusText = statusLabel(card.status)

        item.cardsItemVisual.setBackgroundResource(if (live) R.drawable.more_bg_card_gradient else R.drawable.more_bg_card_gradient_inactive)
        item.cardsItemNetwork.text = card.network ?: getString(R.string.title_cards)
        item.cardsItemAccount.text = card.accountName
        item.cardsItemNumber.text = card.maskedNumber ?: "•••• •••• •••• $lastFour"
        item.cardsItemHolder.text = card.cardholderName
        item.cardsItemExpiry.text = card.expiry
        item.cardsItemStatus.text = statusText
        CardRules.tone(card.status).applyPill(item.cardsItemStatus)
        item.cardsItemVisual.contentDescription =
            getString(R.string.cards_item_description, card.network.orEmpty(), lastFour, statusText)

        item.cardsItemControls.isVisible = live
        item.cardsItemMessage.isVisible = !live
        item.cardsItemMessage.text = getString(
            if (card.status?.uppercase(Locale.ROOT) == "REPLACED") R.string.cards_inactive_replaced else R.string.cards_inactive_cancelled,
        )
        if (!live) return

        item.cardsFreezeToggle.text = getString(if (frozen) R.string.cards_unfreeze else R.string.cards_freeze)
        item.cardsFreezeToggle.setIconResource(if (frozen) R.drawable.more_ic_lock_open else R.drawable.ic_lock_outline)
        item.cardsFreezeToggle.contentDescription = "${item.cardsFreezeToggle.text}, ${card.network.orEmpty()} $lastFour"
        item.cardsFreezeToggle.isEnabled = !busy
        item.cardsItemFrozenHint.isVisible = frozen

        bindSwitch(item.cardsSwitchOnline, id, CardControl.ONLINE, card, busy)
        bindSwitch(item.cardsSwitchInternational, id, CardControl.INTERNATIONAL, card, busy)
        bindSwitch(item.cardsSwitchAtm, id, CardControl.ATM, card, busy)
        bindSwitch(item.cardsSwitchContactless, id, CardControl.CONTACTLESS, card, busy)

        val symbol = MoneyFormat.current.symbol
        item.cardsSpendLimitLayout.prefixText = symbol
        item.cardsAtmLimitLayout.prefixText = symbol
        val limits = card.dailySpendLimit to card.dailyAtmLimit
        if (boundLimits[id] != limits) {
            boundLimits[id] = limits
            item.cardsSpendLimit.setText(card.dailySpendLimit?.let { MoneyFormat.toInputText(it) }.orEmpty())
            item.cardsAtmLimit.setText(card.dailyAtmLimit?.let { MoneyFormat.toInputText(it) }.orEmpty())
            item.cardsSpendLimitLayout.error = null
            item.cardsAtmLimitLayout.error = null
        }
        item.cardsSaveLimits.isEnabled = !busy
        item.cardsReportLost.isEnabled = !busy
    }

    private fun bindSwitch(view: MaterialSwitch, cardId: Long, control: CardControl, card: Card, busy: Boolean) {
        view.setOnCheckedChangeListener(null)
        view.isChecked = control.valueOf(card)
        view.isEnabled = !busy
        view.setOnCheckedChangeListener { _, checked -> viewModel.setControl(cardId, control, checked) }
    }

    private fun saveLimits(item: CardsItemBinding, cardId: Long) {
        val spend = parseLimit(item.cardsSpendLimitLayout, item.cardsSpendLimit.text?.toString())
        val atm = parseLimit(item.cardsAtmLimitLayout, item.cardsAtmLimit.text?.toString())
        if (spend == null || atm == null) return
        item.cardsSpendLimit.clearFocus()
        item.cardsAtmLimit.clearFocus()
        viewModel.saveLimits(cardId, spend, atm)
    }

    private fun parseLimit(layout: TextInputLayout, text: String?): BigDecimal? {
        if (text.isNullOrBlank()) {
            layout.error = getString(R.string.cards_limit_required)
            return null
        }
        MoneyFormat.validateInput(text)?.let {
            layout.error = it
            return null
        }
        layout.error = null
        return MoneyFormat.parseInput(text)
    }

    private fun confirmReportLost(cardId: Long) {
        val card = viewModel.state.value.dataOrNull?.firstOrNull { it.id == cardId } ?: return
        MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.cards_report_title)
            .setMessage(getString(R.string.cards_report_message, card.lastFour.orEmpty()))
            .setNegativeButton(R.string.action_cancel, null)
            .setPositiveButton(R.string.cards_report_confirm) { _, _ -> viewModel.reportLost(cardId) }
            .show()
    }

    private fun handle(event: CardsEvent) {
        val root = _binding?.root ?: return
        when (event) {
            is CardsEvent.Message -> Snackbar.make(root, event.text, Snackbar.LENGTH_LONG).show()
            is CardsEvent.MessageRes ->
                Snackbar.make(root, getString(event.resId, *event.args.toTypedArray()), Snackbar.LENGTH_LONG).show()
            is CardsEvent.ControlSaved -> Snackbar.make(
                root,
                getString(
                    R.string.cards_controls_saved,
                    getString(event.control.label),
                    getString(if (event.enabled) R.string.cards_on else R.string.cards_off),
                ),
                Snackbar.LENGTH_SHORT,
            ).show()
            is CardsEvent.Replaced -> MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.cards_replaced_title)
                .setMessage(
                    getString(R.string.cards_replaced_message, event.newCard.lastFour ?: event.newCard.maskedNumber?.takeLast(4).orEmpty()),
                )
                .setPositiveButton(android.R.string.ok, null)
                .show()
        }
    }

    private fun statusLabel(status: String?): String = when (status?.uppercase(Locale.ROOT)) {
        "ACTIVE" -> getString(R.string.cards_status_active)
        "FROZEN" -> getString(R.string.cards_status_frozen)
        "REPLACED" -> getString(R.string.cards_status_replaced)
        "CANCELLED" -> getString(R.string.cards_status_cancelled)
        else -> status.orEmpty()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        items.clear()
        boundLimits.clear()
        _binding = null
    }
}
