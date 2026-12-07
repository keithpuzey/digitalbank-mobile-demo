package xyz.digitalbank.demo.ui.pay

import android.widget.TextView
import androidx.core.view.isVisible
import com.google.android.material.tabs.TabLayout
import com.google.android.material.textfield.MaterialAutoCompleteTextView
import com.google.android.material.textfield.TextInputLayout

/** Shows [error] under the field (or clears it). */
internal fun TextInputLayout.showFieldError(error: FieldError?) {
    this.error = error?.message(context)
}

/** Text or GONE when blank. */
internal fun TextView.textOrGone(value: CharSequence?) {
    text = value
    isVisible = !value.isNullOrBlank()
}

/**
 * Fills an exposed dropdown with [labels] (non-filtering) and shows the label at [selectedIndex].
 * [onSelect] receives the picked index.
 */
internal fun MaterialAutoCompleteTextView.bindChoices(labels: List<String>, selectedIndex: Int, onSelect: (Int) -> Unit) {
    if (tag != labels) {
        setSimpleItems(labels.toTypedArray())
        tag = labels
    }
    val text = labels.getOrNull(selectedIndex).orEmpty()
    if (this.text?.toString() != text) setText(text, false)
    setOnItemClickListener { _, _, position, _ -> onSelect(position) }
}

/** Gives every tab a stable view id (Appium) and reports selections; selects [selected] without a callback loop. */
internal fun TabLayout.setupSections(tabIds: List<Int>, selected: Int, onSelect: (Int) -> Unit) {
    tabIds.forEachIndexed { index, id -> getTabAt(index)?.view?.id = id }
    getTabAt(selected)?.select()
    clearOnTabSelectedListeners()
    addOnTabSelectedListener(object : TabLayout.OnTabSelectedListener {
        override fun onTabSelected(tab: TabLayout.Tab) = onSelect(tab.position)
        override fun onTabUnselected(tab: TabLayout.Tab) = Unit
        override fun onTabReselected(tab: TabLayout.Tab) = Unit
    })
}

internal fun TabLayout.selectSection(index: Int) {
    if (selectedTabPosition != index) getTabAt(index)?.select()
}
