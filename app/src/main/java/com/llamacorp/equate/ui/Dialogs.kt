package com.llamacorp.equate.ui

import android.app.Dialog
import android.content.res.Configuration
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import android.widget.BaseAdapter
import android.widget.ScrollView
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.view.isVisible
import androidx.fragment.app.DialogFragment
import androidx.fragment.app.activityViewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.google.android.material.color.DynamicColors
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.llamacorp.equate.R
import com.llamacorp.equate.core.Basis
import com.llamacorp.equate.core.Category
import com.llamacorp.equate.core.DecimalMath
import com.llamacorp.equate.data.Sync
import com.llamacorp.equate.databinding.DialogSettingsBinding
import com.llamacorp.equate.databinding.ItemHistoryBinding
import kotlinx.coroutines.launch
import java.time.format.DateTimeFormatter
import java.util.Locale

private fun DialogFragment.alert() = MaterialAlertDialogBuilder(requireContext(), R.style.EquateDialog)

class WelcomeDialog : DialogFragment() {
    private val vm by activityViewModels<ConverterViewModel>()
    override fun onCreateDialog(savedInstanceState: Bundle?): Dialog {
        isCancelable = false
        val scroll = ScrollView(requireContext())
        layoutInflater.inflate(R.layout.dialog_welcome, scroll, true)
        return alert().setView(scroll).setPositiveButton(R.string.ok) { _, _ ->
            vm.store.welcomed = true
        }.create()
    }
}

class CategoryDialog : DialogFragment() {
    private val vm by activityViewModels<ConverterViewModel>()
    override fun onCreateDialog(savedInstanceState: Bundle?): Dialog = alert().setTitle(R.string.categories)
        .setItems(Category.entries.map { it.title }.toTypedArray()) { _, index ->
            vm.category(Category.entries[index])
        }.setNegativeButton(R.string.close, null).create()
}

class HistoryDialog : DialogFragment() {
    private val vm by activityViewModels<ConverterViewModel>()
    override fun onCreateDialog(savedInstanceState: Bundle?): Dialog {
        vm.commitPending()
        val entries = vm.state.value.recent
        val builder = alert().setTitle(R.string.history).setNegativeButton(R.string.close, null)
        if (entries.isEmpty()) return builder.setMessage(R.string.history_empty).create()
        val adapter = object : BaseAdapter() {
            override fun getItem(i: Int) = entries[i]
            override fun getCount() = entries.size
            override fun getItemId(position: Int) = position.toLong()
            override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
                val row = if (convertView != null) ItemHistoryBinding.bind(convertView)
                    else ItemHistoryBinding.inflate(layoutInflater, parent, false)
                val entry = getItem(position)
                val draft = entry.draft
                row.timeLabel.text = if (entry.quoteDate.isBlank()) draft.category.title
                    else getString(R.string.record_heading, draft.category.title, entry.quoteDate)
                row.recordInput.text = getString(R.string.record_entry, draft.input, draft.selection.fromLabel())
                row.recordResult.text = getString(R.string.record_entry, DecimalMath.display(entry.result),
                    draft.selection.toLabel())
                return row.root
            }
        }
        return builder.setAdapter(adapter) { _, i -> vm.recall(entries[i]) }
            .setNeutralButton(R.string.history_clear) { _, _ ->
                ClearHistoryDialog().show(parentFragmentManager, "clear")
            }.create()
    }
}

class ClearHistoryDialog : DialogFragment() {
    private val vm by activityViewModels<ConverterViewModel>()
    override fun onCreateDialog(savedInstanceState: Bundle?) = alert()
        .setMessage(R.string.history_confirm).setNegativeButton(R.string.cancel, null)
        .setPositiveButton(R.string.history_clear) { _, _ -> vm.clearHistory() }.create()
}

