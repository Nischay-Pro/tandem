@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.onboarding

import androidx.compose.runtime.Composable
import app.tandemforactual.data.store.isDemoBudgetId
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.design.feedback.InlineMessage
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.setup_sample_removed_on_connect
import org.jetbrains.compose.resources.stringResource

/**
 * Whether the questions about connections to other services still have to be asked: the budget is the person's own and
 * setup neither finished nor asked them once. Someone who has used the app is asked once, then never again.
 */
internal fun setupUnfinished(state: AppState): Boolean =
    connectionsPending(hasOwnBudget(state), state.hasCompletedSyncOnboarding, state.connectionsAsked)

internal fun connectionsPending(
    ownBudget: Boolean,
    setupCompleted: Boolean,
    connectionsAsked: Boolean,
): Boolean = ownBudget && !setupCompleted && !connectionsAsked

/** Says, while a sample is open, that connecting to a server removes it. */
@Composable
internal fun SampleRemovalNote(state: AppState) {
    if (isDemoBudgetId(state.selectedBudgetId)) {
        InlineMessage(stringResource(Res.string.setup_sample_removed_on_connect), InlineMessageKind.INFO)
    }
}
