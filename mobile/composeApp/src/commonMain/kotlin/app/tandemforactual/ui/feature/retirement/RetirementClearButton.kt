@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.retirement

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.planning.clearRetirementSetup
import app.tandemforactual.ui.design.buttons.TandemActionButton
import app.tandemforactual.ui.design.buttons.TandemActionButtonTone
import app.tandemforactual.ui.design.sheets.DestructiveConfirmationDialog
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.retirement_clear_action
import app.tandemforactual.ui.generated.resources.retirement_clear_cancel
import app.tandemforactual.ui.generated.resources.retirement_clear_confirm
import app.tandemforactual.ui.generated.resources.retirement_clear_message
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Trash2
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

/** Removes the retirement setup after one confirmation; accounts and transactions stay. */
@Composable
internal fun ClearRetirementSetupButton(
    budgetId: String,
    mobileSession: TandemMobileSession,
) {
    var confirming by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    TandemActionButton(
        stringResource(Res.string.retirement_clear_action),
        TandemActionButtonTone.DESTRUCTIVE,
        Modifier.fillMaxWidth(),
        icon = Lucide.Trash2,
    ) { confirming = true }
    if (confirming) {
        DestructiveConfirmationDialog(
            title = stringResource(Res.string.retirement_clear_action),
            message = stringResource(Res.string.retirement_clear_message),
            confirmLabel = stringResource(Res.string.retirement_clear_confirm),
            dismissLabel = stringResource(Res.string.retirement_clear_cancel),
            onDismissRequest = { confirming = false },
            onConfirm = {
                confirming = false
                scope.launch { mobileSession.clearRetirementSetup(budgetId) }
            },
        )
    }
}
