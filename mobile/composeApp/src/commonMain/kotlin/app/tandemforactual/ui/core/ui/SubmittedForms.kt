@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.core.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.form_submitted_check

/**
 * Runs [write] for the form [id], marking it as submitted while the write is on its way. The mark is saved with the app's
 * state, and goes away again once the write returns, whether it worked or failed.
 */
internal suspend fun AppState.submitting(
    id: String,
    write: suspend () -> Boolean,
): Boolean {
    submissions.mark(id)
    return try {
        write()
    } finally {
        submissions.clear(id)
    }
}

/**
 * Closes the form [id] with [close] when the system restored it as submitted, so a second tap can't repeat the change, and
 * asks the person to check whether it was saved.
 */
@Composable
internal fun ClosedWhenSubmitted(
    state: AppState,
    mobileSession: TandemMobileSession,
    id: String,
    close: () -> Unit,
) {
    LaunchedEffect(id) {
        if (state.submissions.consume(id)) {
            close()
            mobileSession.showCheckLastChange()
        }
    }
}

/** Asks the person to check whether the change that was on its way when the app ended was saved. */
internal fun TandemMobileSession.showCheckLastChange() {
    feedback.setBudgetActionMessage(uiText(Res.string.form_submitted_check), InlineMessageKind.INFO)
}
