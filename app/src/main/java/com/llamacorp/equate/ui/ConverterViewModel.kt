package com.llamacorp.equate.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.llamacorp.equate.EquateApp
import com.llamacorp.equate.core.Basis
import com.llamacorp.equate.core.CalculationError
import com.llamacorp.equate.core.Category
import com.llamacorp.equate.core.Conversion
import com.llamacorp.equate.core.Draft
import com.llamacorp.equate.core.Keypad
import com.llamacorp.equate.core.Preview
import com.llamacorp.equate.core.Problem
import com.llamacorp.equate.core.Selection
import com.llamacorp.equate.core.Side
import com.llamacorp.equate.core.SmartOffer
import com.llamacorp.equate.data.DraftCodec
import com.llamacorp.equate.data.LocalStore
import com.llamacorp.equate.data.RatesState
import com.llamacorp.equate.data.Record
import com.llamacorp.equate.data.Sync
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.math.BigDecimal

data class Screen(
    val draft: Draft,
    val rates: RatesState,
    val recent: List<Record>,
    val preview: Preview = draft.preview(rates.book),
    val warning: Problem? = null
)

class ConverterViewModel(application: Application, private val saved: SavedStateHandle) :
    AndroidViewModel(application) {
    private val app = application as EquateApp
    val store = app.store
    val language = app.language
    val market = app.market
    val connection = app.connection
    private val initial = Category.entries.find { it.name == saved.get<String>("category") } ?: Category.CURRENCY
    private val mutable = MutableStateFlow(Screen(restore(initial), app.rates.state.value, store.history()))
    val state = mutable.asStateFlow()
    private val current get() = mutable.value
    private var pending: Job? = null
    private var refreshing: Job? = null

    init {
        viewModelScope.launch {
            app.rates.state.collect { rates ->
                mutable.value = current.copy(rates = rates, preview = current.draft.preview(rates.book))
            }
        }
    }

    private fun restore(category: Category): Draft {
        val json = saved.get<String>(category.name) ?: return Draft(category)
        return runCatching { DraftCodec.decode(JSONObject(json)) }.getOrNull()
            ?.takeIf { it.category == category } ?: Draft(category)
    }

    private fun render(draft: Draft) {
        pending?.cancel()
        saved["category"] = draft.category.name
        saved[draft.category.name] = DraftCodec.encode(draft).toString()
        mutable.value = Screen(draft, current.rates, current.recent)
    }

    fun category(category: Category) {
        if (category == current.draft.category) return
        commitPending()
        render(restore(category))
    }

    fun key(key: String) {
        val before = current.draft
        val edited = try { before.key(key) } catch (e: CalculationError) {
            mutable.value = current.copy(warning = e.kind)
            return
        }
        if (key == Keypad.EQUALS || key == Keypad.CLEAR) commitPending()
        render(edited)
        if (key == Keypad.EQUALS) {
            remember(before)
        } else if (key != Keypad.CLEAR && edited.expression.isNotBlank()) {
            pending = viewModelScope.launch {
                delay(950)
                remember(edited)
            }
        }
    }

    fun parentheses() {
        val draft = current.draft
        val text = draft.expression
        val closing = text.count { it == '(' } > text.count { it == ')' } &&
            text.lastOrNull()?.let { it.isDigit() || it in ").%" } == true
        key(if (closing) ")" else "(")
    }

    fun shortcut(index: Int) {
        val draft = current.draft.shortcut(index)
        if (draft != current.draft) {
            render(draft)
            remember(draft)
        }
    }

    fun choose(symbol: String, side: Side, discover: Boolean = false) {
        val draft = current.draft
        if (!draft.category.contains(symbol)) return
        val pair = if (discover && side == Side.FROM) draft.selection.discover(symbol)
            else draft.selection.select(symbol, side)
        render(draft.copy(selection = pair))
        remember(current.draft)
    }

    fun year(year: Int, basis: Basis) {
        render(current.draft.chooseYear(year, basis))
        remember(current.draft)
    }

    fun swap() {
        remember(current.draft)
        render(current.draft.swap(current.rates.book))
    }

    fun checkRates() {
        if (current.rates.sync == Sync.LOADING || current.rates.sync == Sync.UPDATING) return
        viewModelScope.launch { app.rates.refresh(force = false) }
    }

    fun refresh() {
        if (refreshing?.isActive == true || current.rates.sync == Sync.UPDATING) return
        refreshing = viewModelScope.launch { app.rates.refresh(force = true) }
    }

    fun commitPending() {
        if (pending?.isActive == true) {
            pending?.cancel()
            remember(current.draft)
        }
    }

    fun remember(draft: Draft = current.draft) {
        val amount = try { Keypad.finish(draft.input) } catch (_: CalculationError) { return }
        val value = try {
            Conversion.convert(amount, draft.category, draft.selection, current.rates.book)
        } catch (_: CalculationError) { return }
        val date = when {
            draft.category != Category.CURRENCY -> ""
            draft.selection.basis == Basis.ANNUAL_RATE -> "WDI ${draft.selection.year}"
            else -> current.rates.book?.latest?.date?.toString().orEmpty()
        }
        val entry = Record(draft, value, date)
        val history = (listOf(entry) + current.recent.filterNot {
            it.draft.category == draft.category && it.draft.input == draft.input &&
                it.draft.selection == draft.selection
        }).take(LocalStore.LIMIT)
        if (history != current.recent) saveHistory(history)
    }

    fun useSmart(offer: SmartOffer) {
        val draft = offer.draft
        if (!draft.selection.validFor(draft.category) || draft.preview(current.rates.book).result == null) return
        commitPending()
        render(draft)
        remember(draft)
    }

    fun recall(entry: Record) {
        render(entry.draft)
    }

    fun clearHistory() {
        pending?.cancel()
        saveHistory(emptyList())
    }

    private fun saveHistory(history: List<Record>) {
        store.save(history)
        mutable.value = current.copy(recent = history)
    }

    fun sample(unit: String, side: Side, discover: Boolean): Pair<Selection, BigDecimal?> {
        val d = current.draft
        val pair = if (discover && side == Side.FROM) d.selection.discover(unit)
            else d.selection.select(unit, side)
        val number = try {
            Conversion.convert(BigDecimal.ONE, d.category, pair, current.rates.book)
        } catch (_: CalculationError) { null }
        return pair to number
    }
}
