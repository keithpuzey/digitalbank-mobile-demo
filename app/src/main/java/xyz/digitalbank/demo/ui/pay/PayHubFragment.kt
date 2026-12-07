package xyz.digitalbank.demo.ui.pay

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import xyz.digitalbank.demo.R
import xyz.digitalbank.demo.databinding.FragmentPayHubBinding
import xyz.digitalbank.demo.ui.common.Destination
import xyz.digitalbank.demo.ui.common.Nav
import xyz.digitalbank.demo.ui.common.TitledScreen
import xyz.digitalbank.demo.ui.common.Tone
import xyz.digitalbank.demo.ui.common.bind

/** Pay tab root: large tiles for every way to move money. */
class PayHubFragment : Fragment(), TitledScreen {

    private var _binding: FragmentPayHubBinding? = null
    private val binding get() = _binding!!

    override val screenTitle: CharSequence get() = getString(R.string.title_pay)

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = FragmentPayHubBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        val go = { destination: Destination -> { Nav.go(requireActivity(), destination) } }
        binding.payTileSendMoney.bind(
            getString(R.string.title_send_money), getString(R.string.pay_tile_send_money_text), R.drawable.ic_send, Tone.PRIMARY,
            go(Destination.SEND_MONEY),
        )
        binding.payTileBillPay.bind(
            getString(R.string.title_bill_pay), getString(R.string.pay_tile_bill_pay_text), R.drawable.ic_receipt, Tone.INFO,
            go(Destination.BILL_PAY),
        )
        binding.payTileTransfer.bind(
            getString(R.string.title_transfer), getString(R.string.pay_tile_transfer_text), R.drawable.ic_swap_horiz, Tone.SUCCESS,
        ) { Nav.open(this, TransferBetweenAccountsFragment()) }
        binding.payTileDeposit.bind(
            getString(R.string.title_deposit_withdraw), getString(R.string.pay_tile_deposit_text), R.drawable.ic_arrow_downward, Tone.WARNING,
            go(Destination.DEPOSIT_WITHDRAW),
        )
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
