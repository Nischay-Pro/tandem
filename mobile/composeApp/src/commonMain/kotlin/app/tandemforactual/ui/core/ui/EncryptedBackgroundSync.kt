@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.core.ui

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import app.tandemforactual.ui.core.automation.automationViaShortcuts
import app.tandemforactual.ui.core.security.LocalBackgroundBudgetKeyStore
import app.tandemforactual.ui.core.session.BackgroundBudgetKey
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.design.buttons.TandemActionButton
import app.tandemforactual.ui.design.buttons.TandemActionButtonTone
import app.tandemforactual.ui.design.buttons.TandemModalHeader
import app.tandemforactual.ui.design.feedback.BodyText
import app.tandemforactual.ui.design.feedback.FieldErrorMessage
import app.tandemforactual.ui.design.rows.DividerLine
import app.tandemforactual.ui.design.sheets.SheetCard
import app.tandemforactual.ui.design.sheets.TandemChoiceDialog
import app.tandemforactual.ui.design.templates.ToggleRow
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.budget_locked_allow
import app.tandemforactual.ui.generated.resources.budget_locked_clear_failed
import app.tandemforactual.ui.generated.resources.budget_locked_keep_off
import app.tandemforactual.ui.generated.resources.budget_locked_risk
import app.tandemforactual.ui.generated.resources.budget_locked_save_failed
import app.tandemforactual.ui.generated.resources.budget_locked_sync_unavailable
import app.tandemforactual.ui.generated.resources.budget_read_locked_keeps
import app.tandemforactual.ui.generated.resources.budget_read_locked_needs_unlock
import app.tandemforactual.ui.generated.resources.budget_read_locked_off
import app.tandemforactual.ui.generated.resources.budget_read_locked_on
import app.tandemforactual.ui.generated.resources.budget_read_locked_question
import app.tandemforactual.ui.generated.resources.budget_read_locked_title
import app.tandemforactual.ui.generated.resources.budget_sync_locked_keeps
import app.tandemforactual.ui.generated.resources.budget_sync_locked_needs_unlock
import app.tandemforactual.ui.generated.resources.budget_sync_locked_off
import app.tandemforactual.ui.generated.resources.budget_sync_locked_on
import app.tandemforactual.ui.generated.resources.budget_sync_locked_question
import app.tandemforactual.ui.generated.resources.budget_sync_locked_title
import app.tandemforactual.ui.generated.resources.budget_widget_amounts_detail
import app.tandemforactual.ui.generated.resources.budget_widget_amounts_title
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.ShieldAlert
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/**
 * Background sync for an encrypted budget: off means it syncs only while unlocked; on keeps its password in this device's
 * protected storage so scheduled syncs can open it. Widgets use that password only after their own opt-in, which
 * [widgetAmounts] shows under the switch.
 */
@Composable
internal fun EncryptedBackgroundSyncToggle(
    state: AppState,
    widgetAmounts: Boolean = true,
) {
    val store = LocalBackgroundBudgetKeyStore.current
    var allowed by remember(state.selectedBudgetId, store) {
        mutableStateOf(!BackgroundBudgetKey.missingFor(store, state.selectedBudgetId))
    }
    var confirming by remember { mutableStateOf(false) }
    var failure by remember(state.selectedBudgetId) { mutableStateOf<StringResource?>(null) }
    val unlocked = state.encryptedPassword.isNotBlank()
    val copy = if (automationViaShortcuts) READ_WHILE_LOCKED else SYNC_WHILE_LOCKED
    ToggleRow(
        stringResource(copy.title),
        stringResource(lockedAccessDetail(copy, store != null, allowed, unlocked)),
        allowed && state.backgroundSyncEnabled,
        enabled = store != null && (allowed || unlocked),
    ) { enable ->
        failure = null
        when {
            enable -> {
                confirming = true
            }

            runCatching { store?.clear() }.isSuccess -> {
                allowed = false
                state.backgroundSyncEnabled = false
                state.encryptedWidgetAmounts = false
            }

            else -> {
                failure = Res.string.budget_locked_clear_failed
            }
        }
    }
    FieldErrorMessage(failure?.let { stringResource(it) })
    if (widgetAmounts && allowed && state.backgroundSyncEnabled) {
        DividerLine()
        ToggleRow(
            stringResource(Res.string.budget_widget_amounts_title),
            stringResource(Res.string.budget_widget_amounts_detail),
            state.encryptedWidgetAmounts,
        ) { state.encryptedWidgetAmounts = it }
    }
    AllowLockedAccessDialog(confirming, copy, onDismiss = { confirming = false }) {
        val key = BackgroundBudgetKey.encode(state.selectedBudgetId, state.encryptedPassword)
        val saved = store != null && runCatching { store.write(key) }.isSuccess
        allowed = saved
        state.backgroundSyncEnabled = saved
        state.encryptedWidgetAmounts = false
        if (!saved) failure = Res.string.budget_locked_save_failed
        confirming = false
    }
}

private fun lockedAccessDetail(
    copy: LockedAccessCopy,
    storeAvailable: Boolean,
    allowed: Boolean,
    unlocked: Boolean,
): StringResource =
    when {
        !storeAvailable -> Res.string.budget_locked_sync_unavailable
        allowed -> copy.on
        !unlocked -> copy.needsUnlock
        else -> copy.off
    }

@Composable
private fun AllowLockedAccessDialog(
    visible: Boolean,
    copy: LockedAccessCopy,
    onDismiss: () -> Unit,
    onAllow: () -> Unit,
) {
    TandemChoiceDialog(visible = visible, onDismissRequest = onDismiss) {
        SheetCard(
            header = {
                TandemModalHeader(stringResource(copy.question), onClose = onDismiss, leadingIcon = Lucide.ShieldAlert)
            },
            actions = {
                TandemActionButton(
                    stringResource(Res.string.budget_locked_keep_off),
                    TandemActionButtonTone.PRIMARY,
                    Modifier.fillMaxWidth(),
                    onClick = onDismiss,
                )
                TandemActionButton(
                    stringResource(Res.string.budget_locked_allow),
                    TandemActionButtonTone.NEUTRAL,
                    Modifier.fillMaxWidth(),
                    onClick = onAllow,
                )
            },
        ) {
            BodyText(stringResource(copy.keeps))
            BodyText(stringResource(Res.string.budget_locked_risk))
        }
    }
}

private class LockedAccessCopy(
    val title: StringResource,
    val on: StringResource,
    val off: StringResource,
    val needsUnlock: StringResource,
    val question: StringResource,
    val keeps: StringResource,
)

private val SYNC_WHILE_LOCKED =
    LockedAccessCopy(
        title = Res.string.budget_sync_locked_title,
        on = Res.string.budget_sync_locked_on,
        off = Res.string.budget_sync_locked_off,
        needsUnlock = Res.string.budget_sync_locked_needs_unlock,
        question = Res.string.budget_sync_locked_question,
        keeps = Res.string.budget_sync_locked_keeps,
    )

private val READ_WHILE_LOCKED =
    LockedAccessCopy(
        title = Res.string.budget_read_locked_title,
        on = Res.string.budget_read_locked_on,
        off = Res.string.budget_read_locked_off,
        needsUnlock = Res.string.budget_read_locked_needs_unlock,
        question = Res.string.budget_read_locked_question,
        keeps = Res.string.budget_read_locked_keeps,
    )
