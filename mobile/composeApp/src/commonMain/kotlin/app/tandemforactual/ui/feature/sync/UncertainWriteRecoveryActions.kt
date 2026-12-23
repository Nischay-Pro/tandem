@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.sync

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import app.tandemforactual.ui.design.buttons.ActionButtonRow
import app.tandemforactual.ui.design.buttons.TandemActionButton
import app.tandemforactual.ui.design.buttons.TandemActionButtonTone
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.sync_check_again
import app.tandemforactual.ui.generated.resources.sync_remove_edit
import app.tandemforactual.ui.generated.resources.sync_try_again
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun UncertainWriteRecoveryActions(
    showCheckAgain: Boolean,
    showRetryAndRemove: Boolean,
    isSyncing: Boolean,
    readOnly: Boolean,
    onCheckAgain: () -> Unit,
    onRetry: () -> Unit,
    onRemove: () -> Unit,
) {
    when {
        showCheckAgain && showRetryAndRemove -> {
            Column(verticalArrangement = Arrangement.spacedBy(TandemSpacing.medium)) {
                TandemActionButton(
                    stringResource(Res.string.sync_check_again),
                    TandemActionButtonTone.NEUTRAL,
                    Modifier.fillMaxWidth(),
                    enabled = !isSyncing,
                    onClick = onCheckAgain,
                )
                ActionButtonRow {
                    TandemActionButton(
                        stringResource(Res.string.sync_try_again),
                        TandemActionButtonTone.PRIMARY,
                        Modifier.fillMaxWidth(),
                        enabled = !readOnly && !isSyncing,
                        onClick = onRetry,
                    )
                    TandemActionButton(
                        stringResource(Res.string.sync_remove_edit),
                        TandemActionButtonTone.NEUTRAL,
                        Modifier.fillMaxWidth(),
                        enabled = !readOnly && !isSyncing,
                        onClick = onRemove,
                    )
                }
            }
        }

        showCheckAgain -> {
            TandemActionButton(
                stringResource(Res.string.sync_check_again),
                TandemActionButtonTone.PRIMARY,
                Modifier.fillMaxWidth(),
                enabled = !isSyncing,
                loading = isSyncing,
                onClick = onCheckAgain,
            )
        }

        showRetryAndRemove -> {
            ActionButtonRow {
                TandemActionButton(
                    stringResource(Res.string.sync_try_again),
                    TandemActionButtonTone.PRIMARY,
                    Modifier.fillMaxWidth(),
                    enabled = !readOnly && !isSyncing,
                    onClick = onRetry,
                )
                TandemActionButton(
                    stringResource(Res.string.sync_remove_edit),
                    TandemActionButtonTone.NEUTRAL,
                    Modifier.fillMaxWidth(),
                    enabled = !readOnly && !isSyncing,
                    onClick = onRemove,
                )
            }
        }
    }
}
