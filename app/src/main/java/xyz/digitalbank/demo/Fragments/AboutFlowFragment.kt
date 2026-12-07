package xyz.digitalbank.demo.Fragments

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import xyz.digitalbank.demo.Activity.MainActivity
import xyz.digitalbank.demo.R

class AboutFlowFragment : Fragment() {

    private var stepIndex = 0

    private lateinit var progressBar: ProgressBar
    private lateinit var btnContinue: Button

    private lateinit var stepIntro: LinearLayout
    private lateinit var stepWebsite: LinearLayout
    private lateinit var stepActivity: LinearLayout
    private lateinit var stepEmployees: LinearLayout
    private lateinit var stepIntl: LinearLayout
    private lateinit var stepRevenue: LinearLayout

    private lateinit var websiteInput: EditText

    private lateinit var activity0: LinearLayout
    private lateinit var activity1: LinearLayout
    private lateinit var activity2: LinearLayout
    private lateinit var activity3: LinearLayout

    private lateinit var emp0: LinearLayout
    private lateinit var emp1: LinearLayout
    private lateinit var emp2: LinearLayout
    private lateinit var emp3: LinearLayout

    private lateinit var btnYesIntl: Button
    private lateinit var btnNoIntl: Button

    private lateinit var revGoods: CheckBox
    private lateinit var revServices: CheckBox
    private lateinit var revInvoices: CheckBox
    private lateinit var revMarketplace: CheckBox
    private lateinit var revSubs: CheckBox
    private lateinit var revGrants: CheckBox
    private lateinit var revInvestments: CheckBox
    private lateinit var revOther: CheckBox

    private var selectedActivity = 0
    private var selectedEmployees = 0
    private var selectedIntl = true

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        val view = inflater.inflate(R.layout.fragment_about_flow, container, false)

        progressBar = view.findViewById(R.id.aboutProgress)
        btnContinue = view.findViewById(R.id.btnContinueAbout)

        stepIntro = view.findViewById(R.id.stepIntro)
        stepWebsite = view.findViewById(R.id.stepWebsite)
        stepActivity = view.findViewById(R.id.stepActivity)
        stepEmployees = view.findViewById(R.id.stepEmployees)
        stepIntl = view.findViewById(R.id.stepIntl)
        stepRevenue = view.findViewById(R.id.stepRevenue)

        websiteInput = view.findViewById(R.id.websiteInput)

        activity0 = view.findViewById(R.id.activity0)
        activity1 = view.findViewById(R.id.activity1)
        activity2 = view.findViewById(R.id.activity2)
        activity3 = view.findViewById(R.id.activity3)

        emp0 = view.findViewById(R.id.emp0)
        emp1 = view.findViewById(R.id.emp1)
        emp2 = view.findViewById(R.id.emp2)
        emp3 = view.findViewById(R.id.emp3)

        btnYesIntl = view.findViewById(R.id.btnYesIntl)
        btnNoIntl = view.findViewById(R.id.btnNoIntl)

        revGoods = view.findViewById(R.id.revGoods)
        revServices = view.findViewById(R.id.revServices)
        revInvoices = view.findViewById(R.id.revInvoices)
        revMarketplace = view.findViewById(R.id.revMarketplace)
        revSubs = view.findViewById(R.id.revSubs)
        revGrants = view.findViewById(R.id.revGrants)
        revInvestments = view.findViewById(R.id.revInvestments)
        revOther = view.findViewById(R.id.revOther)

        // defaults
        revGoods.isChecked = true
        revInvoices.isChecked = true

        setupSelections()

        btnContinue.setOnClickListener {
            if (stepIndex < 5) {
                stepIndex++
                renderStep()
            } else {
                (requireActivity() as MainActivity)
                    .switchFragmentWithAnimation(AboutThankYouFragment())
            }
        }

        renderStep()
        return view
    }

    private fun renderStep() {
        stepIntro.visibility = View.GONE
        stepWebsite.visibility = View.GONE
        stepActivity.visibility = View.GONE
        stepEmployees.visibility = View.GONE
        stepIntl.visibility = View.GONE
        stepRevenue.visibility = View.GONE

        when (stepIndex) {
            0 -> {
                progressBar.progress = 12
                stepIntro.visibility = View.VISIBLE
            }
            1 -> {
                progressBar.progress = 22
                stepWebsite.visibility = View.VISIBLE
            }
            2 -> {
                progressBar.progress = 44
                stepActivity.visibility = View.VISIBLE
            }
            3 -> {
                progressBar.progress = 62
                stepEmployees.visibility = View.VISIBLE
            }
            4 -> {
                progressBar.progress = 80
                stepIntl.visibility = View.VISIBLE
            }
            5 -> {
                progressBar.progress = 100
                stepRevenue.visibility = View.VISIBLE
            }
        }
    }

    private fun setupSelections() {
        activity0.setOnClickListener { selectActivity(0) }
        activity1.setOnClickListener { selectActivity(1) }
        activity2.setOnClickListener { selectActivity(2) }
        activity3.setOnClickListener { selectActivity(3) }
        selectActivity(0)

        emp0.setOnClickListener { selectEmployees(0) }
        emp1.setOnClickListener { selectEmployees(1) }
        emp2.setOnClickListener { selectEmployees(2) }
        emp3.setOnClickListener { selectEmployees(3) }
        selectEmployees(0)

        btnYesIntl.setOnClickListener { selectIntl(true) }
        btnNoIntl.setOnClickListener { selectIntl(false) }
        selectIntl(true)
    }

    private fun selectActivity(index: Int) {
        selectedActivity = index
        val all = listOf(activity0, activity1, activity2, activity3)
        all.forEachIndexed { i, item ->
            item.background = ContextCompat.getDrawable(
                requireContext(),
                if (i == index) R.drawable.option_selected else R.drawable.option_default
            )
        }
    }

    private fun selectEmployees(index: Int) {
        selectedEmployees = index
        val all = listOf(emp0, emp1, emp2, emp3)
        all.forEachIndexed { i, item ->
            item.background = ContextCompat.getDrawable(
                requireContext(),
                if (i == index) R.drawable.option_selected else R.drawable.option_default
            )
        }
    }

    private fun selectIntl(isYes: Boolean) {
        selectedIntl = isYes

        btnYesIntl.background = ContextCompat.getDrawable(
            requireContext(),
            if (isYes) R.drawable.toggle_selected else R.drawable.toggle_default
        )
        btnNoIntl.background = ContextCompat.getDrawable(
            requireContext(),
            if (!isYes) R.drawable.toggle_selected else R.drawable.toggle_default
        )

        val selected = ContextCompat.getColor(requireContext(), R.color.db_on_primary_container)
        val normal = ContextCompat.getColor(requireContext(), R.color.db_on_surface)
        btnYesIntl.setTextColor(if (isYes) selected else normal)
        btnNoIntl.setTextColor(if (!isYes) selected else normal)
    }
}