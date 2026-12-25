@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.sync
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import app.tandemforactual.ui.design.cards.SurfaceCard
import app.tandemforactual.ui.design.feedback.InlineMessage
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.design.rows.DividerLine
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.isTightWidth
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.sync_conflict_field_header
import app.tandemforactual.ui.generated.resources.sync_conflict_this_device
import app.tandemforactual.ui.generated.resources.sync_conflict_values_hidden
import org.jetbrains.compose.resources.stringResource

@Composable
private fun ConflictTableHeader(
    deviceHeader: String,
    actualLabel: String,
) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = TandemSpacing.large, vertical = TandemSpacing.small),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        listOf(
            stringResource(Res.string.sync_conflict_field_header),
            deviceHeader,
            actualLabel,
        ).forEach { header ->
            Text(
                header.uppercase(),
                Modifier.weight(1f),
                color = tandemPalette.muted,
                fontSize = TandemTypography.micro,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = TandemTypography.captionLetterSpacing,
            )
        }
    }
}

@Composable
internal fun ConflictCompareTable(
    comparisons: List<ConflictFieldComparison>,
    actualLabel: String,
) {
    val palette = tandemPalette
    val deviceHeader = stringResource(Res.string.sync_conflict_this_device)
    val stacked = isTightWidth()
    SurfaceCard {
        Column(Modifier.fillMaxWidth().padding(vertical = TandemSpacing.small)) {
            if (!stacked) ConflictTableHeader(deviceHeader, actualLabel)
            if (comparisons.any { it.hiddenDifference }) {
                HiddenValuesNote(Modifier.padding(horizontal = TandemSpacing.large, vertical = TandemSpacing.small))
            }
            comparisons.forEach { comparison ->
                DividerLine()
                val differs = comparison.differs
                if (stacked) {
                    StackedComparison(comparison, deviceHeader, actualLabel, differs)
                    return@forEach
                }
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = TandemSpacing.large, vertical = TandemSpacing.medium),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(comparison.label, Modifier.weight(1f), color = palette.muted, fontSize = TandemTypography.compactBody)
                    Text(
                        comparison.editedValue,
                        Modifier.weight(1f),
                        color = if (differs) palette.accent else palette.text,
                        fontSize = TandemTypography.compactBody,
                        fontWeight = if (differs) FontWeight.SemiBold else FontWeight.Normal,
                    )
                    Text(
                        comparison.actualValue,
                        Modifier.weight(1f),
                        color = if (differs) palette.warning else palette.text,
                        fontSize = TandemTypography.compactBody,
                        fontWeight = if (differs) FontWeight.SemiBold else FontWeight.Normal,
                    )
                }
            }
        }
    }
}

/** One field with each version's value under its name, for text sizes where three columns would break words. */
@Composable
private fun StackedComparison(
    comparison: ConflictFieldComparison,
    deviceLabel: String,
    actualLabel: String,
    differs: Boolean,
) {
    val palette = tandemPalette
    Column(
        Modifier.fillMaxWidth().padding(horizontal = TandemSpacing.large, vertical = TandemSpacing.medium),
        verticalArrangement = Arrangement.spacedBy(TandemSpacing.extraSmall),
    ) {
        Text(comparison.label, color = palette.muted, fontSize = TandemTypography.compactBody)
        listOf(
            Triple(deviceLabel, comparison.editedValue, if (differs) palette.accent else palette.text),
            Triple(actualLabel, comparison.actualValue, if (differs) palette.warning else palette.text),
        ).forEach { (name, value, color) ->
            Text(name, color = palette.muted, fontSize = TandemTypography.caption)
            Text(
                value,
                color = color,
                fontSize = TandemTypography.compactBody,
                fontWeight = if (differs) FontWeight.SemiBold else FontWeight.Normal,
            )
        }
    }
}

/** Says why two values look alike while they differ, and how to see them. */
@Composable
internal fun HiddenValuesNote(modifier: Modifier = Modifier) {
    InlineMessage(stringResource(Res.string.sync_conflict_values_hidden), InlineMessageKind.INFO, modifier)
}
