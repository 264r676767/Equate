package com.llamacorp.equate.ui

import android.app.Dialog
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.graphics.Color
import android.graphics.Paint
import android.os.Bundle
import android.text.method.DigitsKeyListener
import android.util.TypedValue
import android.widget.LinearLayout
import android.view.WindowManager
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.content.res.AppCompatResources
import androidx.core.net.toUri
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
import com.llamacorp.equate.core.CalculationError
import com.llamacorp.equate.core.Category
import com.llamacorp.equate.core.CurrencyOrder
import com.llamacorp.equate.core.DecimalMath
import com.llamacorp.equate.core.Expression
import com.llamacorp.equate.core.Selection
import com.llamacorp.equate.core.Side
import com.llamacorp.equate.data.Sync
import com.llamacorp.equate.databinding.DialogRatesBinding
import com.llamacorp.equate.databinding.ItemRateBinding
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import java.math.BigDecimal
import java.time.Instant

/** The intraday preview never replaces the ECB reference or historical basis in the main draft. */
class RatesDialog : DialogFragment() {
    private val vm by activityViewModels<ConverterViewModel>()
    private var ui: DialogRatesBinding? = null
    private var market = false
    private lateinit var pair: Selection
    private var result: BigDecimal? = null
    private var rows = emptyList<ItemRateBinding>()
    private val names by lazy {
        Category.CURRENCY.units.associate { it.symbol to requireContext().currencyLabel(it.symbol) }
    }