class SettingsDialog : DialogFragment() {
    private val vm by activityViewModels<ConverterViewModel>()
    override fun onCreateDialog(savedInstanceState: Bundle?): Dialog {
        val b = DialogSettingsBinding.inflate(layoutInflater)
        val store = vm.store
        b.dynamic.isVisible = DynamicColors.isDynamicColorAvailable()
        b.dynamic.isChecked = store.dynamic
        b.haptics.isChecked = store.haptics
        b.themes.check(when (store.nightMode) {
            AppCompatDelegate.MODE_NIGHT_YES -> R.id.dark_theme
            AppCompatDelegate.MODE_NIGHT_NO -> R.id.light_theme
            else -> R.id.system_theme
        })
        return alert().setTitle(R.string.settings).setView(b.root)
            .setNeutralButton(R.string.data_information) { _, _ ->
                NoticesDialog().show(parentFragmentManager, "notices")
            }
            .setPositiveButton(R.string.done) { _, _ ->
                val host = requireActivity()
                val colorChanged = store.dynamic != b.dynamic.isChecked
                val mode = when (b.themes.checkedButtonId) {
                    R.id.dark_theme -> AppCompatDelegate.MODE_NIGHT_YES
                    R.id.light_theme -> AppCompatDelegate.MODE_NIGHT_NO
                    else -> AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM
                }
                store.haptics = b.haptics.isChecked
                store.dynamic = b.dynamic.isChecked
                store.nightMode = mode
                val previous = host.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
                val target = when (mode) {
                    AppCompatDelegate.MODE_NIGHT_YES -> Configuration.UI_MODE_NIGHT_YES
                    AppCompatDelegate.MODE_NIGHT_NO -> Configuration.UI_MODE_NIGHT_NO
                    else -> host.application.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
                }
                // Remove this fragment before activity state is saved. AppCompat already recreates
                // for a real night-mode transition, so only wallpaper-only changes need a restart.
                if (!parentFragmentManager.isStateSaved) dismissNow() else dismissAllowingStateLoss()
                AppCompatDelegate.setDefaultNightMode(mode)
                if (colorChanged && previous == target && !host.isFinishing) host.recreate()
            }.create()
    }
}

class NoticesDialog : DialogFragment() {
    override fun onCreateDialog(savedInstanceState: Bundle?) = alert()
        .setTitle(R.string.data_information)
        .setMessage(requireContext().assets.open("notices.txt").bufferedReader().use { it.readText() })
        .setNeutralButton(R.string.libraries) { _, _ ->
            LibrariesDialog().show(parentFragmentManager, "libraries")
        }
        .setPositiveButton(R.string.close, null).create()
}

class LibrariesDialog : DialogFragment() {
    override fun onCreateDialog(savedInstanceState: Bundle?): Dialog {
        val files = listOf("Apache-2.0.txt", "runtime-components.txt")
        val terms = files.joinToString("\n\n") { name ->
            requireContext().assets.open("licenses/$name").bufferedReader().use { it.readText() }
        }
        return alert().setTitle(R.string.libraries).setMessage(terms)
            .setPositiveButton(R.string.close, null).create()
    }
}

class RatesDialog : DialogFragment() {
    private val vm by activityViewModels<ConverterViewModel>()

    override fun onCreateDialog(savedInstanceState: Bundle?): Dialog {
        val dialog = alert().setTitle(R.string.rates).setMessage(R.string.loading)
            .setNegativeButton(R.string.close, null).setPositiveButton(R.string.refresh, null).create()
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                vm.state.collect { screen ->
                    val book = screen.rates.book
                    val pair = screen.draft.selection
                    val quoteDate = book?.latest?.date?.format(DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH))
                    val info = buildList {
                        if (quoteDate != null) add(getString(R.string.date_summary, quoteDate))
                        add(getString(when (screen.rates.sync) {
                            Sync.LOADING -> R.string.loading
                            Sync.OFFLINE -> R.string.offline
                            Sync.UPDATING -> R.string.refreshing
                            Sync.FAILED -> R.string.saved_rates
                            Sync.READY -> R.string.ready
                        }))
                        add("")
                        add(getString(when (pair.basis) {
                            Basis.CURRENT -> R.string.historical_hint
                            Basis.PURCHASING_POWER -> R.string.cpi_note
                            Basis.ANNUAL_RATE -> R.string.annual_note
                        }))
                        add("")
                        add(getString(R.string.source_caption))
                    }
                    dialog.setMessage(info.joinToString("\n"))
                    dialog.getButton(AlertDialog.BUTTON_POSITIVE)?.isEnabled = screen.rates.sync != Sync.UPDATING
                }
            }
        }
        return dialog
    }

    override fun onStart() {
        super.onStart()
        (dialog as AlertDialog).getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener { vm.refresh() }
    }
}
