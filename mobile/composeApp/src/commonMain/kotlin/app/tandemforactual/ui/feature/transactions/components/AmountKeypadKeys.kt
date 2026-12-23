package app.tandemforactual.ui.feature.transactions.components

import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.design.templates.AmountEntryState
import app.tandemforactual.ui.design.templates.AmountKeypadActions
import app.tandemforactual.ui.design.templates.keypadActions

/** The keypad's keys for a new or an edited transaction's amount. */
internal fun AmountEntryState.keypadActions(
    state: AppState,
    editing: Boolean,
    onDone: () -> Unit,
): AmountKeypadActions = keypadActions(state.amountTarget(editing), onDone)
