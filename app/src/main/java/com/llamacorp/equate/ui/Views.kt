package com.llamacorp.equate.ui

import android.animation.ObjectAnimator
import android.animation.PropertyValuesHolder
import android.animation.StateListAnimator
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.InsetDrawable
import android.graphics.drawable.RippleDrawable
import android.view.HapticFeedbackConstants
import android.view.View
import android.view.ViewGroup
import android.widget.ImageButton
import android.widget.TextView
import androidx.core.graphics.ColorUtils
import androidx.core.view.children
import com.google.android.material.color.MaterialColors
import com.llamacorp.equate.EquateApp
import com.llamacorp.equate.R
import com.llamacorp.equate.core.Problem
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.Currency
import java.time.Instant
import java.time.ZoneId
import java.time.format.FormatStyle
import com.llamacorp.equate.core.Category
import com.llamacorp.equate.core.Measure
import com.llamacorp.equate.core.UnitNames
import com.llamacorp.equate.core.AppLanguage
import kotlin.math.roundToInt

fun Context.rateDateFormat(): DateTimeFormatter {
    val locale = resources.configuration.locales[0]
    return when (locale.language) {
        "zh", "ja", "ko" -> DateTimeFormatter.ISO_LOCAL_DATE
        "en" -> DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH)
        else -> DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale)
    }
}

fun Context.localTime(millis: Long): String = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss", Locale.ROOT)
    .withZone(ZoneId.systemDefault()).format(Instant.ofEpochMilli(millis))

fun Context.categoryLabel(category: Category): String = resources.getStringArray(R.array.category_names)[category.ordinal]

fun Context.currencyLabel(code: String): String = runCatching {
    Currency.getInstance(code).getDisplayName(resources.configuration.locales[0])
}.getOrDefault(code)

fun Context.unitLabel(unit: Measure): String =
    UnitNames.label(unit, AppLanguage.forLocale(resources.configuration.locales[0]))

fun Context.dp(n: Int): Int = (n * resources.displayMetrics.density).roundToInt()
fun View.dp(n: Int): Int = context.dp(n)
fun View.tone(attr: Int): Int = MaterialColors.getColor(this, attr)
fun shape(color: Int, radius: Int) = GradientDrawable().apply {
    setColor(color)
    cornerRadius = radius.toFloat()
}

fun View.tile(fill: Int, ink: Int, radius: Int, inset: Int = 0) {
    val content = shape(fill, dp(radius))
    val effect = RippleDrawable(ColorStateList.valueOf(ColorUtils.setAlphaComponent(ink, 52)),
        content, shape(Color.WHITE, dp(radius)))
    background = if (inset > 0) InsetDrawable(effect, dp(inset)) else effect
    when (this) {
        is ImageButton -> setColorFilter(ink)
        is TextView -> setTextColor(ink)
    }
}

fun View.pressMotion() {
    fun scale(to: Float, durationMs: Long) = ObjectAnimator.ofPropertyValuesHolder(
        this, PropertyValuesHolder.ofFloat(View.SCALE_X, to),
        PropertyValuesHolder.ofFloat(View.SCALE_Y, to)
    ).setDuration(durationMs)
    stateListAnimator = StateListAnimator().apply {
        addState(intArrayOf(android.R.attr.state_pressed), scale(0.948f, 64))
        addState(intArrayOf(), scale(1f, 125))
    }
}

fun View.tick() {
    if ((context.applicationContext as EquateApp).store.haptics) {
        performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
    }
}

fun ViewGroup.buttons() = children.flatMap { (it as ViewGroup).children }.toList()

fun Context.problemText(kind: Problem) = getString(when (kind) {
    Problem.DIVISION_BY_ZERO -> R.string.divide_zero
    Problem.BELOW_ABSOLUTE_ZERO -> R.string.below_zero
    Problem.NEGATIVE_FUEL -> R.string.negative_fuel
    Problem.TOO_LONG -> R.string.too_long
    Problem.RANGE -> R.string.range
    Problem.RATE_UNAVAILABLE -> R.string.missing_rate
    Problem.SYNTAX -> R.string.invalid_input
    Problem.INCOMPLETE -> R.string.unfinished
})
