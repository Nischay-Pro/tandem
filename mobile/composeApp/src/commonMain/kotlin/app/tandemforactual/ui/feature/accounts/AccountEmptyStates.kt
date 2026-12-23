@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.accounts

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import app.tandemforactual.ui.design.buttons.TandemActionButton
import app.tandemforactual.ui.design.buttons.TandemActionButtonTone
import app.tandemforactual.ui.design.cards.SurfaceCard
import app.tandemforactual.ui.design.feedback.EmptyState
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.account_activity_empty_add
import app.tandemforactual.ui.generated.resources.account_activity_empty_import
import app.tandemforactual.ui.generated.resources.account_activity_empty_message
import app.tandemforactual.ui.generated.resources.account_activity_empty_title
import app.tandemforactual.ui.generated.resources.accounts_empty_add
import app.tandemforactual.ui.generated.resources.accounts_empty_message
import app.tandemforactual.ui.generated.resources.accounts_empty_sync
import app.tandemforactual.ui.generated.resources.accounts_empty_title
import com.composables.icons.lucide.Landmark
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.ReceiptText
import org.jetbrains.compose.resources.stringResource

/** An account with no transactions yet, offering to add one or import a statement when the account allows it. */
@Composable
internal fun AccountActivityEmptyState(
    onAddTransaction: (() -> Unit)?,
    onImportStatement: (() -> Unit)?,
) {
    SurfaceCard {
        EmptyState(
            stringResource(Res.string.account_activity_empty_title),
            stringResource(Res.string.account_activity_empty_message),
            Modifier.fillMaxWidth().padding(TandemSpacing.large),
            icon = Lucide.ReceiptText,
            centered = true,
            action =
                emptyStateActions(
                    EmptyStateAction(stringResource(Res.string.account_activity_empty_add), onAddTransaction),
                    EmptyStateAction(stringResource(Res.string.account_activity_empty_import), onImportStatement),
                ),
        )
    }
}

/** A synced budget with no accounts, offering to sync again or add one. */
@Composable
internal fun AccountsEmptyState(
    onSyncNow: (() -> Unit)?,
    onAddAccount: (() -> Unit)?,
) {
    SurfaceCard {
        EmptyState(
            stringResource(Res.string.accounts_empty_title),
            stringResource(Res.string.accounts_empty_message),
            Modifier.fillMaxWidth().padding(TandemSpacing.large),
            icon = Lucide.Landmark,
            centered = true,
            action =
                emptyStateActions(
                    EmptyStateAction(stringResource(Res.string.accounts_empty_sync), onSyncNow),
                    EmptyStateAction(stringResource(Res.string.accounts_empty_add), onAddAccount),
                ),
        )
    }
}

private class EmptyStateAction(
    val label: String,
    val onClick: (() -> Unit)?,
)

/** The available next steps, the first filled and the second outlined, wrapping when they don't fit side by side. */
@OptIn(ExperimentalLayoutApi::class)
private fun emptyStateActions(
    primary: EmptyStateAction,
    secondary: EmptyStateAction,
): (@Composable () -> Unit)? {
    val primaryClick = primary.onClick
    val secondaryClick = secondary.onClick
    if (primaryClick == null && secondaryClick == null) return null
    return {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(TandemSpacing.small, Alignment.CenterHorizontally),
            verticalArrangement = Arrangement.spacedBy(TandemSpacing.small),
        ) {
            primaryClick?.let { TandemActionButton(primary.label, TandemActionButtonTone.PRIMARY, Modifier.fillMaxWidth(), onClick = it) }
            secondaryClick?.let {
                if (primaryClick ==
                    null
                ) {
                    TandemActionButton(secondary.label, TandemActionButtonTone.PRIMARY, Modifier.fillMaxWidth(), onClick = it)
                } else {
                    TandemActionButton(secondary.label, TandemActionButtonTone.NEUTRAL, Modifier.fillMaxWidth(), onClick = it)
                }
            }
        }
    }
}
