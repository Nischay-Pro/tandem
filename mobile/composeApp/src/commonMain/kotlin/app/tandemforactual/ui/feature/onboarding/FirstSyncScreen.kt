@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.onboarding

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.Icon
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.tandemforactual.ui.core.format.formatInteger
import app.tandemforactual.ui.core.format.resolve
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.syncComplete
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.ui.ExternalConnectionsSection
import app.tandemforactual.ui.design.buttons.ActionButtonRow
import app.tandemforactual.ui.design.buttons.SetupPrimaryButton
import app.tandemforactual.ui.design.buttons.TandemActionButton
import app.tandemforactual.ui.design.buttons.TandemActionButtonTone
import app.tandemforactual.ui.design.feedback.AnimatedStatusText
import app.tandemforactual.ui.design.feedback.BodyText
import app.tandemforactual.ui.design.feedback.InlineMessage
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.design.templates.OnboardingLayout
import app.tandemforactual.ui.design.templates.SetupHeadline
import app.tandemforactual.ui.design.theme.TandemLogoLoader
import app.tandemforactual.ui.design.theme.TandemMotion
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemMotionSpec
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.design.theme.tandemReduceMotion
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.setup_cancel
import app.tandemforactual.ui.generated.resources.setup_complete_offline_copy_saved
import app.tandemforactual.ui.generated.resources.setup_continue
import app.tandemforactual.ui.generated.resources.setup_couldn_t_save_a_complete
import app.tandemforactual.ui.generated.resources.setup_downloading_a_local_copy_so
import app.tandemforactual.ui.generated.resources.setup_downloading_budget
import app.tandemforactual.ui.generated.resources.setup_first_sync_complete
import app.tandemforactual.ui.generated.resources.setup_first_sync_needs_attention
import app.tandemforactual.ui.generated.resources.setup_keep_tandem_open_for_the
import app.tandemforactual.ui.generated.resources.setup_making_it_yours
import app.tandemforactual.ui.generated.resources.setup_open_saved_copy
import app.tandemforactual.ui.generated.resources.setup_opening_your_budget
import app.tandemforactual.ui.generated.resources.setup_preparing_your_offline_copy
import app.tandemforactual.ui.generated.resources.setup_saving_transactions
import app.tandemforactual.ui.generated.resources.setup_transactions_saved
import app.tandemforactual.ui.generated.resources.setup_try_again
import app.tandemforactual.ui.generated.resources.setup_your_last_saved_copy_is
import com.composables.icons.lucide.Check
import com.composables.icons.lucide.CircleAlert
import com.composables.icons.lucide.Lucide
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun FirstSyncScreen(
    state: AppState,
    mobileSession: TandemMobileSession,
    navigation: AppNavigation,
    onRetrySync: () -> Unit,
) {
    OnboardingLayout(
        content = {
            val firstSetup = !state.hasCompletedSyncOnboarding
            SetupStepHeader(step = 4, navigation = navigation, showProgress = firstSetup)
            val title = if (firstSetup) Res.string.setup_making_it_yours else Res.string.setup_opening_your_budget
            SetupHeadline(stringResource(title), stringResource(Res.string.setup_downloading_a_local_copy_so))
            val syncComplete = mobileSession.syncComplete(state.selectedBudgetId)
            if (syncComplete && !firstSetup) KeepOpenedBudget(state)
            FirstSyncStatusBadge(syncComplete, mobileSession)
            FirstSyncStatusText(state, mobileSession, navigation)
            if (firstSetup) {
                ExternalConnectionsSection(state)
                if (!state.selectedBudgetEncrypted) SetupAutomationSection(state)
            }
        },
        actions = { FirstSyncActions(state, mobileSession, navigation, onRetrySync) },
    )
}

/** Once another budget has downloaded, Back no longer returns to the one that was open before it. */
@Composable
private fun KeepOpenedBudget(state: AppState) {
    LaunchedEffect(state.selectedBudgetId) { state.pendingBudgetSelectionOrigin = null }
}

