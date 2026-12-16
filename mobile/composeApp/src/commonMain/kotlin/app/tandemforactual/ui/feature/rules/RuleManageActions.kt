@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.rules

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.usage.UsageLinks
import app.tandemforactual.ui.core.usage.UsageState
import app.tandemforactual.ui.core.usage.UsageSubject
import app.tandemforactual.ui.core.usage.UsageSummary
import app.tandemforactual.ui.core.usage.UsageTarget
import app.tandemforactual.ui.core.usage.WhereUsedRow
import app.tandemforactual.ui.core.usage.WhereUsedSheet
import app.tandemforactual.ui.core.usage.isChecking
import app.tandemforactual.ui.design.buttons.TandemActionButton
import app.tandemforactual.ui.design.buttons.TandemActionButtonTone
import app.tandemforactual.ui.design.cards.SurfaceCard
import app.tandemforactual.ui.design.sheets.DestructiveConfirmationDialog
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.rules_delete
import app.tandemforactual.ui.generated.resources.rules_delete_rule
import app.tandemforactual.ui.generated.resources.rules_delete_rule_message
import app.tandemforactual.ui.generated.resources.rules_delete_rule_title
import app.tandemforactual.ui.generated.resources.rules_keep_rule
import app.tandemforactual.ui.generated.resources.rules_this_rule
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Trash2
import org.jetbrains.compose.resources.stringResource

/** The where-used row and, unless the rule belongs to a schedule, the delete button under a saved rule. */
@Composable
internal fun RuleManageActions(
    state: AppState,
    mobileSession: TandemMobileSession,
    ruleId: String,
    canDelete: Boolean,
    deletable: Boolean,
    onDelete: () -> Unit,
) {
    var showUsage by remember(ruleId) { mutableStateOf(false) }
    SurfaceCard { WhereUsedRow { showUsage = true } }
    if (deletable) {
        TandemActionButton(
            stringResource(Res.string.rules_delete_rule),
            TandemActionButtonTone.DESTRUCTIVE,
            Modifier.fillMaxWidth(),
            icon = Lucide.Trash2,
            enabled = canDelete,
            onClick = onDelete,
        )
    }
    WhereUsedSheet(
        visible = showUsage,
        mobileSession = mobileSession,
        target = UsageTarget(state.selectedBudgetId, UsageSubject.RULE, ruleId, stringResource(Res.string.rules_this_rule)),
        links = UsageLinks(),
        onDismiss = { showUsage = false },
    )
}

/** Confirms deleting the rule being edited. */
@Composable
internal fun DeleteRuleDialog(
    busy: Boolean,
    usage: UsageState,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    DestructiveConfirmationDialog(
        title = stringResource(Res.string.rules_delete_rule_title),
        message = stringResource(Res.string.rules_delete_rule_message),
        confirmLabel = stringResource(Res.string.rules_delete),
        dismissLabel = stringResource(Res.string.rules_keep_rule),
        enabled = !busy && !usage.isChecking,
        content = { UsageSummary(usage, UsageSubject.RULE) },
        dismissEnabled = !busy,
        onDismissRequest = onDismiss,
        onConfirm = onConfirm,
    )
}
