@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.budget.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material.Icon
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import app.tandemforactual.ui.core.format.currentMonthId
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.planning.snoozeTarget
import app.tandemforactual.ui.core.session.planning.unsnoozeTarget
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.LiveCategorySummary
import app.tandemforactual.ui.core.ui.maskedName
import app.tandemforactual.ui.design.buttons.TandemActionButton
import app.tandemforactual.ui.design.buttons.TandemActionButtonTone
import app.tandemforactual.ui.design.theme.TandemIconSize
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.budget_target_snooze
import app.tandemforactual.ui.generated.resources.budget_target_snoozed
import app.tandemforactual.ui.generated.resources.budget_target_snoozed_detail
import app.tandemforactual.ui.generated.resources.budget_target_snoozed_row
import app.tandemforactual.ui.generated.resources.budget_target_unsnooze
import com.composables.icons.lucide.AlarmClock
import com.composables.icons.lucide.AlarmClockOff
import com.composables.icons.lucide.Lucide
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

/** Snoozes the category's target for the current month, or lets a [snoozed] one count again; only in the current month. */
@Composable
internal fun TargetSnoozeButton(
    state: AppState,
    mobileSession: TandemMobileSession,
    category: LiveCategorySummary,
    snoozed: Boolean,
    scope: CoroutineScope,
) {
    val month = state.selectedMonthId
    if (month != currentMonthId()) return
    val name = maskedName(category.name)
    TandemActionButton(
        stringResource(if (snoozed) Res.string.budget_target_unsnooze else Res.string.budget_target_snooze),
        TandemActionButtonTone.NEUTRAL,
        Modifier.fillMaxWidth(),
        icon = if (snoozed) Lucide.AlarmClock else Lucide.AlarmClockOff,
    ) {
        scope.launch {
            if (snoozed) {
                mobileSession.unsnoozeTarget(state.selectedBudgetId, category.id, name)
            } else {
                mobileSession.snoozeTarget(state.selectedBudgetId, category.id, name, month)
            }
        }
    }
}

/** Says the category's target is snoozed this month, in place of how it stands against it. */
@Composable
internal fun TargetSnoozedNotice() {
    val palette = tandemPalette
    Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(TandemSpacing.small)) {
        Icon(Lucide.AlarmClockOff, contentDescription = null, tint = palette.muted, modifier = Modifier.size(TandemIconSize.medium))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(TandemSpacing.xxSmall)) {
            Text(stringResource(Res.string.budget_target_snoozed), color = palette.text, fontSize = TandemTypography.body)
            Text(stringResource(Res.string.budget_target_snoozed_detail), color = palette.muted, fontSize = TandemTypography.caption)
        }
    }
}

/** A quiet mark on a budget row whose target is snoozed this month. */
@Composable
internal fun TargetSnoozedIcon() {
    Icon(
        Lucide.AlarmClockOff,
        contentDescription = stringResource(Res.string.budget_target_snoozed_row),
        tint = tandemPalette.muted,
        modifier = Modifier.size(TandemIconSize.small),
    )
}
