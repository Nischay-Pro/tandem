@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.design.feedback

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.tandemPalette

/** Text with a badge beside it when both fit, otherwise the badge moves to its own line so it is never squeezed. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun TextWithBadge(
    badge: String?,
    modifier: Modifier = Modifier,
    badgeColor: Color = tandemPalette.accent,
    text: @Composable () -> Unit,
) {
    FlowRow(
        modifier,
        horizontalArrangement = Arrangement.spacedBy(TandemSpacing.small),
        verticalArrangement = Arrangement.spacedBy(TandemSpacing.xxSmall),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        text()
        if (badge != null) Badge(badge, badgeColor)
    }
}
