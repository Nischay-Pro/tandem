@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.onboarding

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.rememberCoroutineScope
import app.tandemforactual.ui.core.session.EarlierCopyQuestion
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.answerEarlierCopy
import app.tandemforactual.ui.core.session.keptEarlierCopies
import app.tandemforactual.ui.design.feedback.InlineMessage
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.design.sheets.DestructiveConfirmationDialog
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.earlier_copy_keep
import app.tandemforactual.ui.generated.resources.earlier_copy_kept
import app.tandemforactual.ui.generated.resources.earlier_copy_message
import app.tandemforactual.ui.generated.resources.earlier_copy_title
import app.tandemforactual.ui.generated.resources.local_data_remove_confirm
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

/** Asks whether to remove or keep the unencrypted copy left from before the budget was encrypted. */
@Composable
internal fun EarlierCopyDialog(mobileSession: TandemMobileSession) {
    val question = mobileSession.earlierCopies.question ?: return
    val scope = rememberCoroutineScope()
    DestructiveConfirmationDialog(
        title = stringResource(Res.string.earlier_copy_title),
        message = stringResource(Res.string.earlier_copy_message, question.name),
        confirmLabel = stringResource(Res.string.local_data_remove_confirm),
        dismissLabel = stringResource(Res.string.earlier_copy_keep),
        preferDismiss = true,
        onDismissRequest = { scope.launch { mobileSession.answerEarlierCopy(question, remove = false) } },
        onConfirm = { scope.launch { mobileSession.answerEarlierCopy(question, remove = true) } },
    )
}

/** Kept copies, wherever the budgets on this device are listed, each with the way to remove it after all. */
@Composable
internal fun KeptCopyNotices(mobileSession: TandemMobileSession) {
    val kept by produceState(
        emptyList<EarlierCopyQuestion>(),
        mobileSession.budgetCatalogVersion,
        mobileSession.earlierCopies.question,
    ) { value = mobileSession.keptEarlierCopies() }
    kept.forEach { copy ->
        InlineMessage(
            stringResource(Res.string.earlier_copy_kept, copy.name),
            InlineMessageKind.WARNING,
            actionLabel = stringResource(Res.string.local_data_remove_confirm),
            onAction = { mobileSession.earlierCopies.question = copy },
        )
    }
}
