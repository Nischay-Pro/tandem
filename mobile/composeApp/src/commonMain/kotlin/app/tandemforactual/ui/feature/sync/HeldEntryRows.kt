@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.sync

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import app.tandemforactual.ui.core.automation.HeldEntry
import app.tandemforactual.ui.core.format.CalendarDate
import app.tandemforactual.ui.core.format.formatDate
import app.tandemforactual.ui.core.format.parseIsoDate
import app.tandemforactual.ui.core.format.resolve
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.discardHeldEntry
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.ui.maskedName
import app.tandemforactual.ui.core.ui.maskedNameOr
import app.tandemforactual.ui.core.ui.maskedWhen
import app.tandemforactual.ui.design.sheets.DestructiveConfirmationDialog
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.sync_held_discard
import app.tandemforactual.ui.generated.resources.sync_held_keep
import app.tandemforactual.ui.generated.resources.sync_held_retry
import app.tandemforactual.ui.generated.resources.sync_held_status
import app.tandemforactual.ui.generated.resources.sync_transaction_fallback
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

/** One row for each saved transaction that couldn't be added; tapping it offers to discard it. */
@Composable
internal fun HeldEntryRows(
    entries: List<HeldEntry>,
    afterOtherRows: Boolean,
    state: AppState,
    mobileSession: TandemMobileSession,
) {
    var chosen by remember { mutableStateOf<HeldEntry?>(null) }
    val scope = rememberCoroutineScope()
    entries.forEachIndexed { index, entry ->
        SyncChangeRow(
            title = maskedNameOr(entry.payee, stringResource(Res.string.sync_transaction_fallback)),
            summary = heldSummary(entry, state),
            status = stringResource(Res.string.sync_held_status),
            isRejected = true,
            attention = true,
            showDivider = afterOtherRows || index > 0,
            onClick = { chosen = entry },
        )
    }
    chosen?.let { entry ->
        DestructiveConfirmationDialog(
            maskedNameOr(entry.payee, stringResource(Res.string.sync_transaction_fallback)),
            heldSummary(entry, state),
            stringResource(Res.string.sync_held_discard),
            stringResource(Res.string.sync_held_keep),
            preferDismiss = true,
            onDismissRequest = { chosen = null },
        ) {
            chosen = null
            scope.launch { mobileSession.discardHeldEntry(state.selectedBudgetId, entry) }
        }
    }
}

@Composable
private fun heldSummary(
    entry: HeldEntry,
    state: AppState,
): String {
    val date = entry.date?.let(::parseIsoDate)?.let { (year, month, day) -> formatDate(CalendarDate(year, month, day)) }
    val account = entry.account?.let { maskedName(it) }
    val saved = listOfNotNull(entry.amount?.maskedWhen(state.privacyModeEnabled), date, account).joinToString(" · ")
    val retry = if (entry.retried) stringResource(Res.string.sync_held_retry) else null
    return listOfNotNull(saved.ifEmpty { null }, entry.reason.resolve(), retry).joinToString("\n")
}
