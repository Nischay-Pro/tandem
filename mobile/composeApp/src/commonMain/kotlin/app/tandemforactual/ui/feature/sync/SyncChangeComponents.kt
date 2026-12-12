@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.sync
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.Icon
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.tandemforactual.ui.design.cards.SurfaceCard
import app.tandemforactual.ui.design.feedback.badgeSurface
import app.tandemforactual.ui.design.money.tabularTextStyle
import app.tandemforactual.ui.design.templates.DisplayHeadline
import app.tandemforactual.ui.design.theme.TandemIconSize
import app.tandemforactual.ui.design.theme.TandemShapes
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemAlloFamily
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.sync_open_item
import com.composables.icons.lucide.ChevronRight
import com.composables.icons.lucide.Lucide
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun SyncCountChip(
    label: String,
    color: androidx.compose.ui.graphics.Color,
) {
    Text(
        label.uppercase(),
        Modifier
            .badgeSurface(color, RoundedCornerShape(TandemShapes.pill))
            .padding(horizontal = TandemSpacing.medium, vertical = TandemSpacing.extraSmall),
        color = color,
        fontSize = TandemTypography.caption,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = TandemTypography.captionLetterSpacing,
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun AmountTransitionLine(change: BudgetAmountChange) {
    FlowRow(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalArrangement = Arrangement.spacedBy(TandemSpacing.xxSmall),
    ) {
        Text(
            change.label,
            modifier = Modifier.padding(end = TandemSpacing.extraSmall),
            color = tandemPalette.text,
            fontSize = TandemTypography.caption,
            fontWeight = FontWeight.Medium,
        )
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(TandemSpacing.extraSmall)) {
            Text(
                change.before,
                color = tandemPalette.muted,
                fontSize = TandemTypography.caption,
                style = tabularTextStyle,
            )
            Text("→", color = tandemPalette.accent, fontSize = TandemTypography.caption, fontWeight = FontWeight.Bold)
            Text(
                change.after,
                color = tandemPalette.text,
                fontSize = TandemTypography.caption,
                fontWeight = FontWeight.SemiBold,
                style = tabularTextStyle,
            )
        }
    }
}

@Composable
internal fun SyncPageHeading(
    eyebrow: String,
    title: String,
    detail: String?,
) {
    val palette = tandemPalette
    Column(verticalArrangement = Arrangement.spacedBy(TandemSpacing.small)) {
        Text(
            eyebrow.uppercase(),
            color = palette.muted,
            fontSize = TandemTypography.caption,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = TandemTypography.captionLetterSpacing,
        )
        DisplayHeadline(title)
        detail?.let {
            Text(
                it,
                color = palette.muted,
                fontSize = TandemTypography.body,
                lineHeight = TandemTypography.bodyLineHeight,
            )
        }
    }
}

@Composable
internal fun SyncCountTile(
    label: String,
    count: Int,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    color: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(TandemShapes.medium)
    Row(
        modifier
            .clip(shape)
            .background(color.copy(alpha = 0.09f))
            .border(1.dp, color.copy(alpha = 0.28f), shape)
            .clickable(role = Role.Button, onClickLabel = stringResource(Res.string.sync_open_item, label), onClick = onClick)
            .padding(horizontal = TandemSpacing.small, vertical = TandemSpacing.medium),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(TandemSpacing.small),
    ) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(TandemIconSize.medium), tint = color)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(TandemSpacing.xxSmall)) {
            Text(count.toString(), color = tandemPalette.text, fontSize = TandemTypography.cardTitle, fontWeight = FontWeight.Bold)
            Text(label, color = tandemPalette.muted, fontSize = TandemTypography.micro)
        }
        Icon(Lucide.ChevronRight, contentDescription = null, modifier = Modifier.size(TandemIconSize.medium), tint = color)
    }
}

@Composable
internal fun ChangeSectionHeading(
    title: String,
    detail: String,
) {
    Row(
        Modifier.fillMaxWidth().padding(top = TandemSpacing.small),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            title,
            modifier = Modifier.weight(1f),
            color = tandemPalette.text,
            fontSize = TandemTypography.sectionTitle,
            fontFamily = tandemAlloFamily(),
            fontWeight = FontWeight.Bold,
        )
        Text(detail, color = tandemPalette.muted, fontSize = TandemTypography.label)
    }
}

@Composable
internal fun SyncChangeSection(
    title: String,
    detail: String,
    content: @Composable () -> Unit,
) {
    Column(
        Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(TandemSpacing.small),
    ) {
        ChangeSectionHeading(title, detail)
        SurfaceCard {
            Column(Modifier.fillMaxWidth()) { content() }
        }
    }
}
