package xyz.digitalbank.demo.Fragments

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import xyz.digitalbank.demo.BuildConfig
import xyz.digitalbank.demo.Constants.ConstantsManager
import xyz.digitalbank.demo.R
import xyz.digitalbank.demo.databinding.FragmentAboutBinding

/** About the app (profile menu → About): version and configured server. */
class AboutFragment : Fragment() {

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        val binding = FragmentAboutBinding.inflate(inflater, container, false)
        binding.aboutVersion.text = getString(R.string.about_version, BuildConfig.VERSION_NAME)
        binding.aboutServer.text = getString(R.string.about_server, ConstantsManager.getBaseUrl(requireContext()))
        return binding.root
    }
}
