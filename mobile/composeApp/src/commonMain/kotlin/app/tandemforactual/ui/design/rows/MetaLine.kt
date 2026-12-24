@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.design.rows

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import app.tandemforactual.ui.design.money.PrivacyAmountText
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemPalette

/** The width of a space at [fontSize], so words and amounts stay apart at every text size. */
@Composable
internal fun spaceWidth(fontSize: TextUnit): Dp = with(LocalDensity.current) { (fontSize * SPACE_EM).toDp() }

/**
 * Short facts such as "Assigned $180.00" and "Spent $20.00" that wrap whole, a space apart. The "·" between two ends
 * the fact before it, so a wrapped line never starts with one.
 */
@Composable
internal fun MetaLine(
    pieces: List<@Composable () -> Unit>,
    fontSize: TextUnit = TandemTypography.caption,
    color: Color = tandemPalette.muted,
) {
    val space = spaceWidth(fontSize)
    WrappingPieces(space) {
        pieces.forEachIndexed { index, piece ->
            if (index == pieces.lastIndex) {
                piece()
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(space), verticalAlignment = Alignment.CenterVertically) {
                    piece()
                    Text(META_SEPARATOR, Modifier.clearAndSetSemantics { testTag = META_SEPARATOR_TAG }, color = color, fontSize = fontSize)
                }
            }
        }
    }
}

/** A word and an amount side by side, a space apart at every text size; [amountFirst] puts the amount before the word. */
@Composable
internal fun LabeledAmount(
    label: String,
    amount: String,
    privacyModeEnabled: Boolean,
    fractionDigits: Int,
    amountFirst: Boolean = false,
    fontSize: TextUnit = TandemTypography.caption,
    color: Color = tandemPalette.muted,
) {
    WrappingPieces(spaceWidth(fontSize)) {
        if (!amountFirst) Text(label, color = color, fontSize = fontSize)
        PrivacyAmountText(amount, privacyModeEnabled, color = color, fontSize = fontSize, fractionDigits = fractionDigits)
        if (amountFirst) Text(label, color = color, fontSize = fontSize)
    }
}

private const val SPACE_EM = 0.3f
private const val META_SEPARATOR = "·"
internal const val META_SEPARATOR_TAG = "meta-separator"
