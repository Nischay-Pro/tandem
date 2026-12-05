@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.design.money

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.tandemforactual.ui.design.theme.TandemShapes
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.amount_pill_available
import app.tandemforactual.ui.generated.resources.amount_pill_overspent
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun AvailableAmountPill(
    amount: String,
    isOverspent: Boolean,
    privacyModeEnabled: Boolean = false,
    fractionDigits: Int = 2,
    statusColors: Boolean = true,
) {
    val palette = tandemPalette
    val amountSemantics =
        if (privacyModeEnabled) {
            Modifier
        } else {
            val label = stringResource(if (isOverspent) Res.string.amount_pill_overspent else Res.string.amount_pill_available, amount)
            Modifier.clearAndSetSemantics { contentDescription = label }
        }
    val color =
        when {
            !statusColors -> palette.text
            isOverspent -> palette.negative
            else -> palette.positive
        }
    val shape = RoundedCornerShape(TandemShapes.pill)
    Row(
        Modifier
            .then(amountSemantics)
            .clip(RoundedCornerShape(TandemShapes.pill))
            .background(palette.raised)
            .then(if (isOverspent) Modifier.border(1.dp, color, shape) else Modifier)
            .padding(horizontal = TandemSpacing.medium, vertical = TandemSpacing.extraSmall),
    ) {
        PrivacyAmountText(
            amount,
            privacyModeEnabled = privacyModeEnabled,
            color = color,
            fontSize = TandemTypography.label,
            fontWeight = FontWeight.SemiBold,
            fractionDigits = fractionDigits,
        )
    }
}
