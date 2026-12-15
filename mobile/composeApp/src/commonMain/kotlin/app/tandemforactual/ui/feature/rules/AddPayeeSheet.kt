@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.rules
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.budget.createBudgetPayee
import app.tandemforactual.ui.core.session.budgetActionFeedbackMessage
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.NamedItem
import app.tandemforactual.ui.core.state.nameClash
import app.tandemforactual.ui.design.buttons.TandemActionButton
import app.tandemforactual.ui.design.buttons.TandemActionButtonTone
import app.tandemforactual.ui.design.buttons.TandemModalHeader
import app.tandemforactual.ui.design.feedback.InlineMessage
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.design.sheets.SheetCard
import app.tandemforactual.ui.design.sheets.TandemTaskSheet
import app.tandemforactual.ui.design.sheets.rememberDiscardChangesGuard
import app.tandemforactual.ui.design.templates.TextFieldCard
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.accounts_cancel
import app.tandemforactual.ui.generated.resources.accounts_name
import app.tandemforactual.ui.generated.resources.rules_add_payee
import app.tandemforactual.ui.generated.resources.rules_adding
import app.tandemforactual.ui.generated.resources.rules_payee_name_taken
import app.tandemforactual.ui.generated.resources.tools_add_short
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Plus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

/** Task sheet for adding a new payee by name. */
@Composable
internal fun AddPayeeSheet(
    visible: Boolean,
    name: String,
    onNameChange: (String) -> Unit,
    onClose: () -> Unit,
    payees: List<Pair<String, String>>,
    state: AppState,
    mobileSession: TandemMobileSession,
    scope: CoroutineScope,
) {
    val busy = mobileSession.isPerformingBudgetAction
    val sameName = nameClash(name, payees.map { (id, payeeName) -> NamedItem(id, payeeName) })
    val requestDismiss = rememberDiscardChangesGuard(hasChanges = name.isNotBlank()) { onClose() }
    val guardedClose = { if (!busy) requestDismiss() }
    TandemTaskSheet(
        visible = visible,
        onDismissRequest = guardedClose,
        onDismissed = {},
    ) {
        SheetCard(
            maxWidth = 480.dp,
            header = {
                TandemModalHeader(
                    title = stringResource(Res.string.rules_add_payee),
                    enabled = !busy,
                    onClose = guardedClose,
                )
            },
            actions = {
                AddPayeeActions(
                    busy,
                    canAdd = !state.readOnlyMode && !busy && name.isNotBlank() && sameName == null,
                    onCancel = guardedClose,
                ) {
                    scope.launch {
                        val created =
                            mobileSession.budgetEdits.createBudgetPayee(
                                state.selectedBudgetId,
                                name.trim(),
                                state.encryptedPassword.takeIf { it.isNotBlank() },
                            )
                        if (created != null) {
                            onClose()
                            onNameChange("")
                        }
                    }
                }
            },
        ) {
            TextFieldCard(stringResource(Res.string.accounts_name), name, onNameChange)
            if (sameName != null) {
                InlineMessage(stringResource(Res.string.rules_payee_name_taken, sameName.name), InlineMessageKind.INFO)
            }
            budgetActionFeedbackMessage(mobileSession)
        }
    }
}

/** Cancel beside the add button, which shows progress while the payee is being added. */
@Composable
private fun AddPayeeActions(
    busy: Boolean,
    canAdd: Boolean,
    onCancel: () -> Unit,
    onAdd: () -> Unit,
) {
    Row(horizontalArrangement = Arrangement.spacedBy(TandemSpacing.medium), verticalAlignment = Alignment.CenterVertically) {
        TandemActionButton(
            stringResource(Res.string.accounts_cancel),
            TandemActionButtonTone.NEUTRAL,
            modifier = Modifier.weight(1f),
            enabled = !busy,
            onClick = onCancel,
        )
        TandemActionButton(
            stringResource(if (busy) Res.string.rules_adding else Res.string.tools_add_short),
            TandemActionButtonTone.PRIMARY,
            modifier = Modifier.weight(1f),
            icon = Lucide.Plus,
            enabled = canAdd,
            loading = busy,
            onClick = onAdd,
        )
    }
}
