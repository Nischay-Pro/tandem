@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.accounts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.budget.renameBudgetAccount
import app.tandemforactual.ui.core.session.budgetActionFeedbackMessage
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.LiveAccountSummary
import app.tandemforactual.ui.design.buttons.TandemActionButton
import app.tandemforactual.ui.design.buttons.TandemActionButtonTone
import app.tandemforactual.ui.design.buttons.TandemModalHeader
import app.tandemforactual.ui.design.sheets.SheetCard
import app.tandemforactual.ui.design.sheets.TandemTaskSheet
import app.tandemforactual.ui.design.templates.TextFieldCard
import app.tandemforactual.ui.design.templates.TextFieldOptions
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.accounts_cancel
import app.tandemforactual.ui.generated.resources.accounts_name
import app.tandemforactual.ui.generated.resources.accounts_name_rename_placeholder
import app.tandemforactual.ui.generated.resources.accounts_rename
import app.tandemforactual.ui.generated.resources.accounts_rename_save
import app.tandemforactual.ui.generated.resources.accounts_saving
import com.composables.icons.lucide.Check
import com.composables.icons.lucide.Lucide
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

/** Task sheet for renaming the selected account. */
@Composable
internal fun RenameAccountSheet(
    visible: Boolean,
    account: LiveAccountSummary?,
    value: String,
    onValueChange: (String) -> Unit,
    onClose: () -> Unit,
    state: AppState,
    mobileSession: TandemMobileSession,
) {
    val scope = rememberCoroutineScope()
    TandemTaskSheet(
        visible = visible,
        onDismissRequest = { if (!mobileSession.isPerformingBudgetAction) onClose() },
        onDismissed = {},
    ) {
        if (account != null) {
            SheetCard(
                header = {
                    TandemModalHeader(
                        title = stringResource(Res.string.accounts_rename),
                        onClose = onClose,
                        enabled = !mobileSession.isPerformingBudgetAction,
                    )
                },
                actions = {
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(TandemSpacing.small),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        TandemActionButton(
                            stringResource(Res.string.accounts_cancel),
                            TandemActionButtonTone.NEUTRAL,
                            Modifier.weight(1f),
                            enabled = !mobileSession.isPerformingBudgetAction,
                            onClick = onClose,
                        )
                        TandemActionButton(
                            stringResource(
                                if (mobileSession.isPerformingBudgetAction) Res.string.accounts_saving else Res.string.accounts_rename_save,
                            ),
                            TandemActionButtonTone.PRIMARY,
                            Modifier.weight(1f),
                            icon = Lucide.Check,
                            enabled = value.isNotBlank() && !mobileSession.isPerformingBudgetAction,
                            loading = mobileSession.isPerformingBudgetAction,
                        ) {
                            scope.launch { if (renameAccount(state, mobileSession, account, value)) onClose() }
                        }
                    }
                },
            ) {
                val placeholder = stringResource(Res.string.accounts_name_rename_placeholder)
                TextFieldCard(
                    stringResource(Res.string.accounts_name),
                    value,
                    onValueChange,
                    TextFieldOptions(placeholder = placeholder, autoFocus = true),
                )
                budgetActionFeedbackMessage(mobileSession)
            }
        }
    }
}

private suspend fun renameAccount(
    state: AppState,
    mobileSession: TandemMobileSession,
    account: LiveAccountSummary,
    name: String,
): Boolean =
    mobileSession.budgetEdits.renameBudgetAccount(
        state.selectedBudgetId,
        account.id,
        name,
        state.encryptedPassword.takeIf { it.isNotBlank() },
    )
