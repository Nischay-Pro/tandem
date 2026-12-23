@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.budget

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import app.tandemforactual.ui.core.ENVELOPE_BUDGET_TYPE
import app.tandemforactual.ui.core.TRACKING_BUDGET_TYPE
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.budget.setBudgetType
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.design.buttons.ActionButtonRow
import app.tandemforactual.ui.design.buttons.SegmentedSelector
import app.tandemforactual.ui.design.buttons.TandemActionButton
import app.tandemforactual.ui.design.buttons.TandemActionButtonTone
import app.tandemforactual.ui.design.buttons.TandemModalHeader
import app.tandemforactual.ui.design.feedback.BodyText
import app.tandemforactual.ui.design.rows.SectionCard
import app.tandemforactual.ui.design.sheets.SheetCard
import app.tandemforactual.ui.design.sheets.TandemChoiceDialog
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.budget_type
import app.tandemforactual.ui.generated.resources.budget_type_envelope
import app.tandemforactual.ui.generated.resources.budget_type_envelope_description
import app.tandemforactual.ui.generated.resources.budget_type_keep_envelope
import app.tandemforactual.ui.generated.resources.budget_type_keep_tracking
import app.tandemforactual.ui.generated.resources.budget_type_switch
import app.tandemforactual.ui.generated.resources.budget_type_switch_to_envelope
import app.tandemforactual.ui.generated.resources.budget_type_switch_to_envelope_changes
import app.tandemforactual.ui.generated.resources.budget_type_switch_to_tracking
import app.tandemforactual.ui.generated.resources.budget_type_switch_to_tracking_changes
import app.tandemforactual.ui.generated.resources.budget_type_tracking
import app.tandemforactual.ui.generated.resources.budget_type_tracking_description
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/** Envelope or tracking for the open budget, switched only after saying what changes. */
@Composable
internal fun BudgetTypeSection(
    state: AppState,
    mobileSession: TandemMobileSession,
) {
    val tracking = state.budgetDisplaySettings?.budgetType == TRACKING_BUDGET_TYPE
    var confirming by remember(state.selectedBudgetId) { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    SectionCard(stringResource(Res.string.budget_type), stringResource(budgetTypeDescription(tracking))) {
        Column(Modifier.padding(TandemSpacing.large)) {
            val choices =
                listOf(
                    stringResource(Res.string.budget_type_envelope) to !tracking,
                    stringResource(Res.string.budget_type_tracking) to tracking,
                )
            SegmentedSelector(choices) { index ->
                if ((index == 1) != tracking && !state.readOnlyMode) confirming = true
            }
        }
    }
    TandemChoiceDialog(confirming, { confirming = false }) {
        SheetCard(
            spacing = TandemSpacing.small,
            header = {
                TandemModalHeader(
                    title =
                        stringResource(
                            if (tracking) Res.string.budget_type_switch_to_envelope else Res.string.budget_type_switch_to_tracking,
                        ),
                    titleSize = TandemTypography.cardTitle,
                    onClose = { confirming = false },
                )
            },
            actions = {
                ActionButtonRow {
                    TandemActionButton(
                        stringResource(if (tracking) Res.string.budget_type_keep_tracking else Res.string.budget_type_keep_envelope),
                        TandemActionButtonTone.NEUTRAL,
                        Modifier.fillMaxWidth(),
                    ) { confirming = false }
                    TandemActionButton(
                        stringResource(Res.string.budget_type_switch),
                        TandemActionButtonTone.PRIMARY,
                        Modifier.fillMaxWidth(),
                        enabled = !mobileSession.isPerformingBudgetAction,
                        loading = mobileSession.isPerformingBudgetAction,
                    ) {
                        scope.launch {
                            val type = if (tracking) ENVELOPE_BUDGET_TYPE else TRACKING_BUDGET_TYPE
                            val password = state.encryptedPassword.takeIf { it.isNotBlank() }
                            if (mobileSession.budgetEdits.setBudgetType(state.selectedBudgetId, type, password)) confirming = false
                        }
                    }
                }
            },
        ) {
            BodyText(stringResource(budgetTypeSwitchChanges(toTracking = !tracking)))
        }
    }
}

internal fun budgetTypeDescription(tracking: Boolean): StringResource =
    if (tracking) {
        Res.string.budget_type_tracking_description
    } else {
        Res.string.budget_type_envelope_description
    }

internal fun budgetTypeSwitchChanges(toTracking: Boolean): StringResource =
    if (toTracking) {
        Res.string.budget_type_switch_to_tracking_changes
    } else {
        Res.string.budget_type_switch_to_envelope_changes
    }
