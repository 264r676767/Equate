package com.llamacorp.equate.ui

import android.content.res.Configuration
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.graphics.ColorUtils
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.children
import androidx.core.view.isVisible
import android.text.TextPaint
import androidx.core.view.updateLayoutParams
import androidx.core.view.updatePadding
import com.google.android.material.R as M
import com.google.android.material.color.DynamicColors
import com.llamacorp.equate.EquateApp
import com.llamacorp.equate.R
import com.llamacorp.equate.databinding.ActivityMainBinding
import kotlin.math.roundToInt

/** Uses the actual inset-adjusted viewport, including multi-window and gesture navigation. */
class AdaptiveLayout(private val binding: ActivityMainBinding) {
    private val root = binding.root
    private val ctx = root.context
    private val landscape = ctx.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
    private fun px(dp: Int) = ctx.dp(dp)
    private fun Int.inDp() = (this / ctx.resources.displayMetrics.density).roundToInt()

    fun attach() {
        ViewCompat.setOnApplyWindowInsetsListener(root) { _, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
            root.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            insets
        }
        val header = binding.header
        header.root.addOnLayoutChangeListener { _, left, _, right, _, oldLeft, _, oldRight, _ ->
            // A new inset ripple may request another layout even when the width is unchanged.
            if (right - left != oldRight - oldLeft) fitHeader((right - left).inDp())
        }
        header.categoryScroll.addOnLayoutChangeListener { _, left, _, right, _, oldLeft, _, oldRight, _ ->
            val room = right - left
            if (room > 0 && room != oldRight - oldLeft) fitTabs(room)
        }
        binding.content.addOnLayoutChangeListener { v, left, top, right, bottom, l, t, r, b ->
            if (right - left != r - l || bottom - top != b - t) fitContent(v.width, v.height)
        }
        fitHeader(ctx.resources.configuration.screenWidthDp)
        styleDisplay()
        styleKeys()
    }

    private fun fitHeader(width: Int) = with(binding.header) {
        val small = ctx.resources.configuration.screenHeightDp < 670
        val gutter = ((width - if (landscape) 1120 else 620) / 2).coerceAtLeast(if (width < 365) 12 else 19)
        val offset = px(gutter)
        if (root.paddingLeft != offset) root.updatePadding(left = offset, right = offset - px(8))
        name.setTextSize(TypedValue.COMPLEX_UNIT_DIP, if (small) 23f else 26f)
        val smartWidth = if (landscape) 48 else if (width < 350) 90 else 104
        if (smartConvert.layoutParams.width != px(smartWidth)) smartConvert.updateLayoutParams {
            this.width = px(smartWidth)
        }
        val inset = when { landscape -> 4; small -> 3; else -> 6 }
        smartConvert.tile(root.tone(M.attr.colorPrimaryContainer),
            root.tone(M.attr.colorOnPrimaryContainer), 28, inset)
        val side = when { landscape -> 14; width < 350 -> 10; else -> 15 }
        smartConvert.setPadding(px(side), 0, px(side), 0)
        smartConvert.setAutoSizeTextTypeUniformWithConfiguration(8, 14, 1, TypedValue.COMPLEX_UNIT_DIP)
        if (landscape) {
            val showName = width >= 720
            val logoWidth = px(when { showName -> 132; width < 510 -> 0; else -> 42 })
            name.text = if (showName) ctx.getString(R.string.app_name) else ""
            if (name.layoutParams.width != logoWidth) name.updateLayoutParams { this.width = logoWidth }
            val room = px(width) - root.paddingLeft - root.paddingRight - logoWidth - 3 * px(48)
            if (room > 0 && categoryBar.layoutParams.width != room) {
                categoryBar.updateLayoutParams { this.width = room }
            }
        } else {
            val toolHeight = px(if (small) 42 else 60)
            toolbar?.let { if (it.layoutParams.height != toolHeight) it.updateLayoutParams { height = toolHeight } }
        }
        val h = px(if (!landscape && small) 36 else 48)
        if (categoryBar.layoutParams.height != h) categoryBar.updateLayoutParams { height = h }
    }

