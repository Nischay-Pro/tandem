@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.app
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.Icon
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.tandemforactual.ui.core.format.reportMonthLabel
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.LocalInterfaceMode
import app.tandemforactual.ui.core.state.MainCloudStatus
import app.tandemforactual.ui.design.buttons.MIN_TOUCH_TARGET
import app.tandemforactual.ui.design.buttons.TandemIconButton
import app.tandemforactual.ui.design.inputs.tandemPressable
import app.tandemforactual.ui.design.theme.TandemIconSize
import app.tandemforactual.ui.design.theme.TandemShapes
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemAlloFamily
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.feature.reports.shiftReportMonthId
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.date_picker_next_month
import app.tandemforactual.ui.generated.resources.date_picker_previous_month
import app.tandemforactual.ui.generated.resources.header_budget_options
import app.tandemforactual.ui.generated.resources.header_choose_budget
import app.tandemforactual.ui.generated.resources.header_choose_month
import app.tandemforactual.ui.generated.resources.nav_add_transaction
import app.tandemforactual.ui.generated.resources.nav_read_only_on
import com.composables.icons.lucide.ChevronDown
import com.composables.icons.lucide.ChevronLeft
import com.composables.icons.lucide.ChevronRight
import com.composables.icons.lucide.EllipsisVertical
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Plus
import org.jetbrains.compose.resources.stringResource

/** Budget tab header: budget name, sync caption, add and sync buttons, options menu, and the month switcher. */
@Composable
internal fun BudgetAppHeader(
    route: AppRoute,
    state: AppState,
    headerTitle: String,
    headerMinHeight: Dp,
    syncStatus: MainCloudStatus,
    pendingWriteStatuses: Collection<String>,
    onSync: () -> Unit,
    onBudget: () -> Unit,
    syncCaption: String?,
    onAddTransaction: (() -> Unit)?,
    addTransactionEnabled: Boolean,
    onOpenMenu: (() -> Unit)?,
    groupSectionKeys: List<String> = emptyList(),
) {
    val palette = tandemPalette
    var headerMenuExpanded by rememberSaveable(route) { mutableStateOf(false) }
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = headerMinHeight)
            .padding(horizontal = TandemSpacing.large, vertical = TandemSpacing.small),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(TandemSpacing.extraSmall)) {
            Row(
                modifier = Modifier.padding(bottom = TandemSpacing.extraSmall).heightIn(min = 48.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                HeaderMenuButton(route, LocalInterfaceMode.current, onOpenMenu)
                BudgetHeaderTitle(headerTitle, syncCaption, syncStatus, onBudget)
                if (onAddTransaction != null) {
                    TandemIconButton(
                        Lucide.Plus,
                        stringResource(if (addTransactionEnabled) Res.string.nav_add_transaction else Res.string.nav_read_only_on),
                        enabled = addTransactionEnabled,
                        iconSizeDp = 20,
                        onClick = onAddTransaction,
                    )
                }
                MainCloudStatusButton(syncStatus, pendingWriteStatuses, onSync)
                Box {
                    TandemIconButton(
                        Lucide.EllipsisVertical,
                        stringResource(Res.string.header_budget_options),
                        onClick = { headerMenuExpanded = true },
                    )
                    BudgetHeaderMenu(
                        expanded = headerMenuExpanded,
                        state = state,
                        groupSectionKeys = groupSectionKeys,
                        onDismiss = { headerMenuExpanded = false },
                        onSwitchBudget = {
                            headerMenuExpanded = false
                            onBudget()
                        },
                    )
                }
            }
            BudgetMonthSwitcher(state)
        }
    }
}

/** Budget name with the sync caption below it, opening the budget picker when tapped. */
@Composable
private fun RowScope.BudgetHeaderTitle(
    headerTitle: String,
    syncCaption: String?,
    syncStatus: MainCloudStatus,
    onBudget: () -> Unit,
) {
    val palette = tandemPalette
    val interactions = remember { MutableInteractionSource() }
    Column(
        Modifier
            .weight(1f)
            .padding(end = TandemSpacing.small)
            .heightIn(min = MIN_TOUCH_TARGET)
            .tandemPressable(interactions)
            .clip(RoundedCornerShape(TandemShapes.control))
            .clickable(
                interactionSource = interactions,
                indication = LocalIndication.current,
                role = Role.Button,
                onClickLabel = stringResource(Res.string.header_choose_budget),
                onClick = onBudget,
            ),
        verticalArrangement = Arrangement.Center,
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(TandemSpacing.xxSmall),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                headerTitle,
                modifier = Modifier.weight(1f, fill = false),
                color = palette.text,
                fontSize = headerTitleSize(),
                fontWeight = FontWeight.SemiBold,
                fontFamily = tandemAlloFamily(),
            )
            Icon(
                Lucide.ChevronDown,
                contentDescription = null,
                modifier = Modifier.padding(top = TandemSpacing.xxSmall).size(TandemIconSize.medium),
                tint = palette.muted,
            )
        }
        syncCaption?.let { caption ->
            Text(
                caption,
                color = if (syncStatus == MainCloudStatus.ERROR) palette.negative else palette.muted,
                fontSize = TandemTypography.caption,
            )
        }
    }
}

/** Selected month with the month picker and previous and next month buttons. */
@Composable
private fun BudgetMonthSwitcher(state: AppState) {
    val palette = tandemPalette
    Row(verticalAlignment = Alignment.CenterVertically) {
        Row(
            Modifier
                .weight(1f)
                .heightIn(min = MIN_TOUCH_TARGET)
                .clickable(
                    role = Role.Button,
                    onClickLabel = stringResource(Res.string.header_choose_month),
                    onClick = { state.isBudgetMonthPickerOpen = true },
                ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(TandemSpacing.extraSmall),
        ) {
            Text(
                state.selectedMonth,
                modifier = Modifier.weight(1f, fill = false),
                color = palette.text,
                fontSize = TandemTypography.action,
                fontWeight = FontWeight.SemiBold,
            )
            Icon(
                Lucide.ChevronDown,
                contentDescription = null,
                modifier = Modifier.size(TandemIconSize.medium),
                tint = palette.muted,
            )
        }
        TandemIconButton(
            Lucide.ChevronLeft,
            stringResource(Res.string.date_picker_previous_month),
            sizeDp = 36,
            iconSizeDp = 20,
            onClick = { state.shiftBudgetMonth(-1) },
        )
        TandemIconButton(
            Lucide.ChevronRight,
            stringResource(Res.string.date_picker_next_month),
            sizeDp = 36,
            iconSizeDp = 20,
            onClick = { state.shiftBudgetMonth(1) },
        )
    }
}

internal fun AppState.shiftBudgetMonth(offset: Int) {
    showBudgetMonth(shiftReportMonthId(selectedMonthId, offset) ?: return)
}

internal fun AppState.showBudgetMonth(monthId: String) {
    selectedMonthId = monthId
    selectedMonth = reportMonthLabel(monthId)
}
