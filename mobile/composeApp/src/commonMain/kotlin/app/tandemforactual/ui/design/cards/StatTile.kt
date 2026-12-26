@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.design.cards

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.FlowRowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.LocalTextStyle
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import app.tandemforactual.ui.design.money.tabularTextStyle
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemPalette

/** Stat tiles side by side, each taking its own line once a figure no longer fits beside the others. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun StatTileRow(content: @Composable FlowRowScope.() -> Unit) {
    FlowRow(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(TandemSpacing.small),
        verticalArrangement = Arrangement.spacedBy(TandemSpacing.small),
        content = content,
    )
}

@Composable
internal fun StatTile(
    label: String,
    value: String,
    detail: String,
    modifier: Modifier = Modifier,
    amount: Boolean = false,
    valueFontSize: TextUnit = TandemTypography.cardTitle,
    valueMaxLines: Int = Int.MAX_VALUE,
) {
    val palette = tandemPalette
    SurfaceCard(modifier = modifier, animateSizeChanges = false) {
        Column(
            Modifier.fillMaxWidth().padding(TandemSpacing.medium),
            verticalArrangement = Arrangement.spacedBy(TandemSpacing.xxSmall),
        ) {
            Text(label, color = palette.muted, fontSize = TandemTypography.label)
            Text(
                value,
                color = palette.text,
                fontSize = valueFontSize,
                fontWeight = FontWeight.SemiBold,
                maxLines = valueMaxLines,
                softWrap = valueMaxLines != 1,
                style = if (amount) tabularTextStyle else LocalTextStyle.current,
            )
            Text(
                detail,
                Modifier.fillMaxWidth(),
                color = palette.muted,
                fontSize = TandemTypography.caption,
            )
        }
    }
}
