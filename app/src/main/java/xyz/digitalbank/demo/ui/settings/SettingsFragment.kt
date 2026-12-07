package xyz.digitalbank.demo.ui.settings

import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.snackbar.Snackbar
import xyz.digitalbank.demo.BuildConfig
import xyz.digitalbank.demo.Constants.ConstantsManager
import xyz.digitalbank.demo.Fragments.ConstantsEditActivity
import xyz.digitalbank.demo.R
import xyz.digitalbank.demo.Services.MyInterface
import xyz.digitalbank.demo.databinding.ComponentSettingsRowBinding
import xyz.digitalbank.demo.databinding.FragmentSettingsBinding
import xyz.digitalbank.demo.databinding.ItemCurrencyBinding
import xyz.digitalbank.demo.ui.common.DisplayCurrency
import xyz.digitalbank.demo.ui.common.EmptySpec
import xyz.digitalbank.demo.ui.common.MoneyFormat
import xyz.digitalbank.demo.ui.common.Nav
import xyz.digitalbank.demo.ui.common.StateView
import xyz.digitalbank.demo.ui.common.TitledScreen
import xyz.digitalbank.demo.ui.common.UiState
import xyz.digitalbank.demo.ui.common.collectWhileStarted

/** Settings: display currency, server URLs, demo data, app version, sign out. */
class SettingsFragment : Fragment(), TitledScreen {

    private var _binding: FragmentSettingsBinding? = null
    private val binding get() = _binding!!
    private val viewModel: SettingsViewModel by viewModels()
    private lateinit var currencyState: StateView

    override val screenTitle: CharSequence get() = getString(R.string.title_settings)

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = FragmentSettingsBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        currencyState = StateView(binding.settingsCurrencyState, binding.settingsCurrencyList)

        binding.settingsServerUrls.bindRow(R.drawable.ic_dns, R.string.settings_server_urls) {
            startActivity(Intent(requireContext(), ConstantsEditActivity::class.java))
        }
        binding.settingsCreateData.bindRow(R.drawable.ic_add_circle, R.string.settings_create_data, R.string.settings_create_data_text) {
            confirm(R.string.settings_create_data, R.string.settings_create_data_confirm, R.string.action_create) {
                viewModel.createDemoData()
            }
        }
        binding.settingsDeleteData.bindRow(R.drawable.ic_delete, R.string.settings_delete_data, R.string.settings_delete_data_text) {
            confirm(R.string.settings_delete_data, R.string.settings_delete_data_confirm, R.string.action_delete) {
                viewModel.deleteMyData()
            }
        }
        binding.settingsAppVersion.bindRow(R.drawable.ic_info, R.string.settings_app_version, onClick = null)
        binding.settingsAppVersion.settingsRowValue.text = getString(R.string.settings_app_version_value, BuildConfig.VERSION_NAME, BuildConfig.VERSION_CODE)
        binding.settingsAppVersion.settingsRowValue.isVisible = true
        binding.settingsSignOut.setOnClickListener { (activity as? MyInterface)?.logout() }

        collectWhileStarted(viewModel.currencies) { renderCurrencies(it) }
        collectWhileStarted(MoneyFormat.currency) { renderCurrencies(viewModel.currencies.value) }
        collectWhileStarted(viewModel.busy) { busy ->
            binding.settingsProgress.isVisible = busy
            binding.settingsCreateData.root.isEnabled = !busy
            binding.settingsDeleteData.root.isEnabled = !busy
        }
        collectWhileStarted(viewModel.events) { event ->
            val text = when (event) {
                is SettingsViewModel.Event.Message -> event.text
                SettingsViewModel.Event.CurrencySaved -> getString(R.string.settings_currency_saved, MoneyFormat.current.label)
                SettingsViewModel.Event.DataCreated -> getString(R.string.settings_create_data_done)
                SettingsViewModel.Event.DataDeleted -> getString(R.string.settings_delete_data_done)
            }
            if (event is SettingsViewModel.Event.DataCreated || event is SettingsViewModel.Event.DataDeleted) {
                Nav.refreshNotificationBadge(activity)
            }
            Snackbar.make(binding.root, text, Snackbar.LENGTH_LONG).show()
        }
    }

    override fun onResume() {
        super.onResume()
        binding.settingsServerUrls.settingsRowValue.text = ConstantsManager.getBaseUrl(requireContext())
        binding.settingsServerUrls.settingsRowValue.isVisible = true
    }

    private fun renderCurrencies(state: UiState<List<DisplayCurrency>>) {
        currencyState.render(
            state,
            empty = EmptySpec(getString(R.string.settings_currency_empty)),
            onRetry = viewModel::loadCurrencies,
        ) { list ->
            val container = binding.settingsCurrencyList
            container.removeAllViews()
            val selected = MoneyFormat.current.code
            list.forEach { currency ->
                val row = ItemCurrencyBinding.inflate(layoutInflater, container, false)
                row.settingsCurrencyFlag.text = currency.flagEmoji ?: currency.code.take(3)
                row.settingsCurrencyFlag.textSize = if (currency.flagEmoji != null) 20f else 11f
                row.settingsCurrencyLabel.text = currency.label
                row.settingsCurrencyCode.text = getString(R.string.settings_currency_code_symbol, currency.code, currency.symbol)
                val isSelected = currency.code == selected
                row.settingsCurrencyCheck.visibility = if (isSelected) View.VISIBLE else View.INVISIBLE
                row.root.isSelected = isSelected
                row.root.tag = currency.code
                row.root.contentDescription = getString(
                    if (isSelected) R.string.settings_currency_row_selected else R.string.settings_currency_row,
                    currency.label, currency.code,
                )
                row.root.setOnClickListener { viewModel.selectCurrency(currency.code) }
                container.addView(row.root)
            }
        }
    }

    private fun ComponentSettingsRowBinding.bindRow(icon: Int, title: Int, value: Int? = null, onClick: (() -> Unit)?) {
        settingsRowIcon.setImageResource(icon)
        settingsRowTitle.setText(title)
        settingsRowValue.isVisible = value != null
        value?.let { settingsRowValue.setText(it) }
        settingsRowChevron.isVisible = onClick != null
        root.isClickable = onClick != null
        root.isFocusable = onClick != null
        if (onClick != null) root.setOnClickListener { onClick() } else root.background = null
    }

    private fun confirm(title: Int, message: Int, positive: Int, action: () -> Unit) {
        MaterialAlertDialogBuilder(requireContext())
            .setTitle(title)
            .setMessage(message)
            .setNegativeButton(R.string.action_cancel, null)
            .setPositiveButton(positive) { _, _ -> action() }
            .show()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
