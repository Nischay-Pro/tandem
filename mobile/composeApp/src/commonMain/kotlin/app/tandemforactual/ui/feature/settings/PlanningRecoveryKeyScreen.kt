@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.settings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.fittingRecoveryKey
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.LocalPaneDetailRoute
import app.tandemforactual.ui.core.state.PlanningSyncStatus
import app.tandemforactual.ui.design.feedback.InlineMessage
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.design.rows.ListRow
import app.tandemforactual.ui.design.rows.ListRowOptions
import app.tandemforactual.ui.design.rows.RowBadge
import app.tandemforactual.ui.design.rows.RowLeading
import app.tandemforactual.ui.design.rows.SectionCard
import app.tandemforactual.ui.design.rows.SectionCardBody
import app.tandemforactual.ui.design.templates.PageColumn
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.recovery_key_detail
import app.tandemforactual.ui.generated.resources.recovery_key_not_needed
import app.tandemforactual.ui.generated.resources.recovery_key_not_saved
import app.tandemforactual.ui.generated.resources.recovery_key_row_detail
import app.tandemforactual.ui.generated.resources.recovery_key_section
import app.tandemforactual.ui.generated.resources.recovery_key_title
import app.tandemforactual.ui.generated.resources.sync_center_extension_needs_recovery_key
import app.tandemforactual.ui.generated.resources.sync_needs_attention
import com.composables.icons.lucide.KeyRound
import com.composables.icons.lucide.Lucide
import org.jetbrains.compose.resources.stringResource

/**
 * Whether the open budget uses a planning recovery key: planning sync is on and Actual doesn't encrypt the budget, or an
 * encrypted budget's shared key is still wrapped under a recovery key this device doesn't hold.
 */
internal fun usesPlanningRecoveryKey(
    state: AppState,
    mobileSession: TandemMobileSession,
): Boolean {
    val status = mobileSession.planning.syncStatus
    return status != PlanningSyncStatus.OFF && (!state.selectedBudgetEncrypted || status == PlanningSyncStatus.NEEDS_RECOVERY_KEY)
}

/** The Settings row that opens the planning recovery key page, flagged while the key needs saving or entering. */
@Composable
internal fun PlanningRecoveryKeySettingsRow(
    state: AppState,
    navigation: AppNavigation,
    mobileSession: TandemMobileSession,
) {
    val budgetId = state.selectedBudgetId
    val keyring = mobileSession.planning.keyring
    val needsKey = mobileSession.planning.syncStatus == PlanningSyncStatus.NEEDS_RECOVERY_KEY
    val recoveryKeyVersions by keyring.recoveryKeyVersions.collectAsState()
    val status = mobileSession.planning.syncStatus
    val saved =
        remember(budgetId, recoveryKeyVersions[budgetId], status) {
            keyring.fittingRecoveryKey(budgetId, status) == null || keyring.recoveryKeySaved(budgetId)
        }
    val detail =
        when {
            needsKey -> Res.string.sync_center_extension_needs_recovery_key
            !saved -> Res.string.recovery_key_not_saved
            else -> Res.string.recovery_key_row_detail
        }
    ListRow(
        stringResource(Res.string.recovery_key_title),
        stringResource(detail),
        leading = RowLeading.Icon(Lucide.KeyRound),
        options =
            ListRowOptions(
                selected = LocalPaneDetailRoute.current == AppRoute.PLANNING_RECOVERY_KEY,
                badge =
                    RowBadge(null, tandemPalette.warning, stringResource(Res.string.sync_needs_attention))
                        .takeIf { needsKey || !saved },
            ),
        onClick = { navigation.open(AppRoute.PLANNING_RECOVERY_KEY) },
    )
}

/** The planning recovery key: see or enter it, save it, and start over when no device has it any more. */
@Composable
internal fun PlanningRecoveryKeyScreen(
    state: AppState,
    mobileSession: TandemMobileSession,
) {
    PageColumn {
        if (usesPlanningRecoveryKey(state, mobileSession)) {
            SectionCard(stringResource(Res.string.recovery_key_section), stringResource(Res.string.recovery_key_detail)) {
                PlanningRecoveryKeyRows(state, mobileSession)
            }
        } else {
            SectionCard(stringResource(Res.string.recovery_key_section)) {
                SectionCardBody { InlineMessage(stringResource(Res.string.recovery_key_not_needed), InlineMessageKind.INFO) }
            }
        }
    }
}
