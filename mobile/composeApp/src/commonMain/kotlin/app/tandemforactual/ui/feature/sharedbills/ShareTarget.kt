package app.tandemforactual.ui.feature.sharedbills

import app.tandemforactual.data.store.BudgetDisplaySettings
import app.tandemforactual.ui.core.state.AppState

/** The budget a share is written to, as it was at the tap. */
internal class ShareTarget(
    val budgetId: String,
    val password: String?,
    val settings: BudgetDisplaySettings?,
)

internal fun AppState.shareTarget(): ShareTarget =
    ShareTarget(selectedBudgetId, encryptedPassword.takeIf { it.isNotBlank() }, budgetDisplaySettings)
