package com.llamacorp.equate.ui

import android.app.Dialog
import android.graphics.Typeface
import android.os.Bundle
import android.text.InputType
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.BaseAdapter
import android.widget.ListView
import android.widget.TextView
import androidx.core.view.isVisible
import androidx.core.view.updateLayoutParams
import androidx.core.view.updatePadding
import androidx.core.widget.doAfterTextChanged
import androidx.fragment.app.DialogFragment
import androidx.fragment.app.activityViewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.google.android.material.R as M
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.llamacorp.equate.R
import com.llamacorp.equate.core.Basis
import com.llamacorp.equate.core.Category
import com.llamacorp.equate.core.DecimalMath
import com.llamacorp.equate.core.Selection
import com.llamacorp.equate.core.Side
import com.llamacorp.equate.databinding.DialogPickerBinding
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

enum class PickerMode { SOURCE, TARGET, MORE, YEAR }

private data class Choice(val label: String, val code: String, val detail: String, val selected: Boolean,
    val local: String? = null)
private class Choices : BaseAdapter() {
    var rows = listOf<Choice>()
        set(value) {
            field = value
            notifyDataSetChanged()
        }
    override fun getCount() = rows.size
    override fun getItem(position: Int) = rows[position]
    override fun getItemId(position: Int) = position.toLong()
    override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
        val view = convertView ?: LayoutInflater.from(parent.context).inflate(R.layout.item_choice, parent, false)
        val title = view.findViewById<TextView>(android.R.id.text1)
        val detail = view.findViewById<TextView>(R.id.detail)
        val row = rows[position]
        title.text = row.label
        val localized = view.findViewById<TextView>(R.id.localized_unit)
        localized.isVisible = row.local != null
        localized.text = row.local
        title.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, if (row.local == null) 16f else 12f)
        title.minHeight = title.dp(if (row.local == null) 42 else 21)
        // The name is itself an accessible click target. Tapping the preview also selects the row.
        title.setOnClickListener {
            val list = parent as ListView
            val index = list.getPositionForView(view)
            if (index in rows.indices) list.performItemClick(view, index, getItemId(index))
        }
        title.isFocusable = false
        title.typeface = if (row.selected) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
        title.setTextColor(view.tone(if (row.selected) M.attr.colorOnPrimaryContainer else M.attr.colorOnSurface))
        detail.text = row.detail
        detail.setTextColor(view.tone(if (row.selected) M.attr.colorOnPrimaryContainer else M.attr.colorOnSurfaceVariant))
        view.background = if (row.selected) shape(view.tone(M.attr.colorPrimaryContainer), view.dp(15)) else null
        return view
    }
}

class PickerDialog : DialogFragment() {
    private val vm by activityViewModels<ConverterViewModel>()
    private val mode by lazy { PickerMode.valueOf(requireNotNull(requireArguments().getString("mode"))) }
    private val years get() = mode == PickerMode.YEAR
    private var second = false
    private val side get() = if (second) Side.TO else Side.FROM
    private val method get() = if (second) Basis.ANNUAL_RATE else Basis.PURCHASING_POWER
    private var ui: DialogPickerBinding? = null

