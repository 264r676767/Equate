package com.llamacorp.equate.data

import android.content.Context
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.content.edit
import com.llamacorp.equate.core.Basis
import com.llamacorp.equate.core.Category
import com.llamacorp.equate.core.DecimalMath
import com.llamacorp.equate.core.Draft
import com.llamacorp.equate.core.Selection
import org.json.JSONArray
import org.json.JSONObject
import java.math.BigDecimal

data class Record(val draft: Draft, val result: BigDecimal, val quoteDate: String)

object DraftCodec {
    fun encode(draft: Draft) = JSONObject().apply {
        put("category", draft.category.name)
        put("from", draft.selection.from)
        put("to", draft.selection.to)
        put("year", draft.selection.year)
        put("basis", draft.selection.basis.name)
        put("expression", draft.expression)
        put("solved", draft.solved)
    }

    fun decode(json: JSONObject): Draft? = runCatching {
        val category = Category.valueOf(json.getString("category"))
        val pair = Selection(json.getString("from"), json.getString("to"), json.getInt("year"),
            Basis.valueOf(json.getString("basis")))
        require(pair.validFor(category))
        val input = json.getString("expression")
        require(input.length <= DecimalMath.MAX_LENGTH)
        Draft(category, pair, input, json.optBoolean("solved"))
    }.getOrNull()
}

/** Small bounded history. Rows are snapshots, recall restores the editable input. */
class LocalStore(context: Context) {
    private val prefs = context.getSharedPreferences("equate", Context.MODE_PRIVATE)
    var welcomed: Boolean
        get() = prefs.getBoolean("welcomed", false)
        set(value) = prefs.edit { putBoolean("welcomed", value) }
    var haptics: Boolean
        get() = prefs.getBoolean("haptics", true)
        set(value) = prefs.edit { putBoolean("haptics", value) }
    var dynamic: Boolean
        get() = prefs.getBoolean("dynamic", false)
        set(value) = prefs.edit { putBoolean("dynamic", value) }
    var nightMode: Int
        get() = prefs.getInt("night", AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM)
        set(value) = prefs.edit { putInt("night", value) }

    var favorites: List<String>
        get() = prefs.getString("currencies", "").orEmpty().split(',')
            .filter(Category.CURRENCY::contains).distinct()
        set(value) = prefs.edit { putString("currencies", value.distinct().joinToString(",")) }

    fun history(): List<Record> = runCatching {
        val rows = JSONArray(prefs.getString("recent", "[]"))
        (0 until minOf(rows.length(), LIMIT)).mapNotNull { i ->
            val row = rows.optJSONObject(i) ?: return@mapNotNull null
            val draft = DraftCodec.decode(row) ?: return@mapNotNull null
            val result = row.optString("value").takeIf { it.length < 160 }?.toBigDecimalOrNull()
                ?: return@mapNotNull null
            val checked = runCatching { DecimalMath.checked(result) }.getOrNull() ?: return@mapNotNull null
            Record(draft, checked, row.optString("date"))
        }
    }.getOrDefault(emptyList())

    fun save(history: List<Record>) {
        val data = JSONArray()
        history.take(LIMIT).forEach { row ->
            data.put(DraftCodec.encode(row.draft).apply {
                put("value", DecimalMath.exact(row.result))
                put("date", row.quoteDate)
            })
        }
        prefs.edit { putString("recent", data.toString()) }
    }

    companion object { const val LIMIT = 40 }
}
