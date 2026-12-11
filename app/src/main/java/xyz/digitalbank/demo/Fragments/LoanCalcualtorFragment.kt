package xyz.digitalbank.demo.Fragments

import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.SeekBar
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import xyz.digitalbank.demo.R
import java.text.NumberFormat
import java.util.Locale
import kotlin.math.abs
import kotlin.math.pow

class LoanCalculatorFragment : Fragment() {

    private var selectedTerm = 36
    private val apr = 0.062
    private val loanCapacity = 3257.94

    // Prevent slider/input infinite update loop
    private var isUpdating = false

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {

        val view = inflater.inflate(R.layout.fragment_loan_calculator, container, false)

        val amountInput = view.findViewById<EditText>(R.id.amountInput)
        val slider = view.findViewById<SeekBar>(R.id.amountSlider)

        val quoteAmount = view.findViewById<TextView>(R.id.quoteAmount)
        val quoteMeta = view.findViewById<TextView>(R.id.quoteMeta)

        val monthlyText = view.findViewById<TextView>(R.id.monthlyPayment)
        val totalText = view.findViewById<TextView>(R.id.totalRepayable)
        val interestText = view.findViewById<TextView>(R.id.totalInterest)

        val affordabilityCard = view.findViewById<LinearLayout>(R.id.affordabilityCard)
        val affordabilityState = view.findViewById<TextView>(R.id.affordabilityState)
        val affordMonthly = view.findViewById<TextView>(R.id.affordMonthly)
        val headroomText = view.findViewById<TextView>(R.id.headroomText)
        val affordMeter = view.findViewById<ProgressBar>(R.id.affordMeter)

        val term12 = view.findViewById<Button>(R.id.term12)
        val term24 = view.findViewById<Button>(R.id.term24)
        val term36 = view.findViewById<Button>(R.id.term36)
        val term48 = view.findViewById<Button>(R.id.term48)
        val term60 = view.findViewById<Button>(R.id.term60)

        val lockBtn = view.findViewById<Button>(R.id.btnLock)

        val termButtons = listOf(term12, term24, term36, term48, term60)

        fun currentPrincipal(): Double {
            val raw = amountInput.text.toString().replace("[^\\d]".toRegex(), "")
            val value = raw.toDoubleOrNull() ?: 35000.0
            return value.coerceIn(10000.0, 75000.0)
        }

        fun calculate() {
            val principal = currentPrincipal()

            val monthly = amortizedMonthly(principal, apr, selectedTerm)
            val total = monthly * selectedTerm
            val interest = total - principal
            val headroom = loanCapacity - monthly

            quoteAmount.text = fmtWhole(principal)
            quoteMeta.text = "$selectedTerm months • 6.2% APR • fixed rate"

            monthlyText.text = fmt(monthly)
            totalText.text = fmt(total)
            interestText.text = fmt(interest)

            affordMonthly.text = "${fmt(monthly)} / mo"

            val ratio = (monthly / loanCapacity).coerceAtMost(1.25)
            affordMeter.progress = (ratio * 100).toInt().coerceAtMost(100)

            if (headroom >= 0) {
                affordabilityCard.setBackgroundColor(color(R.color.tone_success_bg))
                affordabilityState.text = "Within affordable range"
                affordabilityState.setTextColor(color(R.color.tone_success_fg))
                headroomText.text = "Affordable headroom: ${fmt(headroom)} / mo"
            } else {
                affordabilityCard.setBackgroundColor(color(R.color.tone_danger_bg))
                affordabilityState.text = "Outside affordable range"
                affordabilityState.setTextColor(color(R.color.tone_danger_fg))
                headroomText.text = "Over by ${fmt(abs(headroom))} / mo"
            }
        }

        fun setSelectedTerm(term: Int) {
            selectedTerm = term

            termButtons.forEach { button ->
                button.background = ContextCompat.getDrawable(requireContext(), R.drawable.term_default)
                button.setTextColor(color(R.color.db_on_surface))
            }

            val selectedButton = when (term) {
                12 -> term12
                24 -> term24
                36 -> term36
                48 -> term48
                else -> term60
            }

            selectedButton.background = ContextCompat.getDrawable(requireContext(), R.drawable.term_selected)
            selectedButton.setTextColor(color(R.color.db_on_primary_container))

            calculate()
        }

        // Slider range: 10,000 -> 75,000
        slider.max = 65000
        slider.progress = 25000 // default = 35000 - 10000

        // Slider -> input
        slider.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                if (!fromUser || isUpdating) return

                isUpdating = true

                val value = 10000 + progress
                amountInput.setText(value.toString())
                amountInput.setSelection(amountInput.text.length)

                calculate()

                isUpdating = false
            }

            override fun onStartTrackingTouch(seekBar: SeekBar?) {}
            override fun onStopTrackingTouch(seekBar: SeekBar?) {}
        })

        // Input -> slider
        amountInput.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}

            override fun afterTextChanged(s: Editable?) {
                if (isUpdating) return

                val raw = s?.toString()?.replace("[^\\d]".toRegex(), "") ?: return
                if (raw.isEmpty()) return

                val value = raw.toDoubleOrNull() ?: return
                val clamped = value.coerceIn(10000.0, 75000.0)

                isUpdating = true

                slider.progress = (clamped - 10000).toInt()
                calculate()

                isUpdating = false
            }
        })

        // Term buttons
        term12.setOnClickListener { setSelectedTerm(12) }
        term24.setOnClickListener { setSelectedTerm(24) }
        term36.setOnClickListener { setSelectedTerm(36) }
        term48.setOnClickListener { setSelectedTerm(48) }
        term60.setOnClickListener { setSelectedTerm(60) }

        // Lock button
        lockBtn.setOnClickListener {
            com.google.android.material.snackbar.Snackbar.make(view, "Loan locked for 7 days", com.google.android.material.snackbar.Snackbar.LENGTH_SHORT).show()
        }

        // Initial state
        setSelectedTerm(36)

        return view
    }

    private fun amortizedMonthly(principal: Double, annualRate: Double, termMonths: Int): Double {
        val r = annualRate / 12
        return principal * (r / (1 - (1 + r).pow(-termMonths)))
    }

    private fun fmt(value: Double): String {
        return NumberFormat.getCurrencyInstance(Locale.UK).format(value)
    }

    private fun fmtWhole(value: Double): String {
        val nf = NumberFormat.getCurrencyInstance(Locale.UK)
        nf.maximumFractionDigits = 0
        nf.minimumFractionDigits = 0
        return nf.format(value)
    }

    private fun color(res: Int): Int = ContextCompat.getColor(requireContext(), res)
}