    override fun onCreateDialog(savedInstanceState: Bundle?): Dialog {
        val b = DialogPickerBinding.inflate(layoutInflater)
        ui = b
        val adapter = Choices()
        val draft = vm.state.value.draft
        second = savedInstanceState?.getBoolean("second") ?: if (years) {
            draft.selection.basis == Basis.ANNUAL_RATE
        } else mode == PickerMode.TARGET
        b.root.requestFocus()
        b.title.setText(when {
            years -> R.string.year_title
            draft.category == Category.CURRENCY -> R.string.picker_currency
            else -> R.string.picker_title
        })
        b.close.setOnClickListener { dismiss() }
        b.choices.adapter = adapter
        b.choices.emptyView = b.empty
        val canReset = years && draft.selection.historical
        b.helper.isVisible = years
        b.normalRates.isVisible = canReset
        b.root.addOnLayoutChangeListener { view, _, top, _, bottom, _, oldTop, _, oldBottom ->
            val height = bottom - top
            if (height == oldBottom - oldTop || height <= 0) return@addOnLayoutChangeListener
            val short = height < view.dp(318)
            val tiny = height < view.dp(180)
            b.heading.isVisible = height >= view.dp(226)
            b.helper.isVisible = years && height >= view.dp(405)
            b.segment.isVisible = !tiny
            b.normalRates.isVisible = canReset && height >= view.dp(246)
            val padding = view.dp(if (short) 2 else 12)
            view.updatePadding(top = padding, bottom = padding)
            b.search.updateLayoutParams<LinearLayout.LayoutParams> {
                topMargin = view.dp(if (short) 2 else 8)
                bottomMargin = topMargin
                this.height = view.dp(if (tiny) 39 else 48)
            }
        }
        b.normalRates.setOnClickListener {
            vm.year(draft.selection.year, Basis.CURRENT)
            dismiss()
        }
        b.search.background = shape(b.root.tone(M.attr.colorSecondaryContainer), b.root.dp(16))
        if (years) {
            b.firstSegment.setText(R.string.basis_cpi)
            b.secondSegment.setText(R.string.basis_annual)
            b.search.inputType = InputType.TYPE_CLASS_NUMBER
            b.empty.setText(R.string.year_empty)
        }
        b.segment.check(if (second) R.id.second_segment else R.id.first_segment)
        fun rebuild() {
            val query = b.search.text?.toString()?.trim().orEmpty()
            if (years) b.search.setHint(if (second) R.string.annual_hint else R.string.year_hint)
            b.helper.setText(if (second) R.string.annual_note else R.string.cpi_note)
            adapter.rows = if (years) yearRows(query) else unitRows(query)
        }
        b.segment.addOnButtonCheckedListener { _, id, checked ->
            if (checked) {
                second = id == R.id.second_segment
                rebuild()
            }
        }
        b.search.doAfterTextChanged {
            rebuild()
            b.choices.setSelection(0)
        }
        b.choices.setOnItemClickListener { _, _, position, _ ->
            val code = adapter.getItem(position).code
            if (years) vm.year(code.toInt(), method) else vm.choose(code, side, mode == PickerMode.MORE)
            dismiss()
        }
        rebuild()
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                vm.state.map { it.rates.book }.distinctUntilChanged().collect {
                    if (ui === b) rebuild()
                }
            }
        }
        return MaterialAlertDialogBuilder(requireContext(), R.style.EquateDialog)
            .setBackgroundInsetStart(0).setBackgroundInsetEnd(0)
            .setBackgroundInsetTop(0).setBackgroundInsetBottom(0)
            .setView(b.root).create()
    }

    override fun onStart() {
        super.onStart()
        val config = resources.configuration
        val height = if (config.screenHeightDp < 520) config.screenHeightDp - 24
            else minOf(675, config.screenHeightDp - 84)
        dialog?.window?.apply {
            setLayout(requireContext().dp(minOf(480, config.screenWidthDp - 32)), requireContext().dp(height))
            @Suppress("DEPRECATION") // Also resize floating dialogs on API 26–29.
            setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN or
                WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putBoolean("second", second)
        super.onSaveInstanceState(outState)
    }

    override fun onDestroyView() {
        ui = null
        super.onDestroyView()
    }

    private fun unitRows(query: String): List<Choice> {
        val draft = vm.state.value.draft
        val pair = draft.selection
        val active = if (second) pair.to else pair.from
        val matches = draft.category.search(query)
        val localized = if (query.isBlank()) emptyList() else draft.category.units.filter {
            requireContext().unitLabel(it).contains(query, ignoreCase = true)
        }
        return (matches + localized).distinct().map { unit ->
            val (preview, value) = vm.sample(unit.symbol, side, mode == PickerMode.MORE)
            val text = if (value == null) getString(R.string.no_quote) else getString(
                R.string.rate_preview, preview.fromLabel(), DecimalMath.display(value, 6), preview.toLabel()
            )
            val local = requireContext().unitLabel(unit)
            // Keep the stable English name as the selectable android:id/text1 item.
            Choice(unit.name, unit.symbol, text, unit.symbol == active, local.takeUnless { it == unit.name })
        }
    }

    private fun yearRows(query: String): List<Choice> {
        val screen = vm.state.value
        val pair = screen.draft.selection
        val book = screen.rates.book
        val allYears = if (second) 1960..2025 else 1913..2025
        val pinned = pair.year.takeIf { it in allYears } ?: 1975
        val order = listOf(pinned) + allYears.reversed().filterNot { it == pinned }
        val target = if (pair.to == Selection.PAST) pair.from else pair.to
        return order.filter { it.toString().contains(query) }.map { year ->
            val label = if (second) {
                book?.annual?.get(year)?.get(target)?.let {
                    getString(R.string.annual_entry, DecimalMath.display(it, 7), target)
                } ?: getString(R.string.no_quote)
            } else getString(R.string.cpi_entry, book?.cpi?.get(year)?.toPlainString().orEmpty())
            Choice(year.toString(), year.toString(), label, year == pair.year)
        }
    }

    companion object {
        fun forMode(mode: PickerMode) = PickerDialog().apply { arguments = Bundle().apply { putString("mode", mode.name) } }
    }
}
