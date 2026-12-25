package app.tandemforactual.ui.core.session.planning

import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.retirement_clear_done

/** Clears the retirement setup with the same undo notice as other planning changes; false when the budget refused. */
internal suspend fun TandemMobileSession.clearRetirementSetup(budgetId: String): Boolean =
    savePlanningWithUndo(budgetId, uiText(Res.string.retirement_clear_done)) { planning.clearRetirementSetup(budgetId) }
