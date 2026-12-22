@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.design.sheets

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import app.tandemforactual.ui.design.buttons.TandemActionButton
import app.tandemforactual.ui.design.buttons.TandemActionButtonTone
import app.tandemforactual.ui.design.buttons.TandemModalHeader
import app.tandemforactual.ui.design.feedback.BodyText
import app.tandemforactual.ui.design.feedback.InlineMessage
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTypography

@Composable
internal fun DestructiveConfirmationDialog(
    title: String,
    message: String?,
    confirmLabel: String,
    dismissLabel: String,
    enabled: Boolean = true,
    dismissEnabled: Boolean = true,
    preferDismiss: Boolean = false,
    messageKind: InlineMessageKind? = null,
    messageActionLabel: String? = null,
    onMessageAction: (() -> Unit)? = null,
    content: @Composable (() -> Unit)? = null,
    onDismissRequest: () -> Unit,
    onConfirm: () -> Unit,
) {
    val dismiss: () -> Unit = { if (dismissEnabled) onDismissRequest() }
    TandemChoiceDialog(visible = true, onDismissRequest = dismiss) {
        SheetCard(
            spacing = TandemSpacing.small,
            header = {
                TandemModalHeader(
                    title = title,
                    titleSize = TandemTypography.cardTitle,
                    enabled = dismissEnabled,
                    onClose = dismiss,
                )
            },
            actions = {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(TandemSpacing.small),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TandemActionButton(
                        dismissLabel,
                        if (preferDismiss) TandemActionButtonTone.PRIMARY else TandemActionButtonTone.NEUTRAL,
                        Modifier.weight(1f),
                        enabled = dismissEnabled,
                        onClick = dismiss,
                    )
                    TandemActionButton(
                        confirmLabel,
                        TandemActionButtonTone.DESTRUCTIVE,
                        Modifier.weight(1f),
                        enabled = enabled,
                        onClick = onConfirm,
                    )
                }
            },
        ) {
            when {
                message == null -> Unit
                messageKind == null -> BodyText(message)
                else -> InlineMessage(message, messageKind, actionLabel = messageActionLabel, onAction = onMessageAction)
            }
            content?.invoke()
        }
    }
}

/** What a destructive button asks before it runs. */
internal data class DestructiveConfirmation(
    val title: String,
    val message: String,
    val confirmLabel: String,
    val dismissLabel: String,
)

/** A destructive button that runs [onConfirm] only after [confirmation] is accepted. */
@Composable
internal fun ConfirmedDestructiveButton(
    label: String,
    confirmation: DestructiveConfirmation,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    onConfirm: () -> Unit,
) {
    var asking by remember { mutableStateOf(false) }
    TandemActionButton(label, TandemActionButtonTone.DESTRUCTIVE, modifier, icon = icon, enabled = enabled) { asking = true }
    if (asking) {
        DestructiveConfirmationDialog(
            confirmation.title,
            confirmation.message,
            confirmation.confirmLabel,
            confirmation.dismissLabel,
            enabled = enabled,
            onDismissRequest = { asking = false },
        ) {
            if (asking) {
                asking = false
                onConfirm()
            }
        }
    }
}
