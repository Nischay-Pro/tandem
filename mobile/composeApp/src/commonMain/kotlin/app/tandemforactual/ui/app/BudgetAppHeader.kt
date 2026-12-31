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
import androidx.compose.foundation.layout.Spacer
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
import app.tandemforactual.ui.design.theme.currentWindowSizeInfo
import app.tandemforactual.ui.design.theme.isLargeText
import app.tandemforactual.ui.design.theme.isTightWidth
import app.tandemforactual.ui.design.theme.tandemAlloFamily
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.feature.reports.shiftReportMonthId
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.date_picker_next_month
import app.tandemforactual.ui.generated.resources.date_picker_previous_month
import app.tandemforactual.ui.generated.resources.header_budget_options
import app.tandemforactual.ui.generated.resources.header_choose_budget
import app.tandemforactual.ui.generated.resources.header_choose_month
import com.composables.icons.lucide.ChevronDown
import com.composables.icons.lucide.ChevronLeft
import com.composables.icons.lucide.ChevronRight
import com.composables.icons.lucide.EllipsisVertical
import com.composables.icons.lucide.Lucide
import org.jetbrains.compose.resources.stringResource

/** The narrowest window whose header has room for the month beside the budget name at large text. */
private const val ONE_LINE_WIDTH_DP = 700f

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
    onAddBlocked: () -> Unit,
    onOpenMenu: (() -> Unit)?,
    groupSectionKeys: List<String> = emptyList(),
) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = headerMinHeight)
            .padding(horizontal = TandemSpacing.large, vertical = TandemSpacing.small),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(TandemSpacing.extraSmall)) {
            // A low window at large text can't spare a line each for the buttons, the name and the month.
            val window = currentWindowSizeInfo()
            val oneLine = isLargeText() && window.compactHeight && window.widthDp >= ONE_LINE_WIDTH_DP
            val stacked = isTightWidth() && !oneLine
            val actions: @Composable RowScope.() -> Unit = {
                if (onAddTransaction != null) HeaderAddButton(addTransactionEnabled, onAddTransaction, onAddBlocked)
                MainCloudStatusButton(syncStatus, pendingWriteStatuses, onSync)
                BudgetHeaderOptions(route, state, groupSectionKeys, onBudget)
            }
            Row(
                modifier = Modifier.padding(bottom = if (oneLine) 0.dp else TandemSpacing.extraSmall).heightIn(min = 48.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                HeaderMenuButton(route, LocalInterfaceMode.current, onOpenMenu)
                if (stacked) {
                    Spacer(Modifier.weight(1f))
                } else {
                    BudgetHeaderTitle(headerTitle, syncCaption, syncStatus, onBudget, Modifier.weight(1f))
                }
                if (oneLine) BudgetMonthSwitcher(state, Modifier.weight(1f))
                actions()
            }
            if (stacked) BudgetHeaderTitle(headerTitle, syncCaption, syncStatus, onBudget, Modifier.fillMaxWidth())
            if (!oneLine) BudgetMonthSwitcher(state)
        }
    }
}

/** Budget name with the sync caption below it, opening the budget picker when tapped. */
@Composable
private fun BudgetHeaderTitle(
    headerTitle: String,
    syncCaption: String?,
    syncStatus: MainCloudStatus,
    onBudget: () -> Unit,
    modifier: Modifier,
) {
    val palette = tandemPalette
    val interactions = remember { MutableInteractionSource() }
    Column(
        modifier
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
            ).padding(horizontal = TandemSpacing.xxSmall),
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

/** The budget's options button with its menu. */
@Composable
private fun BudgetHeaderOptions(
    route: AppRoute,
    state: AppState,
    groupSectionKeys: List<String>,
    onBudget: () -> Unit,
) {
    var expanded by rememberSaveable(route) { mutableStateOf(false) }
    Box {
        TandemIconButton(
            Lucide.EllipsisVertical,
            stringResource(Res.string.header_budget_options),
            onClick = { expanded = true },
        )
        BudgetHeaderMenu(
            expanded = expanded,
            state = state,
            groupSectionKeys = groupSectionKeys,
            onDismiss = { expanded = false },
            onSwitchBudget = {
                expanded = false
                onBudget()
            },
        )
    }
}

/** Selected month with the month picker and previous and next month buttons. */
@Composable
private fun BudgetMonthSwitcher(
    state: AppState,
    modifier: Modifier = Modifier,
) {
    val palette = tandemPalette
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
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
