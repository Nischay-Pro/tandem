package app.tandemforactual.ui.core.state

/** Puts the shown transaction back under a closing new-transaction form that was opened over its details, such as Add again. */
internal fun restoreTransactionDetailUnderForm(state: AppState) {
    if (state.selectedTransactionIsLive && state.selectedTransactionRecordId.isNotBlank()) {
        restoreTransactionFormBaseline(state, AppRoute.EDIT_TRANSACTION)
    }
}
