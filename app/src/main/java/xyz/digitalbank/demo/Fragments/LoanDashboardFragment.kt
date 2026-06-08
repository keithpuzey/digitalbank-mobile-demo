package xyz.digitalbank.demo.Fragments

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import androidx.fragment.app.Fragment
import xyz.digitalbank.demo.Activity.MainActivity
import xyz.digitalbank.demo.R

class LoanDashboardFragment : Fragment() {

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {

        val view = inflater.inflate(R.layout.fragment_loan_dashboard, container, false)

        val aboutCard = view.findViewById<LinearLayout>(R.id.cardAbout)
        val loanCard = view.findViewById<LinearLayout>(R.id.cardLoanCalc)

        aboutCard.setOnClickListener {
            (requireActivity() as MainActivity)
                .switchFragmentWithAnimation(AboutFlowFragment())
        }

        loanCard.setOnClickListener {
            (requireActivity() as MainActivity)
                .switchFragmentWithAnimation(LoanCalculatorFragment())
        }

        return view
    }
}
