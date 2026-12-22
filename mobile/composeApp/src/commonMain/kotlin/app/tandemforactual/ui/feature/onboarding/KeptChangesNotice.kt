@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.onboarding

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.budgetsKeepingChanges
import app.tandemforactual.ui.design.feedback.InlineMessage
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.setup_kept_changes_notice
import org.jetbrains.compose.resources.stringResource

/** Saved budgets the server no longer has that still hold edits, kept current while a budget list is on screen. */
@Composable
internal fun rememberBudgetsKeepingChanges(mobileSession: TandemMobileSession): Set<String> {
    val cachedBudgets by mobileSession.cachedBudgetsState.collectAsState()
    val kept by produceState(emptySet<String>(), mobileSession.budgets, mobileSession.budgetCatalogVersion, cachedBudgets) {
        value = mobileSession.budgetsKeepingChanges()
    }
    return kept
}

/** Says where edits went when their budget is no longer on the server. */
@Composable
internal fun KeptChangesNotice(budgetsKeepingChanges: Set<String>) {
    if (budgetsKeepingChanges.isNotEmpty()) {
        InlineMessage(stringResource(Res.string.setup_kept_changes_notice), InlineMessageKind.WARNING)
    }
}
