@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.app.shell

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.withFrameNanos
import app.tandemforactual.ui.core.session.showsBudget
import app.tandemforactual.ui.core.state.AppRoute

/** Once the screens have had their first frames after a restore, forms no screen took are dropped, so none opens by itself later. */
@Composable
internal fun DropUntakenRestoredForms(ctx: ShellContext) {
    val ready = !ctx.contentLocked && ctx.mobileSession.showsBudget(ctx.state.selectedBudgetId)
    LaunchedEffect(ready) {
        if (!ready) return@LaunchedEffect
        withFrameNanos { }
        withFrameNanos { }
        ctx.state.formSnapshots.dropUntaken()
        ctx.state.submissions.dropUntaken()
        if (ctx.route != AppRoute.BUDGET_RULES) ctx.state.ruleEditorRuleId = null
    }
}