    private fun fitTabs(room: Int) {
        val visible = if (room.inDp() > 515) 6 else 4
        val width = room / visible
        binding.header.categories.children.forEachIndexed { i, view ->
            val box = view as LinearLayout
            val tab = box.getChildAt(0) as TextView
            val size = if (width.inDp() < 72) 13 else if (width.inDp() < 82) 14 else 15
            if (box.childCount > 1) {
                tab.setAutoSizeTextTypeUniformWithConfiguration(8, size, 1, TypedValue.COMPLEX_UNIT_DIP)
                (box.getChildAt(1) as TextView).setAutoSizeTextTypeUniformWithConfiguration(
                    8, 11, 1, TypedValue.COMPLEX_UNIT_DIP)
            } else tab.setTextSize(TypedValue.COMPLEX_UNIT_DIP, size.toFloat())
            val actual = if (i < 4) width else maxOf(width, tab.paint.measureText(tab.text.toString()).roundToInt() + px(24))
            if (box.layoutParams.width != actual) box.updateLayoutParams { this.width = actual }
        }
    }

    private fun fitContent(w: Int, h: Int) = with(binding) {
        if (w == 0 || h == 0) return
        val wide = landscape && w.inDp() >= 396 || w.inDp() >= 910 && w > h
        val narrowSplit = wide && w.inDp() < 490
        val small = h.inDp() < 570
        val margin = px(when { narrowSplit -> 6; w.inDp() < 365 -> 10; else -> 15 })
        val top = px(if (small) 3 else 10)
        val bottom = px(if (small) 4 else 12)
        val available = h - top - bottom
        val maxW = px(if (wide) 1120 else 620)
        val horizontal = maxOf(margin, (w - maxW) / 2)
        val usable = w - horizontal * 2
        val gap = px(when { narrowSplit -> 5; wide -> 10; small -> 5; else -> 16 })
        val leftWidth = if (wide) (usable - gap) * (if (narrowSplit) 55 else 53) / 100 else usable
        val bodyHeight = minOf(available, px(if (wide) 590 else 980))
        val miniature = !wide && available.inDp() < 380
        val bar = px(when { miniature -> 28; small -> 34; else -> 48 })
        val grid = when {
            wide -> (bodyHeight / 3).coerceIn(px(70), px(146))
            small -> (bodyHeight * 18 / 100).coerceAtLeast(px(58))
            else -> (bodyHeight * 16 / 100).coerceIn(px(86), px(130))
        }
        val card = when {
            wide -> (bodyHeight - grid - bar).coerceAtLeast(px(88))
            small -> (bodyHeight / 4).coerceAtLeast(px(82))
            else -> (bodyHeight * 29 / 100).coerceIn(px(145), px(280))
        }
        val keyHeight = (if (wide) bodyHeight else bodyHeight - grid - bar - card - gap)
            .coerceAtLeast(px(if (miniature || wide) 150 else 180))
        // Distribute the remainder one pixel at a time, avoiding nested weight measurements.
        fun rows(group: LinearLayout, total: Int) {
            group.children.forEachIndexed { i, child ->
                val row = total / group.childCount + if (i < total % group.childCount) 1 else 0
                if (child.layoutParams.height != row) child.updateLayoutParams { height = row }
            }
        }
        rows(units.root, grid)
        rows(keypad.root, keyHeight)

        body.orientation = if (wide) LinearLayout.HORIZONTAL else LinearLayout.VERTICAL
        body.setPadding(horizontal, top, horizontal, bottom)
        converter.updateLayoutParams { width = leftWidth }
        readout.root.updateLayoutParams { height = card }
        strip.root.updateLayoutParams { height = bar }
        strip.copyResult.updateLayoutParams { height = bar }
        val copyPadding = (bar - px(if (small) 17 else 20)) / 2
        strip.copyResult.setPadding(copyPadding, copyPadding, copyPadding, copyPadding)
        strip.formula.setTextSize(TypedValue.COMPLEX_UNIT_DIP, if (leftWidth.inDp() < 320) 11.5f else 13f)
        units.root.updateLayoutParams { height = grid }
        keypad.root.updateLayoutParams<LinearLayout.LayoutParams> {
            width = if (wide) usable - leftWidth - gap else ViewGroup.LayoutParams.MATCH_PARENT
            height = keyHeight
            marginStart = if (wide) gap else 0
            topMargin = if (wide) 0 else gap
        }
        val tight = leftWidth.inDp() < 350
        val inset = px(if (tight) 14 else 22)
        val vertical = px(when { card.inDp() < 115 -> 3; card.inDp() < 165 -> 5; else -> 12 })
        readout.display.setPadding(inset, vertical, inset, vertical)
        readout.rule.setPadding(inset - px(6), 0, inset, 0)
        val shortCard = card.inDp() < 150
        val spacer = px(if (shortCard) 26 else 22)
        val switchSize = px(when { card.inDp() < 100 -> 24; shortCard -> 29; else -> 48 })
        val switchPadding = (switchSize - px(if (shortCard) 16 else 22)) / 2
        readout.swap.updateLayoutParams { width = switchSize; height = switchSize }
        readout.swap.tile(0x30FFFFFF, Color.WHITE, 30, if (shortCard) 2 else 5)
        readout.swap.setPadding(switchPadding, switchPadding, switchPadding, switchPadding)
        listOf(readout.fromTitle, readout.toTitle).forEach { label ->
            label.isVisible = card.inDp() >= 100
            label.setTextSize(TypedValue.COMPLEX_UNIT_DIP, if (shortCard) 9f else 11f)
        }
        readout.dividerSpace.updateLayoutParams { height = spacer }
        val rowSpace = card - 2 * vertical - spacer
        readout.inputRow.updateLayoutParams { height = rowSpace / 2 }
        readout.resultRow.updateLayoutParams { height = (rowSpace + 1) / 2 }
        val limit = (leftWidth * 34 / 100).coerceAtMost(px(151))
        listOf(readout.fromAction, readout.toAction).forEach { action ->
            action.updateLayoutParams { width = limit }
        }
        listOf(readout.sourceUnit, readout.targetUnit).forEach { view ->
            view.maxWidth = limit - px(21)
            view.fitUnitLabel()
        }
        val amountSize = when { miniature -> 21; shortCard -> 26; small -> 30; else -> 37 }
        readout.inputValue.setTextSize(TypedValue.COMPLEX_UNIT_DIP, amountSize.toFloat())
        readout.resultValue.setAutoSizeTextTypeUniformWithConfiguration(
            8, if (shortCard) amountSize else 44, 1, TypedValue.COMPLEX_UNIT_DIP
        )
        readout.calculated.maxWidth = leftWidth - px(122)
        keypad.root.buttons().filterIsInstance<TextView>().forEachIndexed { i, button ->
            val size = when {
                i < 3 -> if (small) 20 else 23
                i % 4 == 3 -> if (small) 28 else 33
                else -> if (small) 24 else 28
            }
            button.setAutoSizeTextTypeUniformWithConfiguration(14, size, 1, TypedValue.COMPLEX_UNIT_DIP)
        }
    }

