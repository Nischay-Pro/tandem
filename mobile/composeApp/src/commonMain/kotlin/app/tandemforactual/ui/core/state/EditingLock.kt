package app.tandemforactual.ui.core.state

import app.tandemforactual.data.store.readOnlyReason
import app.tandemforactual.ui.core.SELECTED_BUDGET_ID_KEY

/** Saved settings lock editing: the user's "Lock editing", or an Actual server Tandem no longer supports. */
internal fun editingLocked(preferences: Map<String, String?>): Boolean = readOnlyReason(preferences - SELECTED_BUDGET_ID_KEY) != null
