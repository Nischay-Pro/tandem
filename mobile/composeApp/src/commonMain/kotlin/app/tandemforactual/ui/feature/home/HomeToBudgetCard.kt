@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.home

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.Icon
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import app.tandemforactual.data.store.BudgetDisplaySettings
import app.tandemforactual.ui.core.format.formatCurrency
import app.tandemforactual.ui.core.state.BudgetAssignmentKind
import app.tandemforactual.ui.core.state.presentBudgetAssignment
import app.tandemforactual.ui.design.cards.SurfaceCard
import app.tandemforactual.ui.design.money.PrivacyAmountText
import app.tandemforactual.ui.design.rows.DividerLine
import app.tandemforactual.ui.design.rows.LabelAndValue
import app.tandemforactual.ui.design.rows.ListRow
import app.tandemforactual.ui.design.rows.RowLeading
import app.tandemforactual.ui.design.theme.TandemIconSize
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.auto_assign_title
import app.tandemforactual.ui.generated.resources.home_auto_assign_detail
import app.tandemforactual.ui.generated.resources.home_open_budget
import com.composables.icons.lucide.ChevronRight
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Sparkles
import org.jetbrains.compose.resources.stringResource

/** This month's money left to budget, or how far it is overbudgeted, at the top of Home; tapping opens the budget. */
@Composable
internal fun HomeToBudgetCard(
    toBudgetMinor: Long,
    settings: BudgetDisplaySettings?,
    privacyModeEnabled: Boolean,
    onOpenBudget: () -> Unit,
    onAutoAssign: (() -> Unit)? = null,
) {
    val palette = tandemPalette
    val assignment = presentBudgetAssignment(toBudgetMinor)
    val color =
        when (assignment.kind) {
            BudgetAssignmentKind.OVERBUDGETED -> palette.negative
            BudgetAssignmentKind.TO_BUDGET -> palette.positive
            BudgetAssignmentKind.ALL_ASSIGNED -> palette.muted
        }
    SurfaceCard {
        Row(
            Modifier
                .fillMaxWidth()
                .clickable(
                    role = Role.Button,
                    onClickLabel = stringResource(Res.string.home_open_budget),
                    onClick = onOpenBudget,
                ).padding(TandemSpacing.large),
            horizontalArrangement = Arrangement.spacedBy(TandemSpacing.small),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            LabelAndValue(
                modifier = Modifier.weight(1f),
                value = {
                    if (assignment.kind != BudgetAssignmentKind.ALL_ASSIGNED) {
                        PrivacyAmountText(
                            formatCurrency(assignment.amountMinor, settings),
                            privacyModeEnabled,
                            color = color,
                            fontSize = TandemTypography.cardTitle,
                            fontWeight = FontWeight.Bold,
                            fractionDigits = settings?.currencyFractionDigits ?: 2,
                            animateChanges = true,
                        )
                    }
                },
            ) {
                Text(
                    stringResource(assignment.label),
                    color = palette.text,
                    fontSize = TandemTypography.body,
                    fontWeight = FontWeight.SemiBold,
                )
            }
            Icon(Lucide.ChevronRight, contentDescription = null, modifier = Modifier.size(TandemIconSize.medium), tint = palette.muted)
        }
        if (assignment.kind == BudgetAssignmentKind.TO_BUDGET && onAutoAssign != null) {
            DividerLine()
            ListRow(
                stringResource(Res.string.auto_assign_title),
                stringResource(Res.string.home_auto_assign_detail),
                leading = RowLeading.Icon(Lucide.Sparkles),
                onClick = onAutoAssign,
            )
        }
    }
}