    override fun onCreateDialog(savedInstanceState: Bundle?): Dialog {
        val b = DialogRatesBinding.inflate(layoutInflater)
        ui = b
        val screen = vm.state.value
        val active = screen.draft.selection
        val normal = if (active.historical) active.chooseYear(active.year, Basis.CURRENT) else active
        pair = Selection(savedInstanceState?.getString("base") ?: normal.from,
            savedInstanceState?.getString("target") ?: normal.to)
        market = savedInstanceState?.getBoolean(MARKET) ?: arguments?.getBoolean(MARKET) ?: false
        b.root.requestFocus()
        b.fitCompactWindow()
        b.marketCard.background = shape(b.root.tone(M.attr.colorPrimaryContainer), b.root.dp(20))
        for (button in listOf(b.marketBase, b.marketTarget)) {
            val ink = button.tone(M.attr.colorOnSurface)
            button.tile(button.tone(M.attr.colorSurface), ink, 16, 3)
            val chevron = AppCompatResources.getDrawable(button.context, R.drawable.ic_chevron)?.mutate()
            chevron?.setTint(ink)
            button.setCompoundDrawablesRelativeWithIntrinsicBounds(null, null, chevron, null)
            button.setPadding(button.dp(8), 0, button.dp(5), 0)
        }
        b.marketBase.setOnClickListener { choose(Side.FROM) }
        b.marketTarget.setOnClickListener { choose(Side.TO) }
        b.marketSwap.setOnClickListener { it.tick(); updatePair(pair.swap()) }
        b.marketResult.setAutoSizeTextTypeUniformWithConfiguration(9, 26, 1, TypedValue.COMPLEX_UNIT_DIP)
        val amount = if (active.historical) BigDecimal.ONE else screen.preview.source ?: BigDecimal.ONE
        b.marketAmount.apply {
            // Accept either decimal key, including a comma on European keyboards.
            keyListener = DigitsKeyListener.getInstance("0123456789-+.,eE")
            setRawInputType(android.text.InputType.TYPE_CLASS_NUMBER or
                android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL or android.text.InputType.TYPE_NUMBER_FLAG_SIGNED)
            setText(savedInstanceState?.getString("amount") ?: DecimalMath.exact(amount))
            doAfterTextChanged { showAmount() }
        }
        b.marketCopy.setOnClickListener { copy() }
        b.marketResult.setOnClickListener { copy() }
        b.marketAttribution.paintFlags = b.marketAttribution.paintFlags or Paint.UNDERLINE_TEXT_FLAG
        b.marketAttribution.setOnClickListener {
            val url = if (market) "https://exchangerate.dev"
                else "https://www.ecb.europa.eu/stats/policy_and_exchange_rates/euro_reference_exchange_rates/html/index.en.html"
            runCatching { startActivity(Intent(Intent.ACTION_VIEW, url.toUri())) }
                .onFailure { Snackbar.make(b.root, url, Snackbar.LENGTH_LONG).show() }
        }
        b.rateTabs.check(if (market) R.id.intraday else R.id.daily)
        b.rateTabs.addOnButtonCheckedListener { _, id, checked ->
            if (checked && market != (id == R.id.intraday)) {
                market = id == R.id.intraday
                render()
                b.marketScroll.scrollTo(0, 0)
                if (market) lifecycleScope.launch { vm.market.refresh() } else vm.checkRates()
            }
        }
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch {
                    combine(vm.market.state, vm.state.map { it.rates }.distinctUntilChanged(),
                        vm.language.state.map { it.localCurrency }.distinctUntilChanged()) { _, _, _ -> Unit }
                        .collect { render() }
                }
                launch {
                    while (true) {
                        if (market) vm.market.refresh() else vm.checkRates()
                        delay(if (market) vm.market.nextForegroundCheckMs() else 300_000L)
                        render()
                    }
                }
            }
        }
        return MaterialAlertDialogBuilder(requireContext(), R.style.EquateDialog)
            .setBackgroundInsetStart(0).setBackgroundInsetEnd(0)
            .setBackgroundInsetTop(0).setBackgroundInsetBottom(0)
            .setView(b.root).setNegativeButton(R.string.close, null)
            .setPositiveButton(R.string.market_refresh, null).create()
    }

    private fun DialogRatesBinding.fitCompactWindow() {
        val height = resources.configuration.screenHeightDp
        val wide = height < 440 && resources.configuration.screenWidthDp >= 445
        if (height < 500) {
            rateTabs.updateLayoutParams<LinearLayout.LayoutParams> {
                topMargin = root.dp(if (wide) 6 else 12)
            }
        }
        if (wide) {
            // Keep both the quoted amount and the result above the fold on small landscape phones.
            marketContent.removeView(marketCard)
            marketContent.addView(marketCard, 0)
            marketCard.updatePadding(top = root.dp(1), bottom = root.dp(1))
            marketValues.orientation = LinearLayout.HORIZONTAL
            amountRow.updateLayoutParams<LinearLayout.LayoutParams> { width = 0; weight = 0.85f }
            resultRow.updateLayoutParams<LinearLayout.LayoutParams> { width = 0; weight = 1.15f }
            marketAttribution.minHeight = root.dp(30)
            marketAmount.textSize = 16f
        }
        root.addOnLayoutChangeListener { _, _, top, _, bottom, _, _, _, _ ->
            val space = bottom - top
            if (space > 0) {
                ratesHeading.isVisible = height >= 500 && space >= root.dp(390)
                rateTabs.isVisible = space >= root.dp(200)
            }
        }
    }

    private fun choose(side: Side) {
        if (childFragmentManager.isStateSaved || childFragmentManager.findFragmentByTag("choose") != null) return
        CurrencyMenu().apply { arguments = Bundle().apply { putBoolean("base", side == Side.FROM) } }
            .showNow(childFragmentManager, "choose")
    }

    fun select(code: String, side: Side) = updatePair(pair.select(code, side))

    private fun updatePair(next: Selection) {
        pair = next
        render()
        ui?.marketScroll?.scrollTo(0, 0)
    }

    private fun value(amount: BigDecimal, target: String, now: Instant): BigDecimal? =
        if (market) vm.market.state.value.sheet?.quote(pair.from, target, now)?.convert(amount)
        else vm.state.value.rates.book?.convert(amount, Selection(pair.from, target))?.let(DecimalMath::checked)

    private fun showAmount() {
        val b = ui ?: return
        result = null
        val input = b.marketAmount.text.toString().trim().replace(',', '.')
        b.marketResult.text = if (input.isBlank()) getString(R.string.unset) else try {
            val converted = value(Expression.evaluate(input), pair.to, Instant.now())
            result = converted
            if (converted == null) getString(R.string.unset)
            else getString(R.string.record_entry, DecimalMath.display(converted), pair.to)
        } catch (e: CalculationError) {
            requireContext().problemText(e.kind)
        }
        b.marketCopy.isEnabled = result != null
        b.marketCopy.alpha = if (result == null) 0.4f else 1f
        b.marketResult.isEnabled = result != null
    }

    private fun copy() {
        val b = ui ?: return
        val number = result ?: return
        val clip = ClipData.newPlainText(pair.to, DecimalMath.exact(number))
        requireContext().getSystemService(ClipboardManager::class.java).setPrimaryClip(clip)
        Snackbar.make(b.root, R.string.copied, Snackbar.LENGTH_SHORT).show()
    }

    private fun render() {
        val b = ui ?: return
        val now = Instant.now()
        val intraday = vm.market.state.value
        val daily = vm.state.value.rates
        val sync = if (market) intraday.sync else daily.sync
        val checked = if (market) intraday.checkedAt else daily.checkedAt
        val available = if (market) intraday.sheet != null else daily.book != null
        val quote = intraday.sheet?.quote(pair.from, pair.to, now)
        val ctx = requireContext()
        val accent = b.root.tone(androidx.appcompat.R.attr.colorPrimary)
        val caution = b.root.tone(androidx.appcompat.R.attr.colorError)
        b.marketBase.text = pair.from
        b.marketTarget.text = pair.to
        b.marketUnit.text = pair.from
        b.marketBase.contentDescription = getString(R.string.record_heading, getString(R.string.market_base), pair.from)
        b.marketTarget.contentDescription = getString(R.string.record_heading, getString(R.string.market_target), pair.to)
        b.marketStatus.setTextColor(if (sync == Sync.FAILED) caution else accent)
        b.marketStatus.setText(when (sync) {
            Sync.LOADING -> R.string.loading
            Sync.UPDATING -> R.string.refreshing
            Sync.OFFLINE -> if (available) R.string.offline else R.string.market_offline
            Sync.FAILED -> if (available) R.string.saved_rates else R.string.market_failed
            Sync.READY -> if (!market) R.string.ready else when {
                quote == null || quote.old -> R.string.market_stale
                !quote.intraday -> R.string.market_reference
                intraday.sheet?.open != true -> R.string.market_closed
                else -> R.string.market_indicative
            }
        })
        b.marketChecked.text = if (checked > 0L) getString(R.string.checked_at, ctx.localTime(checked))
            else getString(if (available) R.string.market_bundled else R.string.market_connect)
        b.marketAttribution.setText(if (market) R.string.market_credit else R.string.ecb_credit)
        b.marketAsOf.text = if (market) {
            if (quote == null) getString(R.string.market_alternative)
            else buildList {
                add(getString(R.string.market_date, ctx.localTime(quote.asOf.toEpochMilli())))
                add(getString(R.string.market_delay, requireNotNull(intraday.sheet).delay))
                if (sync != Sync.READY) {
                    if (quote.old) add(getString(R.string.market_stale))
                    else if (!quote.intraday) add(getString(R.string.market_reference))
                }
            }.joinToString("  ·  ")
        } else daily.book?.let { getString(R.string.date_summary, it.latest.date.format(ctx.rateDateFormat())) }
            ?: getString(R.string.missing_rate)
        if (market && quote == null) b.marketAsOf.setOnClickListener { b.rateTabs.check(R.id.daily) }
        else {
            b.marketAsOf.setOnClickListener(null)
            b.marketAsOf.isClickable = false
        }
        val source = vm.state.value.draft.selection
        b.marketNote.text = buildList {
            add(getString(if (market) R.string.market_info else R.string.daily_info))
            if (source.historical) {
                add(getString(R.string.market_present))
                if (!market) add(getString(if (source.basis == Basis.ANNUAL_RATE) R.string.annual_note else R.string.cpi_note))
            }
        }.joinToString("\n")
        b.marketListHeading.text = getString(R.string.market_list, pair.from)
        b.marketListHeading.isVisible = available
        b.marketRows.isVisible = available
        if (available) showRows(b, now)
        showAmount()
        (dialog as? AlertDialog)?.getButton(AlertDialog.BUTTON_POSITIVE)?.isEnabled =
            sync != Sync.UPDATING && sync != Sync.LOADING
    }

    private fun showRows(b: DialogRatesBinding, now: Instant) {
        val pins = vm.store.favorites
        val local = vm.language.state.value.localCurrency
        val codes = CurrencyOrder.arrange(pair.from, pair.to, pins, local)
        if (rows.isEmpty()) rows = codes.map {
            ItemRateBinding.inflate(layoutInflater, b.marketRows, true).apply {
                rateNumber.setAutoSizeTextTypeUniformWithConfiguration(9, 16, 1, TypedValue.COMPLEX_UNIT_DIP)
            }
        }
        codes.forEachIndexed { index, code ->
            val row = rows[index]
            val pinned = code in pins
            val selected = code == pair.to
            val color = row.root.tone(if (selected) M.attr.colorOnSecondaryContainer else M.attr.colorOnSurface)
            row.root.background = shape(if (selected) row.root.tone(M.attr.colorSecondaryContainer) else Color.TRANSPARENT,
                row.root.dp(14))
            row.rateCode.setTextColor(color)
            row.rateCode.text = code
            row.rateName.text = names[code]
            val price = runCatching { value(BigDecimal.ONE, code, now) }.getOrNull()
            val stale = market && vm.market.state.value.sheet?.quote(pair.from, code, now)?.old == true
            row.rateNumber.text = when {
                price == null -> getString(R.string.no_quote)
                stale -> getString(R.string.market_older, DecimalMath.display(price, 8))
                else -> DecimalMath.display(price, 8)
            }
            row.rateNumber.setTextColor(color)
            row.ratePick.isSelected = selected
            row.ratePick.tile(Color.TRANSPARENT, color, 14)
            row.ratePick.setOnClickListener { it.tick(); select(code, Side.TO) }
            row.ratePin.apply {
                setImageResource(if (pinned) R.drawable.ic_pinned else R.drawable.ic_pin)
                setColorFilter(tone(if (pinned) androidx.appcompat.R.attr.colorPrimary else M.attr.colorOnSurfaceVariant))
                contentDescription = getString(if (pinned) R.string.unpin_currency else R.string.pin_currency, code)
                setOnClickListener {
                    it.tick()
                    vm.store.favorites = if (pinned) pins - code else listOf(code) + pins
                    render()
                    if (!pinned) b.marketScroll.smoothScrollTo(0, b.marketListHeading.top)
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        val config = resources.configuration
        val compact = config.screenHeightDp < 500
        ui?.ratesHeading?.isVisible = !compact
        val h = minOf(740, config.screenHeightDp - if (compact) 14 else 56)
        dialog?.window?.apply {
            setLayout(requireContext().dp(minOf(490, config.screenWidthDp - 24)), requireContext().dp(h))
            @Suppress("DEPRECATION")
            setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN or
                WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        }
        (dialog as AlertDialog).getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
            if (!market) vm.refresh() else lifecycleScope.launch {
                val before = vm.market.state.value.checkedAt
                val status = vm.market.refresh(force = true)
                val b = ui ?: return@launch
                if (status == Sync.READY && vm.market.state.value.checkedAt == before) {
                    Snackbar.make(b.root, R.string.market_recent, Snackbar.LENGTH_SHORT).show()
                }
            }
        }
        render()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putString("base", pair.from)
        outState.putString("target", pair.to)
        outState.putBoolean(MARKET, market)
        outState.putString("amount", ui?.marketAmount?.text?.toString())
        super.onSaveInstanceState(outState)
    }

    override fun onDestroyView() {
        rows = emptyList()
        ui = null
        super.onDestroyView()
    }

    companion object {
        private const val MARKET = "intraday"
        fun intraday() = RatesDialog().apply { arguments = Bundle().apply { putBoolean(MARKET, true) } }
    }
}

class CurrencyMenu : DialogFragment() {
    override fun onCreateDialog(savedInstanceState: Bundle?): Dialog {
        val base = requireArguments().getBoolean("base")
        val options = Category.CURRENCY.units.map { it.symbol }.sorted()
        val labels = options.map { getString(R.string.record_heading, it, requireContext().currencyLabel(it)) }
        return MaterialAlertDialogBuilder(requireContext(), R.style.EquateDialog)
            .setTitle(if (base) R.string.market_base else R.string.market_target)
            .setItems(labels.toTypedArray()) { _, index ->
                (parentFragment as? RatesDialog)?.select(options[index], if (base) Side.FROM else Side.TO)
            }.setNegativeButton(R.string.cancel, null).create()
    }
}