/** A check, warning or spinner showing where the first sync is. */
@Composable
private fun ColumnScope.FirstSyncStatusBadge(
    syncComplete: Boolean,
    mobileSession: TandemMobileSession,
) {
    val palette = tandemPalette
    Box(
        Modifier
            .align(Alignment.CenterHorizontally)
            .size(136.dp)
            .clip(CircleShape)
            .background(palette.surface)
            .border(1.dp, palette.border, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        when {
            syncComplete -> {
                Icon(
                    Lucide.Check,
                    contentDescription = stringResource(Res.string.setup_first_sync_complete),
                    modifier = Modifier.size(42.dp),
                    tint = palette.positive,
                )
            }

            mobileSession.syncError != null && !mobileSession.isSyncing -> {
                Icon(
                    Lucide.CircleAlert,
                    contentDescription = stringResource(Res.string.setup_first_sync_needs_attention),
                    modifier = Modifier.size(42.dp),
                    tint = palette.warning,
                )
            }

            else -> {
                TandemLogoLoader(Modifier.size(64.dp))
            }
        }
    }
}

/** What the first sync is doing, and a way to open the saved copy when it fails. */
@Composable
private fun FirstSyncStatusText(
    state: AppState,
    mobileSession: TandemMobileSession,
    navigation: AppNavigation,
) {
    val palette = tandemPalette
    val syncComplete = mobileSession.syncComplete(state.selectedBudgetId)
    val syncMessage =
        when {
            mobileSession.isSyncing -> firstSyncStage(mobileSession.savingTransactionCount)
            syncComplete -> stringResource(Res.string.setup_complete_offline_copy_saved)
            mobileSession.syncError != null -> stringResource(Res.string.setup_couldn_t_save_a_complete)
            else -> stringResource(Res.string.setup_preparing_your_offline_copy)
        }
    val syncMessageColor by
        animateColorAsState(
            targetValue = if (mobileSession.syncError != null && !mobileSession.isSyncing) palette.warning else palette.muted,
            animationSpec = tandemMotionSpec(tandemReduceMotion, TandemMotion.COLOR_MILLIS),
            label = "first-sync-status-color",
        )
    AnimatedStatusText(
        syncMessage,
        syncMessageColor,
        fontSize = TandemTypography.compactBody,
        lineHeight = TandemTypography.bodyLineHeight,
        animateSizeChanges = true,
    )
    if (syncComplete) {
        BodyText(
            pluralStringResource(
                Res.plurals.setup_transactions_saved,
                mobileSession.syncedTransactionCount,
                mobileSession.syncedTransactionCount,
            ),
        )
    }
    if (mobileSession.syncError != null && !mobileSession.isSyncing) {
        InlineMessage(mobileSession.syncError?.resolve().orEmpty(), InlineMessageKind.ERROR)
        if (mobileSession.cachedSnapshotBudgetId == state.selectedBudgetId &&
            mobileSession.hasCachedSnapshot &&
            !state.selectedBudgetEncrypted
        ) {
            InlineMessage(stringResource(Res.string.setup_your_last_saved_copy_is), InlineMessageKind.INFO)
            TandemActionButton(
                stringResource(Res.string.setup_open_saved_copy),
                TandemActionButtonTone.NEUTRAL,
                Modifier.fillMaxWidth(),
            ) {
                state.pendingBudgetSelectionOrigin = null
                state.connectionsAsked = true
                selectLatestCachedMonth(state, mobileSession.budgetMonthIds, mobileSession.transactionRecords)
                navigation.selectTab(AppRoute.HOME)
            }
        }
    }
}

/** What a running first sync is doing: downloading, then saving what it downloaded. */
@Composable
private fun firstSyncStage(savingTransactions: Int?): String =
    when (savingTransactions) {
        null -> stringResource(Res.string.setup_downloading_budget)
        else -> pluralStringResource(Res.plurals.setup_saving_transactions, savingTransactions, formatInteger(savingTransactions))
    }

/** Continue once synced, retry or cancel on failure, or a note to keep the app open. */
@Composable
private fun FirstSyncActions(
    state: AppState,
    mobileSession: TandemMobileSession,
    navigation: AppNavigation,
    onRetrySync: () -> Unit,
) {
    val palette = tandemPalette
    when {
        mobileSession.syncComplete(state.selectedBudgetId) -> {
            FirstSyncCompletionAction(
                state = state,
                navigation = navigation,
                syncComplete = true,
                actionLabel = stringResource(Res.string.setup_continue),
                onComplete = {
                    selectLatestCachedMonth(state, mobileSession.budgetMonthIds, mobileSession.transactionRecords)
                },
            )
        }

        mobileSession.syncError != null && !mobileSession.isSyncing -> {
            ActionButtonRow {
                TandemActionButton(
                    stringResource(Res.string.setup_cancel),
                    TandemActionButtonTone.NEUTRAL,
                    Modifier.fillMaxWidth(),
                    onClick = navigation.back,
                )
                SetupPrimaryButton(
                    stringResource(Res.string.setup_try_again),
                    onClick = onRetrySync,
                )
            }
        }

        else -> {
            Text(
                stringResource(Res.string.setup_keep_tandem_open_for_the),
                modifier = Modifier.fillMaxWidth(),
                color = palette.muted,
                fontSize = TandemTypography.caption,
                textAlign = TextAlign.Center,
            )
        }
    }
}
