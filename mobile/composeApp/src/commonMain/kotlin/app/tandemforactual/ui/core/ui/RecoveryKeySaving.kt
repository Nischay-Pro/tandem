@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.core.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import app.tandemforactual.data.store.isDemoBudgetId
import app.tandemforactual.ui.core.platform.rememberSecretCopier
import app.tandemforactual.ui.core.platform.rememberTextSharer
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.formatRecoveryKey
import app.tandemforactual.ui.core.session.planning.PlanningStartOver
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.design.buttons.TandemActionButton
import app.tandemforactual.ui.design.buttons.TandemActionButtonTone
import app.tandemforactual.ui.design.buttons.TandemModalHeader
import app.tandemforactual.ui.design.feedback.AnimatedReveal
import app.tandemforactual.ui.design.feedback.InlineMessage
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.design.rows.ListRow
import app.tandemforactual.ui.design.rows.ListRowOptions
import app.tandemforactual.ui.design.rows.RowBadge
import app.tandemforactual.ui.design.rows.RowLeading
import app.tandemforactual.ui.design.sheets.ConfirmedDestructiveButton
import app.tandemforactual.ui.design.sheets.DestructiveConfirmation
import app.tandemforactual.ui.design.sheets.SheetCard
import app.tandemforactual.ui.design.sheets.TandemTaskSheet
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.recovery_key_copy
import app.tandemforactual.ui.generated.resources.recovery_key_save_detail
import app.tandemforactual.ui.generated.resources.recovery_key_save_row_detail
import app.tandemforactual.ui.generated.resources.recovery_key_save_title
import app.tandemforactual.ui.generated.resources.recovery_key_saved
import app.tandemforactual.ui.generated.resources.recovery_key_share
import app.tandemforactual.ui.generated.resources.recovery_key_start_over
import app.tandemforactual.ui.generated.resources.recovery_key_start_over_changed
import app.tandemforactual.ui.generated.resources.recovery_key_start_over_confirm
import app.tandemforactual.ui.generated.resources.recovery_key_start_over_failed
import app.tandemforactual.ui.generated.resources.recovery_key_start_over_needs_server
import app.tandemforactual.ui.generated.resources.recovery_key_start_over_update_server
import app.tandemforactual.ui.generated.resources.recovery_key_start_over_warning
import app.tandemforactual.ui.generated.resources.setup_cancel
import app.tandemforactual.ui.generated.resources.sync_needs_attention
import com.composables.icons.lucide.Copy
import com.composables.icons.lucide.KeyRound
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Share2
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

/** Shows the planning recovery key with ways to keep it, until the person confirms it's saved. */
@Composable
internal fun SaveRecoveryKeySheet(
    visible: Boolean,
    recoveryKey: String,
    onSaved: () -> Unit,
    onDismiss: () -> Unit,
) {
    val palette = tandemPalette
    val copy = rememberSecretCopier()
    val share = rememberTextSharer()
    TandemTaskSheet(visible = visible, onDismissRequest = onDismiss, onDismissed = {}, secure = true) {
        SheetCard(
            header = { TandemModalHeader(stringResource(Res.string.recovery_key_save_title), onClose = onDismiss) },
        ) {
            Text(stringResource(Res.string.recovery_key_save_detail), color = palette.muted, fontSize = TandemTypography.compactBody)
            Text(
                recoveryKey,
                color = palette.text,
                fontSize = TandemTypography.body,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Medium,
            )
            TandemActionButton(
                stringResource(Res.string.recovery_key_copy),
                TandemActionButtonTone.NEUTRAL,
                Modifier.fillMaxWidth(),
                icon = Lucide.Copy,
            ) { copy(recoveryKey) }
            TandemActionButton(
                stringResource(Res.string.recovery_key_share),
                TandemActionButtonTone.NEUTRAL,
                Modifier.fillMaxWidth(),
                icon = Lucide.Share2,
            ) { share(recoveryKey) }
            TandemActionButton(stringResource(Res.string.recovery_key_saved), TandemActionButtonTone.PRIMARY, Modifier.fillMaxWidth()) {
                onSaved()
            }
        }
    }
}

/** Reminds the person to save the recovery key, which Settings shows until they confirm it's saved. */
@Composable
internal fun SaveRecoveryKeyRow(onClick: () -> Unit) {
    ListRow(
        stringResource(Res.string.recovery_key_save_title),
        stringResource(Res.string.recovery_key_save_row_detail),
        leading = RowLeading.Icon(Lucide.KeyRound),
        options =
            ListRowOptions(
                badge = RowBadge(null, tandemPalette.warning, stringResource(Res.string.sync_needs_attention)),
            ),
        onClick = onClick,
    )
}

