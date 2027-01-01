@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.onboarding

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import app.tandemforactual.api.client.forgetUnreadableCopyNotice
import app.tandemforactual.api.client.loadUnreadableCopyNotices
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.design.buttons.ActionButtonRow
import app.tandemforactual.ui.design.buttons.TandemActionButton
import app.tandemforactual.ui.design.buttons.TandemActionButtonTone
import app.tandemforactual.ui.design.buttons.TandemModalHeader
import app.tandemforactual.ui.design.feedback.BodyText
import app.tandemforactual.ui.design.sheets.SheetCard
import app.tandemforactual.ui.design.sheets.TandemChoiceDialog
import app.tandemforactual.ui.design.sheets.openLayerCount
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.common_close
import app.tandemforactual.ui.generated.resources.local_data_this_budget
import app.tandemforactual.ui.generated.resources.unreadable_copy_message
import app.tandemforactual.ui.generated.resources.unreadable_copy_title
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

/** Says once that a copy which couldn't be read was set aside, when [quietScreen] shows nothing to interrupt. */
@Composable
internal fun UnreadableCopyDialog(
    mobileSession: TandemMobileSession,
    quietScreen: Boolean,
) {
    val apiClient = mobileSession.apiClient
    LaunchedEffect(apiClient) { apiClient.loadUnreadableCopyNotices() }
    val waiting by apiClient.unreadableCopyNotices.collectAsState()
    val budgetId = waiting.firstOrNull() ?: return
    var shown by remember(budgetId) { mutableStateOf(false) }
    val ready = quietScreen && openLayerCount == 0
    LaunchedEffect(budgetId, ready) { if (ready) shown = true }
    if (!shown) return
    val scope = rememberCoroutineScope()
    val told: () -> Unit = { scope.launch { apiClient.forgetUnreadableCopyNotice(budgetId) } }
    val name = mobileSession.budgets.firstOrNull { it.budgetId == budgetId }?.name
    val title = stringResource(Res.string.unreadable_copy_title)
    TandemChoiceDialog(visible = true, onDismissRequest = told) {
        SheetCard(
            spacing = TandemSpacing.small,
            header = { TandemModalHeader(title = title, onClose = told) },
            actions = {
                ActionButtonRow {
                    TandemActionButton(stringResource(Res.string.common_close), TandemActionButtonTone.PRIMARY, onClick = told)
                }
            },
        ) {
            BodyText(
                stringResource(Res.string.unreadable_copy_message, name ?: stringResource(Res.string.local_data_this_budget)),
            )
        }
    }
}
