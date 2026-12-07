package xyz.digitalbank.demo.ui.pay

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.widget.doAfterTextChanged
import androidx.fragment.app.viewModels
import com.google.android.material.bottomsheet.BottomSheetDialogFragment
import kotlinx.coroutines.flow.combine
import xyz.digitalbank.demo.data.model.BudgetCategory
import xyz.digitalbank.demo.databinding.BillPayAddPayeeSheetBinding
import xyz.digitalbank.demo.ui.common.collectWhileStarted

/** Add payee form (POST billpay/payees); state lives in the parent [BillPayViewModel]. */
class BillPayAddPayeeSheet : BottomSheetDialogFragment() {

    private var _binding: BillPayAddPayeeSheetBinding? = null
    private val binding get() = _binding!!
    private val viewModel: BillPayViewModel by viewModels(ownerProducer = { requireParentFragment() })

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = BillPayAddPayeeSheetBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        binding.billPayPayeeName.doAfterTextChanged { viewModel.clearPayeeFieldError(PayField.NAME) }
        binding.billPayPayeeAccountNumber.doAfterTextChanged { viewModel.clearPayeeFieldError(PayField.ACCOUNT_NUMBER) }
        binding.billPayPayeeSave.setOnClickListener {
            viewModel.addPayee(binding.billPayPayeeName.text?.toString(), binding.billPayPayeeAccountNumber.text?.toString())
        }
        binding.billPayPayeeCancel.setOnClickListener { dismiss() }

        collectWhileStarted(combine(viewModel.payeeForm, viewModel.categories) { f, c -> f to c }) { (form, categories) ->
            if (form.saved) {
                dismissAllowingStateLoss()
                return@collectWhileStarted
            }
            val choices = categories.ifEmpty { listOf(BudgetCategory(form.categoryCode, form.categoryCode)) }
            binding.billPayPayeeCategory.bindChoices(
                choices.map { it.name ?: it.code.orEmpty() },
                choices.indexOfFirst { it.code == form.categoryCode },
            ) { index -> choices[index].code?.let(viewModel::selectPayeeCategory) }
            binding.billPayPayeeNameLayout.showFieldError(form.fieldErrors[PayField.NAME])
            binding.billPayPayeeAccountNumberLayout.showFieldError(form.fieldErrors[PayField.ACCOUNT_NUMBER])
            binding.billPayPayeeFormError.textOrGone(form.error)
            binding.billPayPayeeSave.isEnabled = !form.busy
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    companion object {
        const val TAG = "bill_pay_add_payee"
    }
}
