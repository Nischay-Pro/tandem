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

/** Whether the first budget's setup was left unfinished: the budget is the person's own and setup never reached its end. */
internal fun setupUnfinished(state: AppState): Boolean = !state.hasCompletedSyncOnboarding && hasOwnBudget(state)

/** Says, while a sample is open, that connecting to a server removes it. */
@Composable
internal fun SampleRemovalNote(state: AppState) {
    if (isDemoBudgetId(state.selectedBudgetId)) {
        InlineMessage(stringResource(Res.string.setup_sample_removed_on_connect), InlineMessageKind.INFO)
    }
}