/**
 * Starting planning sync over for one budget. It runs in the session rather than the screen, so leaving the screen
 * can't cut it short, and lives with the screen rather than the button, which goes away once planning sync works again
 * while the new recovery key still has to be shown.
 */
internal class PlanningStartOverState(
    private val mobileSession: TandemMobileSession,
    private val budgetId: String,
) {
    var running by mutableStateOf(false)
        private set
    var outcome by mutableStateOf<PlanningStartOver?>(null)
        private set
    var showingNewKey by mutableStateOf(false)

    /** True when the extension service is known to be too old to start over, so only an update notice shows. */
    val needsServerUpdate: Boolean get() = mobileSession.planning.startOver.needsServerUpdate

    /** True when this device couldn't unwrap the budget's shared key and no other device is known to have started over. */
    val canStart: Boolean get() = mobileSession.planning.keyStatus.canStartOver(budgetId)

    /** Whether to show the action: while it can start, or to say another device already started over. */
    val offered: Boolean get() = canStart || outcome == PlanningStartOver.CHANGED_ELSEWHERE

    fun start() {
        running = true
        outcome = null
        mobileSession.sessionScope.launch {
            val result = mobileSession.planning.startOver.start(budgetId)
            outcome = result
            running = false
            if (result == PlanningStartOver.DONE) showingNewKey = true
        }
    }
}

@Composable
internal fun rememberPlanningStartOver(
    mobileSession: TandemMobileSession,
    budgetId: String,
): PlanningStartOverState = remember(mobileSession, budgetId) { PlanningStartOverState(mobileSession, budgetId) }

/** Starts planning sync over without the recovery key, behind a confirmation, when no device left can open what synced. */
@Composable
internal fun PlanningStartOverAction(startOver: PlanningStartOverState) {
    Column(
        Modifier.fillMaxWidth().padding(TandemSpacing.large),
        verticalArrangement = Arrangement.spacedBy(TandemSpacing.medium),
    ) {
        if (startOver.needsServerUpdate) {
            InlineMessage(stringResource(Res.string.recovery_key_start_over_update_server), InlineMessageKind.INFO)
        } else {
            StartOverButton(startOver)
        }
    }
}

@Composable
private fun StartOverButton(startOver: PlanningStartOverState) {
    if (startOver.canStart) {
        ConfirmedDestructiveButton(
            label = stringResource(Res.string.recovery_key_start_over),
            confirmation =
                DestructiveConfirmation(
                    title = stringResource(Res.string.recovery_key_start_over),
                    message = stringResource(Res.string.recovery_key_start_over_warning),
                    confirmLabel = stringResource(Res.string.recovery_key_start_over_confirm),
                    dismissLabel = stringResource(Res.string.setup_cancel),
                ),
            modifier = Modifier.fillMaxWidth(),
            enabled = !startOver.running,
            onConfirm = startOver::start,
        )
    }
    val problem =
        when (startOver.outcome) {
            PlanningStartOver.CHANGED_ELSEWHERE -> Res.string.recovery_key_start_over_changed
            PlanningStartOver.NEEDS_SERVER -> Res.string.recovery_key_start_over_needs_server
            PlanningStartOver.UPDATE_SERVER -> Res.string.recovery_key_start_over_update_server
            PlanningStartOver.FAILED -> Res.string.recovery_key_start_over_failed
            else -> null
        }
    AnimatedReveal(problem != null) {
        problem?.let { InlineMessage(stringResource(it), InlineMessageKind.WARNING) }
    }
}

/**
 * Asks once per key to save the recovery key after planning details first sync for a budget without Actual encryption, since
 * planning sync is on by default and most people never turn it on themselves. Encrypted budgets don't need it.
 */
@Composable
internal fun FirstSyncRecoveryKeyPrompt(
    state: AppState,
    mobileSession: TandemMobileSession,
) {
    val budgetId = state.selectedBudgetId
    val keyring = mobileSession.planning.keyring
    val synced = mobileSession.planning.keyStatus.lastSynced == budgetId
    val eligible = synced && !state.selectedBudgetEncrypted && budgetId.isNotEmpty() && !isDemoBudgetId(budgetId)
    var recoveryKey by remember(budgetId) { mutableStateOf<String?>(null) }
    var showing by remember(budgetId) { mutableStateOf(false) }
    LaunchedEffect(budgetId, eligible, mobileSession.planning.keyStatus.syncs) {
        if (eligible && !keyring.recoveryKeySaved(budgetId) && keyring.takeRecoveryKeyPrompt(budgetId)) {
            recoveryKey = formatRecoveryKey(keyring.recoveryKey(budgetId))
            showing = true
        }
    }
    SaveRecoveryKeySheet(
        showing,
        recoveryKey.orEmpty(),
        onSaved = {
            keyring.markRecoveryKeySaved(budgetId)
            showing = false
        },
        onDismiss = { showing = false },
    )
}
