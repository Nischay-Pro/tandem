@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.sync

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.Icon
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import app.tandemforactual.ui.design.money.tabularTextStyle
import app.tandemforactual.ui.design.rows.DividerLine
import app.tandemforactual.ui.design.rows.SectionCard
import app.tandemforactual.ui.design.theme.TandemIconSize
import app.tandemforactual.ui.design.theme.TandemShapes
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.sync_conflict_actual
import app.tandemforactual.ui.generated.resources.sync_conflict_changed_details
import app.tandemforactual.ui.generated.resources.sync_conflict_your_edit
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun ConflictNote(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    detail: String,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(TandemShapes.large))
            .background(tandemPalette.raised)
            .padding(TandemSpacing.large),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(TandemSpacing.medium),
    ) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(TandemIconSize.medium), tint = tandemPalette.warning)
        Column(verticalArrangement = Arrangement.spacedBy(TandemSpacing.xxSmall)) {
            Text(title, color = tandemPalette.text, fontSize = TandemTypography.body, fontWeight = FontWeight.SemiBold)
            Text(detail, color = tandemPalette.muted, fontSize = TandemTypography.caption)
        }
    }
}

@Composable
internal fun ConflictValueCard(
    label: String,
    amount: String,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.clip(RoundedCornerShape(TandemShapes.medium)).background(tandemPalette.raised).padding(TandemSpacing.medium),
        verticalArrangement = Arrangement.spacedBy(TandemSpacing.extraSmall),
    ) {
        Text(label, color = tandemPalette.muted, fontSize = TandemTypography.micro)
        Text(
            amount,
            color = tandemPalette.text,
            fontSize = TandemTypography.cardTitle,
            fontWeight = FontWeight.Bold,
            style = tabularTextStyle,
        )
    }
}

@Composable
internal fun ConflictComparisonCard(
    comparisons: List<ConflictFieldComparison>,
    actualLabel: String = stringResource(Res.string.sync_conflict_actual),
) {
    SectionCard(stringResource(Res.string.sync_conflict_changed_details)) {
        comparisons.forEachIndexed { index, comparison ->
            if (index > 0) DividerLine()
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = TandemSpacing.large, vertical = TandemSpacing.medium),
                verticalArrangement = Arrangement.spacedBy(TandemSpacing.extraSmall),
            ) {
                Text(comparison.label, color = tandemPalette.text, fontSize = TandemTypography.label, fontWeight = FontWeight.SemiBold)
                Row(horizontalArrangement = Arrangement.spacedBy(TandemSpacing.medium), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(TandemSpacing.extraSmall)) {
                        Text(
                            stringResource(Res.string.sync_conflict_your_edit),
                            color = tandemPalette.muted,
                            fontSize = TandemTypography.micro,
                        )
                        Text(comparison.editedValue, color = tandemPalette.text, fontSize = TandemTypography.compactBody)
                    }
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(TandemSpacing.extraSmall)) {
                        Text(actualLabel, color = tandemPalette.muted, fontSize = TandemTypography.micro)
                        Text(comparison.actualValue, color = tandemPalette.text, fontSize = TandemTypography.compactBody)
                    }
                }
            }
        }
    }
}
