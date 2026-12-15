package com.llamacorp.equate.ui

import android.app.Dialog
import android.graphics.Color
import android.os.Bundle
import android.view.View
import android.widget.TextView
import androidx.appcompat.content.res.AppCompatResources
import androidx.core.view.isVisible
import androidx.fragment.app.DialogFragment
import androidx.fragment.app.activityViewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.google.android.material.R as M
import com.llamacorp.equate.R
import com.llamacorp.equate.core.AppLanguage
import com.llamacorp.equate.core.RegionRules
import com.llamacorp.equate.databinding.DialogLanguageBinding
import kotlinx.coroutines.launch
import java.util.Locale

private const val LANGUAGE = "language-dialog"

internal fun DialogFragment.bindLanguage(root: View, vm: ConverterViewModel) {
    val button = root.findViewById<TextView>(R.id.language_button)
    button.setOnClickListener {
        val manager = parentFragmentManager
        if (!manager.isStateSaved && manager.findFragmentByTag(LANGUAGE) == null) {
            LanguageDialog().showNow(manager, LANGUAGE)
        }
    }
    lifecycleScope.launch {
        repeatOnLifecycle(Lifecycle.State.STARTED) {
            vm.language.state.collect { state ->
                val current = AppLanguage.forLocale(resources.configuration.locales[0]) ?: AppLanguage.EN
                val language = if (state.mode == RegionRules.IP) getString(R.string.language_ip)
                    else getString(R.string.language)
                button.text = getString(R.string.record_heading, language, current.nativeName)
            }
        }
    }
}

class LanguageDialog : DialogFragment() {
    private val vm by activityViewModels<ConverterViewModel>()

    override fun onCreateDialog(savedInstanceState: Bundle?): Dialog {
        val b = DialogLanguageBinding.inflate(layoutInflater)
        val options = mutableMapOf(RegionRules.SYSTEM to b.languageSystem, RegionRules.IP to b.languageAuto)
        AppLanguage.entries.forEach { language ->
            val view = layoutInflater.inflate(R.layout.item_language, b.languages, false) as TextView
            view.text = language.nativeName
            view.textLocale = Locale.forLanguageTag(language.tag)
            options[language.tag] = view
            b.languages.addView(view)
        }
        options.forEach { (mode, view) ->
            view.setOnClickListener {
                if (mode == RegionRules.IP) {
                    if (vm.language.state.value.mode == RegionRules.IP) vm.language.refresh(force = true)
                    else if (!parentFragmentManager.isStateSaved &&
                        parentFragmentManager.findFragmentByTag("ip-consent") == null) {
                        IpConsentDialog().showNow(parentFragmentManager, "ip-consent")
                    }
                } else {
                    val controller = vm.language
                    if (!parentFragmentManager.isStateSaved) dismissNow() else dismissAllowingStateLoss()
                    controller.select(mode)
                }
            }
        }
        b.languageRetry.setOnClickListener { vm.language.refresh(force = true) }
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                vm.language.state.collect { state ->
                    options.forEach { (mode, view) -> view.highlight(state.mode == mode) }
                    val ip = state.mode == RegionRules.IP
                    b.languageRetry.isVisible = ip
                    b.languageRetry.isEnabled = !state.checking
                    b.regionStatus.text = buildList {
                        if (!ip) add(getString(R.string.language_ip_hint))
                        else {
                            if (state.checking) add(getString(R.string.language_progress))
                            if (state.failed) add(getString(R.string.language_unavailable))
                            state.region?.let { code ->
                                val country = Locale.Builder().setRegion(code).build()
                                    .getDisplayCountry(resources.configuration.locales[0])
                                add(getString(R.string.language_region, country, code))
                                add(getString(R.string.checked_at, requireContext().localTime(state.checkedAt)))
                            }
                        }
                    }.joinToString("\n")
                }
            }
        }
        return alert()
            .setTitle(R.string.language_title).setView(b.root)
            .setNegativeButton(R.string.close, null).create()
    }

    private fun TextView.highlight(active: Boolean) {
        isSelected = active
        val ink = tone(if (active) M.attr.colorOnPrimaryContainer else M.attr.colorOnSurface)
        tile(if (active) tone(M.attr.colorPrimaryContainer) else Color.TRANSPARENT, ink, 14)
        val check = if (active) AppCompatResources.getDrawable(context, R.drawable.ic_check)
            ?.mutate()?.apply { setTint(ink) } else null
        setCompoundDrawablesRelativeWithIntrinsicBounds(null, null, check, null)
    }
}

class IpConsentDialog : DialogFragment() {
    private val vm by activityViewModels<ConverterViewModel>()
    override fun onCreateDialog(savedInstanceState: Bundle?): Dialog =
        alert()
            .setTitle(R.string.language_ip)
            .setMessage(R.string.language_consent)
            .setNegativeButton(R.string.cancel, null)
            .setPositiveButton(R.string.language_enable) { _, _ ->
                val controller = vm.language
                if (!parentFragmentManager.isStateSaved) dismissNow() else dismissAllowingStateLoss()
                controller.select(RegionRules.IP)
            }.create()
}
