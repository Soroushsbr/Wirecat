package com.soroush.wirecat.ui

import android.app.AlertDialog
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import com.soroush.wirecat.R
import com.soroush.wirecat.databinding.FragmentSettingsBinding
import com.soroush.wirecat.util.LocaleUtils
import com.soroush.wirecat.util.PrefsManager

class SettingsFragment : Fragment() {

    private data class LanguageOption(val tag: String, val labelRes: Int)

    private val languageOptions = listOf(
        LanguageOption(LocaleUtils.LANGUAGE_ENGLISH, R.string.language_english),
        LanguageOption(LocaleUtils.LANGUAGE_PERSIAN, R.string.language_persian),
        LanguageOption(LocaleUtils.LANGUAGE_INDONESIAN, R.string.language_indonesian),
        LanguageOption(LocaleUtils.LANGUAGE_SPANISH, R.string.language_spanish),
        LanguageOption(LocaleUtils.LANGUAGE_CHINESE_SIMPLIFIED, R.string.language_chinese_simplified),
        LanguageOption(LocaleUtils.LANGUAGE_ARABIC, R.string.language_arabic),
        LanguageOption(LocaleUtils.LANGUAGE_PORTUGUESE_BRAZIL, R.string.language_portuguese_brazil),
        LanguageOption(LocaleUtils.LANGUAGE_RUSSIAN, R.string.language_russian),
        LanguageOption(LocaleUtils.LANGUAGE_FRENCH, R.string.language_french),
        LanguageOption(LocaleUtils.LANGUAGE_GERMAN, R.string.language_german),
        LanguageOption(LocaleUtils.LANGUAGE_HINDI, R.string.language_hindi),
        LanguageOption(LocaleUtils.LANGUAGE_JAPANESE, R.string.language_japanese)
    )

    private var _binding: FragmentSettingsBinding? = null
    private val binding get() = _binding!!
    private lateinit var prefs: PrefsManager

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?
    ): View {
        _binding = FragmentSettingsBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        prefs = PrefsManager(requireContext())

        binding.header.headerTitle.text = getString(R.string.settings_title)
        binding.header.headerIcon.setImageResource(R.drawable.ic_settings)

        binding.switchDarkTheme.isChecked = prefs.isDarkTheme
        binding.switchDarkTheme.setOnCheckedChangeListener { _, isChecked ->
            if (isChecked != prefs.isDarkTheme) {
                prefs.isDarkTheme = isChecked
                requireActivity().recreate()
            }
        }

        binding.switchCapturePackets.isChecked = prefs.isMonitorCaptureEnabled
        binding.switchCapturePackets.setOnCheckedChangeListener { _, isChecked ->
            prefs.isMonitorCaptureEnabled = isChecked
        }

        updateLanguageLabel()
        binding.rowLanguage.setOnClickListener { showLanguagePicker() }

        binding.rowHistory.setOnClickListener {
            startActivity(Intent(requireContext(), HistoryActivity::class.java))
        }
        binding.rowPrivacy.setOnClickListener {
            startActivity(Intent(requireContext(), PrivacyPolicyActivity::class.java))
        }
        binding.rowDonate.setOnClickListener {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(getString(R.string.donate_url))))
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    private fun updateLanguageLabel() {
        val currentTag = LocaleUtils.currentLanguageTag(requireContext())
        val option = languageOptions.firstOrNull { it.tag == currentTag } ?: languageOptions.first()
        binding.textCurrentLanguage.text = getString(option.labelRes)
    }

    private fun showLanguagePicker() {
        val currentTag = LocaleUtils.currentLanguageTag(requireContext())
        val options = languageOptions.map { getString(it.labelRes) }.toTypedArray()
        val currentIndex = languageOptions.indexOfFirst { it.tag == currentTag }.coerceAtLeast(0)
        AlertDialog.Builder(requireContext())
            .setTitle(R.string.settings_language)
            .setSingleChoiceItems(options, currentIndex) { dialog, which ->
                dialog.dismiss()
                LocaleUtils.setLanguage(languageOptions[which].tag)
            }
            .setNegativeButton(R.string.not_now, null)
            .show()
    }
}
