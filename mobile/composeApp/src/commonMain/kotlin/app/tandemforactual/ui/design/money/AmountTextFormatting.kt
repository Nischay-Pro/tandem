@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.design.money

import androidx.compose.material.LocalTextStyle
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.em
import app.tandemforactual.ui.design.theme.TABULAR_NUMERALS_STYLE
import app.tandemforactual.ui.design.theme.tandemPalette

internal fun amountFractionRanges(
    value: String,
    fractionDigits: Int = 2,
): List<IntRange> {
    if (fractionDigits <= 0 || value.isEmpty()) return emptyList()

    return buildList {
        value.forEachIndexed { separatorIndex, separator ->
            if (separator !in AMOUNT_DECIMAL_SEPARATORS || separatorIndex == 0) return@forEachIndexed
            if (!value[separatorIndex - 1].isDigit()) return@forEachIndexed
            val firstFractionDigit = separatorIndex + 1
            val lastFractionDigit = firstFractionDigit + fractionDigits - 1
            if (lastFractionDigit >= value.length) return@forEachIndexed
            if (value.substring(firstFractionDigit, lastFractionDigit + 1).any { !it.isDigit() }) return@forEachIndexed
            if (lastFractionDigit + 1 < value.length && value[lastFractionDigit + 1].isDigit()) return@forEachIndexed
            if (lastFractionDigit + 1 < value.length && value[lastFractionDigit + 1] in AMOUNT_DECIMAL_SEPARATORS) return@forEachIndexed
            add(firstFractionDigit..lastFractionDigit)
        }
    }
}

internal fun amountAnnotatedString(
    value: String,
    fractionDigits: Int = 2,
): AnnotatedString {
    val fractionRanges = amountFractionRanges(value, fractionDigits)
    if (fractionRanges.isEmpty()) return AnnotatedString(value)

    return buildAnnotatedString {
        var nextIndex = 0
        fractionRanges.forEach { range ->
            append(value.substring(nextIndex, range.first))
            withStyle(SpanStyle(fontSize = 0.75.em)) {
                append(value.substring(range.first, range.last + 1))
            }
            nextIndex = range.last + 1
        }
        append(value.substring(nextIndex))
    }
}

/** The inherited text style with [TABULAR_NUMERALS], for an amount drawn outside [PrivacyAmountText]. */
internal val tabularTextStyle: TextStyle
    @Composable get() = LocalTextStyle.current.merge(TABULAR_NUMERALS_STYLE)

/** An amount's colour, as Activity shows it: positive for money coming in, plain text otherwise. */
@Composable
internal fun amountColor(incoming: Boolean): Color = if (incoming) tandemPalette.positive else tandemPalette.text

internal fun TextStyle.withTabularFigures(): TextStyle = merge(TABULAR_NUMERALS_STYLE)

/** Whether [text] reads as an amount: it has a digit and no word longer than a currency code, unlike a version such as Apache-2.0. */
internal fun looksLikeAmount(text: String): Boolean = text.any(Char::isDigit) && !WORD.containsMatchIn(text)

private val WORD = Regex("\\p{L}{4,}")

private val AMOUNT_DECIMAL_SEPARATORS = setOf('.', ',', '\u066b', '\uff0e')
