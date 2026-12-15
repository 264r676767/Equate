package com.llamacorp.equate.ui

import android.app.Dialog
import android.content.ClipData
import android.content.ClipboardManager
import android.graphics.Color
import android.graphics.Rect
import android.os.Bundle
import android.util.TypedValue
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewTreeObserver
import android.view.WindowManager
import android.view.inputmethod.EditorInfo
import android.widget.LinearLayout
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
import com.google.android.material.snackbar.Snackbar
import com.llamacorp.equate.R
import com.llamacorp.equate.core.Basis
import com.llamacorp.equate.core.Category
import com.llamacorp.equate.core.DecimalMath
import com.llamacorp.equate.core.Problem
import com.llamacorp.equate.core.SmartConverter
import com.llamacorp.equate.core.SmartIssue
import com.llamacorp.equate.core.SmartOffer
import com.llamacorp.equate.core.SmartResponse
import com.llamacorp.equate.core.Suggestion
import com.llamacorp.equate.core.AppLanguage
import com.llamacorp.equate.databinding.DialogSmartBinding
import com.llamacorp.equate.databinding.ItemSmartBinding
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class SmartDialog : DialogFragment() {
    private val vm by activityViewModels<ConverterViewModel>()
    private val query = MutableStateFlow("")
    private var work: Job? = null
    private var primary: SmartOffer? = null
    private var removeObserver: (() -> Unit)? = null

    override fun onCreateDialog(savedInstanceState: Bundle?): Dialog {
        val b = DialogSmartBinding.inflate(layoutInflater)
        b.root.requestFocus()
        fun styleField(focused: Boolean) {
            b.smartField.background = shape(b.root.tone(M.attr.colorSurface), b.root.dp(17)).apply {
                setStroke(b.root.dp(if (focused) 2 else 1), b.root.tone(
                    if (focused) androidx.appcompat.R.attr.colorPrimary else M.attr.colorOutlineVariant))
            }
        }
        styleField(false)
        b.smartQuery.setOnFocusChangeListener { _, focused -> styleField(focused) }
        b.smartClose.setOnClickListener { dismiss() }
        b.smartQuery.doAfterTextChanged {
            if (query.value == it?.toString().orEmpty()) return@doAfterTextChanged
            primary = null
            b.smartOptions.isVisible = false
            b.smartClear.isVisible = !it.isNullOrEmpty()
            query.value = it?.toString().orEmpty()
        }
        b.smartQuery.setOnEditorActionListener { _, action, _ ->
            val selection = primary
            if (action == EditorInfo.IME_ACTION_DONE && selection != null) {
                applyOffer(selection)
                true
            } else false
        }
        b.smartClear.setOnClickListener { b.replace("") }
        b.smartPaste.setOnClickListener {
            val text = clipboard().primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.text
            if (text.isNullOrBlank()) {
                Snackbar.make(b.root, R.string.smart_clip_empty, Snackbar.LENGTH_SHORT).show()
            } else b.replace(limit(text))
        }
        b.replace(savedInstanceState?.getString(INPUT) ?: arguments?.getString(INPUT).orEmpty())
        b.resizeForKeyboard()
        val language = AppLanguage.forLocale(resources.configuration.locales[0])
        work = lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                combine(query, vm.state, vm.language.state) { text, screen, locale ->
                    Triple(text, screen, locale.localCurrency)
                }.collectLatest { (text, screen, localCurrency) ->
                    if (text.isBlank()) {
                        b.showExamples(screen)
                    } else {
                        delay(75)
                        val answer = withContext(Dispatchers.Default) {
                            SmartConverter.resolve(text, screen.draft, screen.rates.book, screen.recent.map { it.draft }, localCurrency, language)
                        }
                        if (answer.offers.isNotEmpty()) b.showResults(text, screen, answer)
                        else b.showIssue(text, answer)
                    }
                }
            }
        }
        return MaterialAlertDialogBuilder(requireContext(), R.style.EquateDialog)
            .setBackground(shape(b.root.tone(M.attr.colorSecondaryContainer), b.root.dp(28)))
            .setBackgroundInsetStart(0).setBackgroundInsetEnd(0)
            .setBackgroundInsetTop(0).setBackgroundInsetBottom(0)
            .setView(b.root).create()
    }

    private fun DialogSmartBinding.replace(text: String) {
        if (smartQuery.text?.toString() != text) smartQuery.setText(text)
        smartQuery.setSelection(smartQuery.length())
    }

    private fun DialogSmartBinding.startRows(title: String, detail: String, error: Boolean = false) {
        smartOptions.removeAllViews()
        smartOptions.isVisible = true
        smartScroll.scrollTo(0, 0)
        smartMessage.setTextColor(root.tone(if (error) androidx.appcompat.R.attr.colorError else M.attr.colorOnSurface))
        smartMessage.text = title
        smartDetail.text = detail
        smartDetail.isVisible = detail.isNotEmpty()
        smartFootnote.setText(if (error) R.string.smart_private else R.string.smart_select)
    }

    private fun DialogSmartBinding.showExamples(screen: Screen) {
        startRows(getString(R.string.smart_examples), getString(R.string.smart_prompt))
        smartFootnote.setText(R.string.smart_private)
        for (id in listOf(R.string.smart_example_height, R.string.smart_example_time,
            R.string.smart_example_year, R.string.smart_example_math)) {
            example(getString(id))
        }
        val source = screen.preview.source ?: return
        val input = screen.draft.input
        if (input.length <= SmartConverter.MAX_QUERY && screen.preview.problem == null) {
            example(getString(R.string.smart_compare_pair, DecimalMath.display(source),
                screen.draft.selection.fromLabel()), input, compare = true)
        }
    }

    private fun DialogSmartBinding.example(label: String, value: String = label, compare: Boolean = false) {
        val item = ItemSmartBinding.inflate(layoutInflater, smartOptions, false)
        val ink = root.tone(if (compare) M.attr.colorOnPrimaryContainer else M.attr.colorOnSurface)
        item.root.tile(root.tone(if (compare) M.attr.colorPrimaryContainer else M.attr.colorSurface), ink, 16)
        item.smartReason.isVisible = false
        item.smartValue.setTextColor(ink)
        item.smartValue.setAutoSizeTextTypeUniformWithConfiguration(10, 16, 1, TypedValue.COMPLEX_UNIT_SP)
        item.smartValue.text = label
        item.smartCopy.setImageResource(if (compare) R.drawable.ic_smart else R.drawable.ic_insert)
        item.smartCopy.setColorFilter(root.tone(androidx.appcompat.R.attr.colorPrimary))
        item.smartCopy.isClickable = false
        item.smartCopy.isFocusable = false
        item.smartCopy.contentDescription = null
        item.smartCopy.importantForAccessibility = android.view.View.IMPORTANT_FOR_ACCESSIBILITY_NO
        item.root.setOnClickListener { it.tick(); replace(value) }
        smartOptions.addView(item.root)
    }

    private fun DialogSmartBinding.showIssue(text: String, result: SmartResponse) {
        val reason = when {
            result.problem == Problem.RATE_UNAVAILABLE -> getString(R.string.smart_rate_missing)
            result.problem != null -> requireContext().problemText(requireNotNull(result.problem))
            else -> getString(when (result.issue) {
                SmartIssue.MISMATCH -> R.string.smart_mismatch
                SmartIssue.AMBIGUOUS -> R.string.smart_ambiguous
                SmartIssue.SAME_UNIT -> R.string.smart_same
                SmartIssue.INVALID_YEAR -> R.string.smart_vintage
                SmartIssue.YEAR_REQUIRES_USD -> R.string.smart_usd
                SmartIssue.LIMIT -> R.string.smart_limit
                else -> R.string.smart_unknown
            })
        }
        primary = null
        val ambiguous = result.issue == SmartIssue.AMBIGUOUS
        val yen = ambiguous && ('¥' in text || '￥' in text)
        val degrees = ambiguous && '度' in text
        startRows(getString(R.string.smart_error), when {
            yen -> getString(R.string.smart_resolve_currency)
            degrees -> getString(R.string.smart_resolve_degree)
            else -> reason
        }, true)
        if (yen) listOf("CNY", "JPY").forEach { code ->
            example(text.replace("￥", code).replace("¥", code))
        }
        if (degrees) listOf("°C", "°").forEach { code -> example(text.replace("度", code)) }
        example(getString(R.string.smart_return), "")
    }

    private fun DialogSmartBinding.showResults(text: String, screen: Screen, answer: SmartResponse) {
        val first = answer.offers.first()
        primary = first
        val pair = first.draft.selection
        val date = screen.rates.book?.latest?.date.toString()
        val caption = when {
            first.draft.category != Category.CURRENCY -> ""
            pair.basis == Basis.ANNUAL_RATE -> getString(R.string.smart_annual, pair.year)
            pair.basis == Basis.PURCHASING_POWER ->
                getString(R.string.smart_cpi, screen.rates.book?.referenceYear, date)
            else -> getString(R.string.smart_ecb, date)
        }
        startRows(getString(if (answer.mixed) R.string.smart_combined else R.string.smart_source,
            DecimalMath.display(first.amount), pair.fromLabel()), caption)
        answer.offers.forEachIndexed { index, offer ->
            val item = ItemSmartBinding.inflate(layoutInflater, smartOptions, false)
            val prominent = index == 0
            val ink = root.tone(if (prominent) M.attr.colorOnPrimary else M.attr.colorOnSurface)
            val tint = root.tone(if (prominent) M.attr.colorOnPrimary else M.attr.colorOnSurfaceVariant)
            val fill = root.tone(if (prominent) androidx.appcompat.R.attr.colorPrimary else M.attr.colorSurface)
            item.root.tile(fill, ink, 18)
            item.smartValue.setTextColor(ink)
            item.smartReason.setTextColor(tint)
            item.smartCopy.setColorFilter(tint)
            item.smartCopy.tile(Color.TRANSPARENT, tint, 24)
            item.smartReason.text = when (offer.reason) {
                Suggestion.REQUESTED -> getString(R.string.smart_requested)
                Suggestion.RECENT -> getString(R.string.smart_recent)
                Suggestion.LOCAL -> getString(R.string.smart_local)
                Suggestion.SCALE -> getString(R.string.smart_scale)
                Suggestion.COMMON -> {
                    val measure = offer.draft.category.unit(offer.draft.selection.to)
                    requireContext().unitLabel(measure)
                }
            }
            val unit = offer.draft.selection.toLabel()
            val label = getString(R.string.record_entry, DecimalMath.display(offer.result), unit)
            item.smartValue.text = label
            item.smartCopy.contentDescription = getString(R.string.smart_copy, label)
            item.smartCopy.setOnClickListener {
                if (query.value == text) {
                    it.tick()
                    clipboard().setPrimaryClip(ClipData.newPlainText(unit, DecimalMath.exact(offer.result)))
                    Snackbar.make(root, R.string.copied, Snackbar.LENGTH_SHORT).show()
                }
            }
            item.root.tooltipText = getString(R.string.smart_apply, label)
            item.root.setOnClickListener { if (query.value == text) { it.tick(); applyOffer(offer) } }
            smartOptions.addView(item.root)
        }
    }

    private fun clipboard() = requireContext().getSystemService(ClipboardManager::class.java)

    private fun applyOffer(offer: SmartOffer) {
        if (!isAdded || parentFragmentManager.isStateSaved) return
        primary = null
        vm.useSmart(offer)
        dismiss()
    }

    private fun DialogSmartBinding.resizeForKeyboard() {
        val config = resources.configuration
        val wide = config.screenHeightDp < 500 && config.screenWidthDp >= 436
        if (wide) {
            // Keep the first conversion next to the input, even on a 320 dp landscape display.
            root.orientation = LinearLayout.HORIZONTAL
            root.isBaselineAligned = false
            smartEditor.layoutParams = LinearLayout.LayoutParams(0, MATCH_PARENT, 0.49f)
            smartScroll.layoutParams = LinearLayout.LayoutParams(0, MATCH_PARENT, 0.51f)
            smartBody.removeView(smartNotes)
            smartEditor.addView(smartNotes)
            smartNotes.setPadding(root.dp(10), 0, root.dp(4), 0)
            smartBody.updatePadding(left = 0, right = root.dp(12))
            smartField.updateLayoutParams<LinearLayout.LayoutParams> {
                marginStart = root.dp(10)
                marginEnd = root.dp(8)
            }
        }
        // On older releases a fixed-size floating window may pan without resizing above the IME.
        val bounds = Rect()
        val location = IntArray(2)
        var previousHeight = 0
        var previousOverlap = -1
        val observer = ViewTreeObserver.OnGlobalLayoutListener {
            val height = root.height
            if (height <= 0 || !root.isAttachedToWindow) return@OnGlobalLayoutListener
            root.getWindowVisibleDisplayFrame(bounds)
            root.getLocationOnScreen(location)
            val overlap = (height + location[1] - bounds.bottom).coerceIn(0, (height - root.dp(82)).coerceAtLeast(0))
            if (height == previousHeight && overlap == previousOverlap) return@OnGlobalLayoutListener
            previousHeight = height
            previousOverlap = overlap
            val available = height - overlap
            val compact = available < root.dp(335)
            smartHeading.isVisible = available >= root.dp(if (wide) 190 else 268)
            val padding = root.dp(if (compact) 3 else 12)
            root.updatePadding(top = padding, bottom = padding + overlap)
            smartField.updateLayoutParams<LinearLayout.LayoutParams> {
                topMargin = if (compact) 0 else padding
                this.height = root.dp(if (compact) 46 else 54)
            }
        }
        root.viewTreeObserver.addOnGlobalLayoutListener(observer)
        removeObserver = { if (root.viewTreeObserver.isAlive) root.viewTreeObserver.removeOnGlobalLayoutListener(observer) }
    }

    override fun onStart() {
        super.onStart()
        val config = resources.configuration
        val height = minOf(612, config.screenHeightDp - if (config.screenHeightDp < 520) 20 else 54)
        dialog?.window?.apply {
            setLayout(requireContext().dp(minOf(if (config.screenHeightDp < 500) 760 else 485, config.screenWidthDp - 26)), requireContext().dp(height))
            @Suppress("DEPRECATION")
            setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN or
                WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putString(INPUT, query.value)
        super.onSaveInstanceState(outState)
    }

    override fun onDestroyView() {
        removeObserver?.invoke()
        removeObserver = null
        work?.cancel()
        work = null
        primary = null
        super.onDestroyView()
    }

    companion object {
        private const val INPUT = "smart-input"
        // Keep an extra character so a long paste fails visibly instead of converting a truncated number.
        fun limit(text: CharSequence): String = text.take(SmartConverter.MAX_QUERY + 1).toString()
        fun forText(value: String = "") = SmartDialog().apply { arguments = Bundle().apply { putString(INPUT, limit(value)) } }
    }
}
