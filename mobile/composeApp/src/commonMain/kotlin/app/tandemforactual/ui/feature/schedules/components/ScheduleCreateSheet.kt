@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.schedules.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.design.buttons.TandemModalHeader
import app.tandemforactual.ui.design.sheets.SheetCard
import app.tandemforactual.ui.design.sheets.TandemTaskSheet
import app.tandemforactual.ui.design.sheets.rememberDiscardChangesGuard
import app.tandemforactual.ui.design.templates.KeypadBesideWhenShort
import app.tandemforactual.ui.design.templates.LocalKeypadBeside
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.schedules_make_schedule
import app.tandemforactual.ui.generated.resources.sync_schedule_action_create
import org.jetbrains.compose.resources.stringResource

/** The new-schedule form in a sheet over the list of bills. */
@Composable
internal fun ScheduleCreateSheet(
    mobileSession: TandemMobileSession,
    selection: ScheduleSelectionState,
    hasChanges: Boolean = false,
    form: ScheduleFormSlots,
) {
    val requestDismiss = rememberDiscardChangesGuard(hasChanges = hasChanges) { selection.creating = false }
    val close = { if (!mobileSession.isPerformingBudgetAction) requestDismiss() }
    TandemTaskSheet(visible = selection.creating, onDismissRequest = close, onDismissed = { selection.linkTransactionId = null }) {
        form.provide {
            SheetCard(
                maxWidth = 520.dp,
                header = { ScheduleCreateHeader(mobileSession, selection, close) },
                actions = { form.footer(close) },
            ) { form.body() }
        }
    }
}

/** The new-schedule form in the pane beside the list. */
@Composable
internal fun ScheduleCreatePane(
    mobileSession: TandemMobileSession,
    selection: ScheduleSelectionState,
    hasChanges: Boolean = false,
    form: ScheduleFormSlots,
) {
    val requestDismiss = rememberDiscardChangesGuard(hasChanges = hasChanges) { selection.creating = false }
    val close = { if (!mobileSession.isPerformingBudgetAction) requestDismiss() }
    form.provide {
        KeypadBesideWhenShort(Modifier.fillMaxSize(), side = { form.footer(close) }) {
            Column(Modifier.fillMaxSize()) {
                Column(
                    Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = TandemSpacing.screen, vertical = TandemSpacing.large),
                    verticalArrangement = Arrangement.spacedBy(TandemSpacing.medium),
                ) {
                    ScheduleCreateHeader(mobileSession, selection, close)
                    form.body()
                }
                if (!LocalKeypadBeside.current) {
                    Column(Modifier.padding(horizontal = TandemSpacing.screen, vertical = TandemSpacing.medium)) { form.footer(close) }
                }
            }
        }
    }
}

@Composable
private fun ScheduleCreateHeader(
    mobileSession: TandemMobileSession,
    selection: ScheduleSelectionState,
    onClose: () -> Unit,
) {
    TandemModalHeader(
        title =
            stringResource(
                if (selection.linkTransactionId != null) Res.string.schedules_make_schedule else Res.string.sync_schedule_action_create,
            ),
        onClose = onClose,
        enabled = !mobileSession.isPerformingBudgetAction,
    )
}