    private fun styleDisplay() = with(binding.readout) {
        val dynamic = (ctx.applicationContext as EquateApp).store.dynamic && DynamicColors.isDynamicColorAvailable()
        val primary = root.tone(androidx.appcompat.R.attr.colorPrimary)
        val start = if (dynamic) ColorUtils.blendARGB(primary, Color.BLACK, 0.59f)
            else ctx.getColor(R.color.panel_start)
        val end = if (dynamic) ColorUtils.blendARGB(primary, Color.BLACK, 0.38f)
            else ctx.getColor(R.color.panel_end)
        root.clipToOutline = true
        root.background = GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(start, end)).apply {
            cornerRadius = px(27).toFloat()
        }
        swap.pressMotion()
    }

    private fun styleKeys() = with(binding.keypad) {
        val compact = ctx.resources.configuration.screenHeightDp < 670
        root.buttons().forEachIndexed { index, button ->
            val colors = when {
                button === equalsButton -> androidx.appcompat.R.attr.colorPrimary to M.attr.colorOnPrimary
                button === clearButton -> M.attr.colorErrorContainer to M.attr.colorOnErrorContainer
                index % 4 == 3 -> M.attr.colorPrimaryContainer to M.attr.colorOnPrimaryContainer
                index < 3 -> M.attr.colorSecondaryContainer to M.attr.colorOnSecondaryContainer
                else -> M.attr.colorSurface to M.attr.colorOnSurface
            }
            button.tile(root.tone(colors.first), root.tone(colors.second), if (compact) 18 else 23, if (compact) 3 else 4)
            button.pressMotion()
        }
    }
}


internal fun TextView.fitUnitLabel() {
    if (maxWidth <= 0 || text.isNullOrEmpty()) return
    val maximum = dp(when {
        resources.configuration.screenHeightDp < 670 && resources.configuration.screenWidthDp < 600 -> 16
        resources.configuration.screenHeightDp < 670 -> 19
        else -> 22
    }).toFloat()
    val probe = TextPaint(paint).also { it.textSize = maximum }
    val width = probe.measureText(text.toString()).coerceAtLeast(1f)
    val size = minOf(maximum, maximum * (maxWidth - dp(2)) / width)
    setTextSize(TypedValue.COMPLEX_UNIT_PX, size.coerceAtLeast(dp(8).toFloat()))
}
