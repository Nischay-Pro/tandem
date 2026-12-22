package app.tandemforactual.ui.core.session.schedules

import app.tandemforactual.api.client.setBudgetUpcomingLength
import app.tandemforactual.data.actual.DEFAULT_UPCOMING_LENGTH
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.session_upcoming_length_save_failed

/** The open budget's upcoming length from Actual's synced preferences, or Actual's default until they load. */
internal val TandemMobileSession.upcomingLength: String
    get() = budgetDisplaySettings?.upcomingLength ?: DEFAULT_UPCOMING_LENGTH

/** Saves [length] to Actual as the budget's upcoming length, then syncs so every screen counts with it. */
internal suspend fun TandemMobileSession.setUpcomingLength(
    budgetId: String,
    length: String,
    encryptionPassword: String?,
): Boolean =
    feedback.performBudgetAction(budgetId, encryptionPassword, uiText(Res.string.session_upcoming_length_save_failed)) {
        apiClient.setBudgetUpcomingLength(budgetId, length, encryptionPassword)
    }
