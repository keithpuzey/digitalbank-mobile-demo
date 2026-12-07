package xyz.digitalbank.demo.ui.plan

import android.app.Application
import android.content.Context
import android.view.View
import android.widget.ArrayAdapter
import android.widget.AutoCompleteTextView
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.google.android.material.button.MaterialButton
import com.google.android.material.datepicker.CalendarConstraints
import com.google.android.material.datepicker.DateValidatorPointForward
import com.google.android.material.datepicker.MaterialDatePicker
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.progressindicator.LinearProgressIndicator
import com.google.android.material.snackbar.Snackbar
import com.google.android.material.textfield.TextInputLayout
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import xyz.digitalbank.demo.R
import xyz.digitalbank.demo.data.BankRepository
import xyz.digitalbank.demo.data.model.Account
import xyz.digitalbank.demo.data.model.Goal
import xyz.digitalbank.demo.ui.common.ApiResult
import xyz.digitalbank.demo.ui.common.MoneyFormat
import xyz.digitalbank.demo.ui.common.Tone
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

/** State of the form currently being submitted (drives the open form dialog). */
data class Submission(val busy: Boolean = false, val error: String? = null)

/** One-shot UI events of the Plan screens. */
sealed interface PlanEvent {
    /** Something failed or happened outside a form: show a snackbar. */
    data class Message(val text: String) : PlanEvent

    /** The open form succeeded: close it and show [text]. */
    data class FormDone(val text: String) : PlanEvent

    /** A contribution completed the goal: close the form and celebrate. */
    data class GoalReached(val goal: Goal) : PlanEvent
}

/** Base for Plan ViewModels: repository, form submission state and events. */
abstract class PlanViewModel(application: Application) : AndroidViewModel(application) {

    protected val repository = BankRepository(application)

    private val _submission = MutableStateFlow(Submission())
    val submission: StateFlow<Submission> = _submission.asStateFlow()

    private val _events = MutableSharedFlow<PlanEvent>(extraBufferCapacity = 4)
    val events: SharedFlow<PlanEvent> = _events.asSharedFlow()

    protected fun string(resId: Int, vararg args: Any): String = getApplication<Application>().getString(resId, *args)

    protected fun emit(event: PlanEvent) {
        _events.tryEmit(event)
    }

    fun resetSubmission() {
        if (!_submission.value.busy) _submission.value = Submission()
    }

    /**
     * Runs a form request: [Submission.busy] while running (submit buttons disabled), the error message in
     * [Submission.error] on failure, [onSuccess]'s event (and a reload when [reload] is set) on success.
     * With [inForm] = false errors are emitted as a [PlanEvent.Message] instead.
     */
    protected fun <T> submit(
        call: suspend () -> ApiResult<T>,
        inForm: Boolean = true,
        reload: (() -> Unit)? = null,
        onSuccess: (T) -> PlanEvent?,
    ) {
        if (_submission.value.busy) return
        _submission.value = Submission(busy = true)
        viewModelScope.launch {
            when (val result = call()) {
                is ApiResult.Success -> {
                    _submission.value = Submission()
                    onSuccess(result.data)?.let(::emit)
                    reload?.invoke()
                }
                is ApiResult.Error -> {
                    val message = if (result.isSessionExpired) null else result.message
                    if (inForm) {
                        _submission.value = Submission(error = message)
                    } else {
                        _submission.value = Submission()
                        message?.let { emit(PlanEvent.Message(it)) }
                    }
                }
            }
        }
    }
}

/** A form shown in a dialog with its own submit button (ids live in the form layout for Appium). */
class FormDialog(
    val dialog: AlertDialog,
    private val submit: MaterialButton,
    private val error: TextView,
    private val inputs: List<View>,
) {
    fun render(state: Submission) {
        submit.isEnabled = !state.busy
        inputs.forEach { it.isEnabled = !state.busy }
        dialog.setCancelable(!state.busy)
        error.text = state.error
        error.isVisible = !state.error.isNullOrBlank()
    }

    fun showError(message: String?) {
        error.text = message
        error.isVisible = !message.isNullOrBlank()
    }
}

fun Fragment.showForm(content: View): AlertDialog =
    MaterialAlertDialogBuilder(requireContext()).setView(content).create().also { it.show() }

fun Fragment.snackbar(text: CharSequence) {
    view?.let { Snackbar.make(it, text, Snackbar.LENGTH_LONG).show() }
}

/** Fills an exposed dropdown with [labels] (no filtering) and reports the selected index. */
fun AutoCompleteTextView.setOptions(labels: List<String>, selected: Int = -1, onSelected: (Int) -> Unit = {}) {
    setAdapter(ArrayAdapter(context, android.R.layout.simple_list_item_1, labels))
    if (selected in labels.indices) setText(labels[selected], false) else setText("", false)
    setOnItemClickListener { _, _, position, _ -> onSelected(position) }
}

/** "Everyday Checking · …0004 · $1,250.00" */
fun accountLabel(context: Context, account: Account): String = context.getString(
    R.string.plan_account_option,
    account.name.orEmpty(),
    PlanRules.maskedNumber(account.accountNumber),
    MoneyFormat.format(account.balance),
)

fun LinearProgressIndicator.showProgress(value: Int, tone: Tone) {
    setIndicatorColor(ContextCompat.getColor(context, tone.foreground))
    trackColor = ContextCompat.getColor(context, tone.background)
    progress = value
}

fun TextInputLayout.setErrorOrNull(message: CharSequence?) {
    error = message
    isErrorEnabled = message != null
}

/** Opens a Material date picker and writes the chosen date (YYYY-MM-DD) into the layout's edit text. */
fun Fragment.pickDate(layout: TextInputLayout, futureOnly: Boolean, tag: String) {
    val current = PlanRules.parseDate(layout.editText?.text?.toString())
    val builder = MaterialDatePicker.Builder.datePicker()
        .setTitleText(layout.hint)
        .setSelection((current ?: LocalDate.now()).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli())
    if (futureOnly) {
        val tomorrow = LocalDate.now().plusDays(1).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        builder.setCalendarConstraints(
            CalendarConstraints.Builder().setStart(tomorrow).setValidator(DateValidatorPointForward.from(tomorrow)).build(),
        )
        if (current == null) builder.setSelection(tomorrow)
    }
    val picker = builder.build()
    picker.addOnPositiveButtonClickListener { millis ->
        val date = Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate()
        layout.editText?.setText(date.toString())
        layout.setErrorOrNull(null)
    }
    picker.show(childFragmentManager, tag)
}
