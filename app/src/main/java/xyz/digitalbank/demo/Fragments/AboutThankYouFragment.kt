package xyz.digitalbank.demo.Fragments

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import androidx.fragment.app.Fragment
import xyz.digitalbank.demo.Activity.MainActivity
import xyz.digitalbank.demo.R

class AboutThankYouFragment : Fragment() {

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        val view = inflater.inflate(R.layout.fragment_about_thank_you, container, false)

        val continueBtn = view.findViewById<Button>(R.id.btnThankYouContinue)
        continueBtn.setOnClickListener {
            (requireActivity() as MainActivity)
                .switchFragmentWithAnimation(LoanDashboardFragment())
        }

        return view
    }
}