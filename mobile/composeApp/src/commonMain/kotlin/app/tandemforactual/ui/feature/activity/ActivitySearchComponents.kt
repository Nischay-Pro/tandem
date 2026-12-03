@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.activity

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.Icon
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.tandemforactual.ui.core.search.ActivitySearchField
import app.tandemforactual.ui.core.search.ActivitySearchFilter
import app.tandemforactual.ui.design.buttons.MIN_TOUCH_TARGET
import app.tandemforactual.ui.design.cards.SurfaceCard
import app.tandemforactual.ui.design.theme.TandemIconSize
import app.tandemforactual.ui.design.theme.TandemShapes
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.activity_search_date_is_prefix
import app.tandemforactual.ui.generated.resources.activity_search_date_prefix
import app.tandemforactual.ui.generated.resources.activity_search_remove_filter
import com.composables.icons.lucide.CalendarDays
import com.composables.icons.lucide.Check
import com.composables.icons.lucide.CircleDot
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Minus
import com.composables.icons.lucide.Plus
import com.composables.icons.lucide.Receipt
import com.composables.icons.lucide.Search
import com.composables.icons.lucide.Tags
import com.composables.icons.lucide.WalletCards
import com.composables.icons.lucide.X
import com.composables.icons.lucide.Zap
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun ActivitySearchFilterChip(
    filter: ActivitySearchFilter,
    onRemove: () -> Unit,
) {
    val palette = tandemPalette
    val label =
        localizedActivitySearchFilterLabel(
            filter,
            stringResource(Res.string.activity_search_date_prefix),
            stringResource(Res.string.activity_search_date_is_prefix),
        )
    Row(
        Modifier
            .clip(RoundedCornerShape(TandemShapes.pill))
            .background(palette.accentSurface)
            .heightIn(min = MIN_TOUCH_TARGET)
            .clickable(
                role = Role.Button,
                onClickLabel = stringResource(Res.string.activity_search_remove_filter, label),
                onClick = onRemove,
            ).padding(
                start = TandemSpacing.medium,
                end = TandemSpacing.small,
                top = TandemSpacing.small,
                bottom = TandemSpacing.small,
            ),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(TandemSpacing.small),
    ) {
        Text(
            label,
            color = palette.accent,
            fontSize = TandemTypography.caption,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Icon(
            Lucide.X,
            contentDescription = null,
            modifier = Modifier.size(TandemIconSize.small),
            tint = palette.accent,
        )
    }
}

@Composable
internal fun ActivitySearchSuggestion(
    suggestion: ActivitySearchFilter,
    onClick: () -> Unit,
) {
    val label =
        localizedActivitySearchFilterLabel(
            suggestion,
            stringResource(Res.string.activity_search_date_prefix),
            stringResource(Res.string.activity_search_date_is_prefix),
        )
    SurfaceCard(onClick = onClick) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 42.dp).padding(horizontal = TandemSpacing.medium, vertical = TandemSpacing.small),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(TandemSpacing.medium),
        ) {
            Icon(
                when (suggestion.field) {
                    ActivitySearchField.DATE_MONTH,
                    ActivitySearchField.DATE_ON,
                    ActivitySearchField.DATE_RANGE,
                    ActivitySearchField.DATE_MONTH_OF_YEAR,
                    ActivitySearchField.DATE_MONTH_DAY,
                    -> Lucide.CalendarDays

                    ActivitySearchField.ACCOUNT -> Lucide.WalletCards

                    ActivitySearchField.CATEGORY, ActivitySearchField.TAG -> Lucide.Tags

                    ActivitySearchField.TRANSFER -> Lucide.Zap

                    ActivitySearchField.CLEARED,
                    ActivitySearchField.RECONCILED,
                    ActivitySearchField.APPROVED,
                    ActivitySearchField.MATCHED,
                    -> Lucide.Check

                    ActivitySearchField.UNCLEARED,
                    ActivitySearchField.UNRECONCILED,
                    ActivitySearchField.UNAPPROVED,
                    ActivitySearchField.UNMATCHED,
                    -> Lucide.CircleDot

                    ActivitySearchField.OUTFLOW_IS, ActivitySearchField.OUTFLOW_AT_LEAST, ActivitySearchField.OUTFLOW_AT_MOST,
                    ActivitySearchField.INFLOW_IS, ActivitySearchField.INFLOW_AT_LEAST, ActivitySearchField.INFLOW_AT_MOST,
                    -> Lucide.Receipt

                    else -> Lucide.Search
                },
                contentDescription = null,
                modifier = Modifier.size(TandemIconSize.medium),
                tint = tandemPalette.accent,
            )
            Text(
                label,
                color = tandemPalette.text,
                fontSize = TandemTypography.compactBody,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
internal fun ActivitySearchQuickFilter(
    filter: ActivitySearchFilter,
    isActive: Boolean,
    onClick: () -> Unit,
) {
    val palette = tandemPalette
    val label =
        localizedActivitySearchFilterLabel(
            filter,
            stringResource(Res.string.activity_search_date_prefix),
            stringResource(Res.string.activity_search_date_is_prefix),
        )
    Row(
        Modifier
            .heightIn(min = MIN_TOUCH_TARGET)
            .clip(RoundedCornerShape(TandemShapes.pill))
            .background(palette.raised)
            .toggleable(value = isActive, role = Role.Checkbox, onValueChange = { onClick() })
            .padding(horizontal = TandemSpacing.medium, vertical = TandemSpacing.small),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(TandemSpacing.extraSmall),
    ) {
        Icon(
            if (isActive) Lucide.Minus else Lucide.Plus,
            contentDescription = null,
            modifier = Modifier.size(TandemIconSize.small),
            tint = palette.accent,
        )
        Text(label, color = palette.text, fontSize = TandemTypography.caption, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
