@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.banking

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import app.tandemforactual.api.client.BankCredentialSource
import app.tandemforactual.data.actual.LinkedAccount
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.readSaved
import app.tandemforactual.ui.core.ui.ClosedWhenSubmitted
import app.tandemforactual.ui.core.ui.FormSnapshotEffect

internal const val BANK_CONNECTIONS_FORM = "bank-connections"

/** Which linked account a bank step is for, and whether the SimpleFIN sheet was open; never a token or a link. */
internal class RestoredBankStep(
    val managingId: String?,
    val unlinkingId: String?,
    val relinkId: String?,
    val simpleFinOpen: Boolean,
    val simpleFinCurrent: BankCredentialSource?,
) {
    companion object {
        fun decode(saved: List<Any?>): RestoredBankStep? =
            readSaved(saved) {
                val managing = nullableString()
                val unlinking = nullableString()
                val relink = nullableString()
                val open = bool()
                val current = nullableString()
                val source = BankCredentialSource.entries.firstOrNull { it.name == current }
                if (current != null && source == null) null else RestoredBankStep(managing, unlinking, relink, open, source)
            }
    }
}

private fun BankConnectionsState.snapshot(): List<Any?>? =
    if (listOf(managing, unlinking, relinkFor, simpleFinSetup).all { it == null }) {
        null
    } else {
        listOf(managing?.id, unlinking?.id, relinkFor?.id, simpleFinSetup != null, simpleFinSetup?.current?.name)
    }

@Composable
internal fun rememberBankConnectionsState(state: AppState): BankConnectionsState {
    val budgetId = state.selectedBudgetId
    return remember(budgetId) {
        BankConnectionsState().also { ui ->
            ui.restoredStep = state.formSnapshots.take(BANK_CONNECTIONS_FORM, budgetId)?.let(RestoredBankStep::decode)
        }
    }
}

/** Keeps the open bank step for the system to restore and, once the linked accounts load, opens a restored one. */
@Composable
internal fun BankConnectionsRestoreEffect(
    state: AppState,
    mobileSession: TandemMobileSession,
    ui: BankConnectionsState,
    actions: BankConnectionsActions,
    linked: List<LinkedAccount>,
) {
    FormSnapshotEffect(state, BANK_CONNECTIONS_FORM) { ui.snapshot() }
    ClosedWhenSubmitted(state, mobileSession, BANK_CONNECTIONS_FORM) { ui.restoredStep = null }
    val loaded = ui.linkedAccountsLoadState == BankDataLoadState.LOADED
    LaunchedEffect(loaded) {
        val step = ui.restoredStep
        if (!loaded || step == null) return@LaunchedEffect
        ui.restoredStep = null
        ui.managing = linked.firstOrNull { it.id == step.managingId }
        ui.unlinking = linked.firstOrNull { it.id == step.unlinkingId }
        ui.relinkFor = linked.firstOrNull { it.id == step.relinkId }
        if (step.simpleFinOpen) actions.simpleFin.openSimpleFinSetup(step.simpleFinCurrent)
    }
}
