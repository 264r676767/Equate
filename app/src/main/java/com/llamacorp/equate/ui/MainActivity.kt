package com.llamacorp.equate.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.graphics.Typeface
import android.os.Bundle
import android.text.SpannableString
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.text.style.RelativeSizeSpan
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.core.graphics.ColorUtils
import androidx.core.view.children
import androidx.core.view.isVisible
import androidx.fragment.app.DialogFragment
import androidx.fragment.app.Fragment
import androidx.fragment.app.FragmentManager
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.google.android.material.R as M
import com.google.android.material.snackbar.Snackbar
import com.llamacorp.equate.R
import com.llamacorp.equate.core.Basis
import com.llamacorp.equate.core.Category
import com.llamacorp.equate.core.DecimalMath
import com.llamacorp.equate.core.Keypad
import com.llamacorp.equate.core.Problem
import com.llamacorp.equate.core.Selection
import com.llamacorp.equate.core.Side
import com.llamacorp.equate.core.SmartConverter
import com.llamacorp.equate.data.Sync
import com.llamacorp.equate.databinding.ActivityMainBinding
import kotlinx.coroutines.launch

class MainActivity : AppCompatActivity() {
    private lateinit var binding: ActivityMainBinding
    private val vm by viewModels<ConverterViewModel>()
    private var last: Screen? = null
    private var sharedText: String? = null
    private val dateFormat by lazy { rateDateFormat() }
    private val quick by lazy { binding.units.root.buttons().map { it as Button } }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)
        setupControls()
        AdaptiveLayout(binding).attach()
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch { vm.state.collect(::draw) }
                launch {
                    vm.connection.collect { network ->
                        if (network != null) vm.language.networkAvailable(network)
                    }
                }
            }
        }
        sharedText = if (savedInstanceState != null) savedInstanceState.getString(SHARED) else sharedInput(intent)
        supportFragmentManager.registerFragmentLifecycleCallbacks(object : FragmentManager.FragmentLifecycleCallbacks() {
            override fun onFragmentDetached(fm: FragmentManager, f: Fragment) {
                // Posting from the OK click can race the AlertDialog dismissal transaction.
                if (f is DialogFragment && sharedText != null) binding.root.post { showSharedText() }
            }
        }, false)
        if (!vm.store.welcomed) open(WelcomeDialog())
    }

    private fun sharedInput(source: Intent): String? {
        if (source.type != "text/plain") return null
        val key = when (source.action) {
            Intent.ACTION_SEND -> Intent.EXTRA_TEXT
            Intent.ACTION_PROCESS_TEXT -> Intent.EXTRA_PROCESS_TEXT
            else -> return null
        }
        return runCatching { source.getCharSequenceExtra(key)?.let(SmartDialog::limit) }.getOrNull()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        sharedText = sharedInput(intent)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putString(SHARED, sharedText)
        super.onSaveInstanceState(outState)
    }

    override fun onResumeFragments() {
        super.onResumeFragments()
        showSharedText()
    }

    private fun showSharedText() {
        val text = sharedText ?: return
        val manager = supportFragmentManager
        if (!vm.store.welcomed || manager.isStateSaved || isFinishing || isDestroyed) return
        if (manager.findFragmentByTag(DIALOG) != null) return
        sharedText = null
        open(SmartDialog.forText(text))
    }

    override fun onStart() {
        super.onStart()
        vm.language.onForeground()
        vm.checkRates()
    }

    override fun onStop() {
        vm.commitPending()
        super.onStop()
    }

    fun open(dialog: DialogFragment) {
        val manager = supportFragmentManager
        if (!manager.isStateSaved && manager.findFragmentByTag(DIALOG) == null) {
            dialog.showNow(manager, DIALOG)
        }
    }

    private fun setupControls() = with(binding) {
        Category.entries.forEach { category ->
            val tab = LinearLayout(this@MainActivity).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
            }
            // Keep the exact original selector as a real, clickable TextView in every locale.
            val local = categoryLabel(category)
            val bilingual = category.ordinal < 4 && local != category.title
            fun label(name: String, weight: Float) {
                val view = TextView(this@MainActivity).apply {
                    text = name
                    gravity = Gravity.CENTER
                    typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
                    isSingleLine = true
                    includeFontPadding = false
                    isFocusable = true
                    if (!bilingual) setPadding(0, dp(4), 0, 0)
                    setOnClickListener { vm.category(category) }
                }
                tab.addView(view, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, weight))
            }
            label(local, 1f)
            if (bilingual) label(category.title, 0.91f)
            header.categories.addView(tab, LinearLayout.LayoutParams(dp(84), LinearLayout.LayoutParams.MATCH_PARENT))
        }
        header.allCategories.setOnClickListener { open(CategoryDialog()) }
        header.smartConvert.pressMotion()
        header.smartConvert.tooltipText = getString(R.string.smart_title)
        header.smartConvert.setOnClickListener { it.tick(); open(SmartDialog.forText()) }
        readout.inputValue.tooltipText = getString(R.string.smart_compare)
        readout.inputValue.setOnClickListener {
            val screen = vm.state.value
            val input = screen.draft.input
            val text = if (input.length <= SmartConverter.MAX_QUERY) input
                else screen.preview.source?.let(DecimalMath::exact).orEmpty()
            open(SmartDialog.forText(text))
        }
        header.history.setOnClickListener { open(HistoryDialog()) }
        header.settings.setOnClickListener { open(SettingsDialog()) }
        readout.fromAction.setOnClickListener { open(PickerDialog.forMode(PickerMode.SOURCE)) }
        readout.toAction.setOnClickListener { open(PickerDialog.forMode(PickerMode.TARGET)) }
        readout.swap.setOnClickListener {
            it.tick()
            it.animate().rotationBy(180f).setDuration(230).start()
            vm.swap()
        }
        readout.resultValue.setOnClickListener { copyValue() }
        strip.copyResult.setOnClickListener { copyValue() }
        strip.marketButton.apply {
            tile(tone(M.attr.colorPrimaryContainer), tone(M.attr.colorOnPrimaryContainer), 16, 3)
            setPadding(dp(12), 0, dp(12), 0)
            pressMotion()
            setOnClickListener { tick(); open(RatesDialog.intraday()) }
        }
        strip.detailAction.setOnClickListener {
            if (vm.state.value.draft.category == Category.CURRENCY) open(RatesDialog())
            else open(HistoryDialog())
        }
        quick.forEachIndexed { index, key ->
            key.pressMotion()
            key.setOnClickListener {
                it.tick()
                when {
                    index == 9 -> open(PickerDialog.forMode(PickerMode.MORE))
                    index == 5 && vm.state.value.draft.category == Category.CURRENCY ->
                        open(PickerDialog.forMode(PickerMode.YEAR))
                    else -> vm.shortcut(index)
                }
            }
            if (index != 9) key.setOnLongClickListener {
                val symbol = vm.state.value.draft.shortcuts()[index]
                if (symbol == null) open(PickerDialog.forMode(PickerMode.YEAR))
                else vm.choose(symbol, Side.FROM)
                true
            }
        }
        keypad.root.buttons().forEach { key ->
            key.setOnClickListener {
                it.tick()
                when (it) {
                    keypad.deleteButton -> vm.key(Keypad.BACK)
                    keypad.parenButton -> vm.parentheses()
                    else -> vm.key((it as Button).text.toString())
                }
            }
        }
        keypad.deleteButton.setOnLongClickListener {
            vm.key(Keypad.CLEAR)
            true
        }
    }

    private fun copyValue() {
        val screen = vm.state.value
        val value = screen.preview.result ?: return
        if (screen.warning != null) return
        val clip = ClipData.newPlainText(screen.draft.selection.toLabel(), DecimalMath.exact(value))
        getSystemService(ClipboardManager::class.java).setPrimaryClip(clip)
        vm.remember()
        Snackbar.make(binding.root, R.string.copied, Snackbar.LENGTH_SHORT).show()
    }

    private fun draw(screen: Screen) {
        val previous = last?.draft
        val draft = screen.draft
        if (draft.category != previous?.category) drawTabs(draft.category)
        if (draft.selection != previous?.selection || draft.category != previous.category) drawUnits(screen)
        drawDisplay(screen)
        drawStrip(screen)
        last = screen
    }

    private fun drawTabs(category: Category) = with(binding.header) {
        categories.children.forEachIndexed { i, tab ->
            val selected = i == category.ordinal
            tab as LinearLayout
            tab.isSelected = selected
            val color = tab.tone(if (selected) androidx.appcompat.R.attr.colorPrimary else M.attr.colorOnSurfaceVariant)
            tab.children.forEachIndexed { index, child ->
                (child as TextView).apply {
                    isSelected = selected
                    setTextColor(if (index == 0) color else ColorUtils.setAlphaComponent(color, 216))
                }
            }
            val bar = shape(if (selected) color else android.graphics.Color.TRANSPARENT, dp(3)).apply {
                setBounds(0, 0, dp(29), dp(3))
            }
            (tab.getChildAt(tab.childCount - 1) as TextView).setCompoundDrawables(null, null, null, bar)
            if (selected) {
                val firstLayout = last == null
                tab.post {
                    // Even a zero-distance fling can intercept the first tap on older Android versions.
                    if (!tab.isSelected || !tab.isAttachedToWindow) return@post
                    val target = if (i < 4) 0 else (tab.left - (categoryScroll.width - tab.width) / 2)
                        .coerceIn(0, (categories.width - categoryScroll.width).coerceAtLeast(0))
                    if (target == categoryScroll.scrollX) return@post
                    if (firstLayout) categoryScroll.scrollTo(target, 0)
                    else categoryScroll.smoothScrollTo(target, 0)
                }
            }
        }
    }

    private fun drawUnits(screen: Screen) {
        val draft = screen.draft
        val codes = draft.shortcuts()
        val pair = draft.selection
        val isCurrency = draft.category == Category.CURRENCY
        quick.forEachIndexed { i, key ->
            val code = codes.getOrNull(i)
            val isYear = i == 5 && isCurrency
            val isMore = i == 9
            val source = code == pair.from || code == "USD" && pair.from == Selection.PAST
            val target = code == pair.to || code == "USD" && pair.to == Selection.PAST
            val style = when {
                isMore -> M.attr.colorSecondaryContainer to androidx.appcompat.R.attr.colorPrimary
                isYear && pair.historical -> M.attr.colorPrimaryContainer to M.attr.colorOnPrimaryContainer
                source -> androidx.appcompat.R.attr.colorPrimary to M.attr.colorOnPrimary
                target -> M.attr.colorPrimaryContainer to M.attr.colorOnPrimaryContainer
                else -> M.attr.colorSurface to M.attr.colorOnSurfaceVariant
            }
            val ink = key.tone(style.second)
            val label: CharSequence = when {
                isMore -> getString(R.string.more)
                isYear -> getString(R.string.year_format, pair.year.toString())
                source || (code == "USD" && pair.historical) -> code.orEmpty()
                else -> SpannableString(getString(R.string.target_format, code)).apply {
                    setSpan(RelativeSizeSpan(0.86f), 0, 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                    if (!target) setSpan(ForegroundColorSpan(ColorUtils.setAlphaComponent(ink, 146)),
                        0, 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                }
            }
            val selected = (target || source || isYear && pair.historical)
            if (selected && !key.isSelected && last != null) {
                key.alpha = 0.64f
                key.animate().alpha(1f).setDuration(160).start()
            }
            key.isSelected = selected
            key.text = label
            key.tooltipText = when {
                isMore -> getString(R.string.picker_title)
                isYear -> getString(R.string.year_title)
                else -> unitLabel(draft.category.unit(requireNotNull(code)))
            }
            key.tile(key.tone(style.first), ink, 15, 3)
            key.setPadding(dp(5), 0, dp(5), 0)
            key.setAutoSizeTextTypeUniformWithConfiguration(6, 15, 1, android.util.TypedValue.COMPLEX_UNIT_DIP)
        }
    }

    private fun drawDisplay(s: Screen) = with(binding.readout) {
        val draft = s.draft
        val pair = draft.selection
        if (sourceUnit.text.toString() != pair.fromLabel()) {
            sourceUnit.text = pair.fromLabel()
            sourceUnit.fitUnitLabel()
        }
        if (targetUnit.text.toString() != pair.toLabel()) {
            targetUnit.text = pair.toLabel()
            targetUnit.fitUnitLabel()
        }
        val input = draft.input
        val shown = if (draft.solved) s.preview.source?.let { DecimalMath.display(it) } ?: input else input
        if (inputValue.text.toString() != shown) {
            inputValue.text = shown
            inputScroll.post { inputScroll.fullScroll(View.FOCUS_RIGHT) }
        }
        val problem = s.warning ?: s.preview.problem
        val value = s.preview.result
        val text = when {
            s.rates.sync == Sync.LOADING && draft.category == Category.CURRENCY -> getString(R.string.unset)
            problem == Problem.INCOMPLETE && s.warning == null -> getString(R.string.unset)
            problem != null -> problemText(problem)
            value != null -> DecimalMath.display(value)
            else -> getString(R.string.unset)
        }
        if (resultValue.text.toString() != text) {
            resultValue.text = text
            if (last?.draft?.selection != pair && last != null) {
                resultValue.translationY = dp(4).toFloat()
                resultValue.animate().translationY(0f).setDuration(155).start()
            }
        }
        val hasMath = input.drop(1).any { it in "×÷+−()%*/" } && !draft.solved
        calculated.isVisible = hasMath && s.preview.source != null
        if (calculated.isVisible) calculated.text = getString(R.string.calculated, DecimalMath.display(s.preview.source!!, 10))
        val enabled = value != null && problem == null
        resultValue.isEnabled = enabled
        binding.strip.copyResult.isEnabled = enabled
        binding.strip.copyResult.alpha = if (enabled) 1f else 0.4f
    }

    private fun drawStrip(s: Screen) = with(binding.strip) {
        val draft = s.draft
        val p = draft.selection
        val date = s.rates.book?.latest?.date?.format(dateFormat)
        val lastRecord = s.recent.firstOrNull { it.draft.category == draft.category }
        val currency = draft.category == Category.CURRENCY
        marketButton.isVisible = currency
        detailIcon.setImageResource(if (currency) R.drawable.ic_rates else R.drawable.ic_history)
        formula.text = when {
            currency && p.basis == Basis.ANNUAL_RATE -> getString(R.string.fx_summary, p.year)
            currency && date == null -> if (s.rates.sync == Sync.LOADING) getString(R.string.loading)
                else getString(R.string.missing_rate)
            currency && p.historical -> getString(R.string.cpi_rate_summary, p.year,
                s.rates.book!!.referenceYear, date)
            currency -> getString(R.string.date_summary, date)
            lastRecord != null -> getString(R.string.history_summary, lastRecord.draft.input,
                lastRecord.draft.selection.fromLabel(), DecimalMath.display(lastRecord.result),
                lastRecord.draft.selection.toLabel())
            else -> getString(R.string.pair_names, unitLabel(draft.category.unit(p.from)), unitLabel(draft.category.unit(p.to)))
        }
    }

    companion object {
        private const val DIALOG = "equate.dialog"
        private const val SHARED = "pending-smart-text"
    }
}
