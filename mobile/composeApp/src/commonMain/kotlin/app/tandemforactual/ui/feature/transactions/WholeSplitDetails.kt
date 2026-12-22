@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.transactions

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import app.tandemforactual.ui.core.format.formatAmount
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.LoadedSplit
import app.tandemforactual.ui.core.state.loadSplitForEdit
import app.tandemforactual.ui.core.state.recordName

/** Moves the details from one part of a split to the whole transaction, which is what Actual opens for a part. */
@Composable
internal fun WholeSplitEffect(
    state: AppState,
    mobileSession: TandemMobileSession,
    split: LoadedSplit?,
) {
    val parentId = split?.parent?.recordId ?: return
    LaunchedEffect(parentId, state.selectedTransactionRecordId) {
        if (parentId == state.selectedTransactionRecordId) return@LaunchedEffect
        val payee = mobileSession.payeeRecords.firstOrNull { it.recordId == split.parent.payeeId }?.recordName()
        loadSplitForEdit(state, split, payee.orEmpty()) { minor -> formatAmount(minor, state.budgetDisplaySettings) }
        state.transactionSplit = null
        state.selectedTransactionSplit = null
        state.selectedTransactionIsTransfer = false
    }
}
