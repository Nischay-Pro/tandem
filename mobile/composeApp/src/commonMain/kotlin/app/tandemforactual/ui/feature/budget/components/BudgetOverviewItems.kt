@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.budget.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import app.tandemforactual.data.store.isDemoBudgetId
import app.tandemforactual.ui.core.format.resolve
import app.tandemforactual.ui.core.session.BudgetReorderStatus
import app.tandemforactual.ui.core.session.ServerUpdateNotice
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.budget.retryQueuedBudgetReorders
import app.tandemforactual.ui.core.session.newerActual
import app.tandemforactual.ui.core.session.serverUpdateNotices
import app.tandemforactual.ui.core.session.syncComplete
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.LiveBudgetMonthSummary
import app.tandemforactual.ui.core.ui.NewerActualNotice
import app.tandemforactual.ui.core.ui.undismissed
import app.tandemforactual.ui.design.buttons.TandemActionButton
import app.tandemforactual.ui.design.buttons.TandemActionButtonTone
import app.tandemforactual.ui.design.cards.SurfaceCard
import app.tandemforactual.ui.design.feedback.AnimatedReveal
import app.tandemforactual.ui.design.feedback.EmptyState
import app.tandemforactual.ui.design.feedback.InlineMessage
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.design.rows.SkeletonRows
import app.tandemforactual.ui.design.templates.AttentionBanner
import app.tandemforactual.ui.design.templates.Heading
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.feature.budget.budgetPendingChangeBannerItems
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.budget_actual_update_details
import app.tandemforactual.ui.generated.resources.budget_copy_last_month
import app.tandemforactual.ui.generated.resources.budget_loading_month
import app.tandemforactual.ui.generated.resources.budget_no_plan
import app.tandemforactual.ui.generated.resources.budget_no_plan_detail
import app.tandemforactual.ui.generated.resources.budget_overview
import app.tandemforactual.ui.generated.resources.budget_plan_templates
import app.tandemforactual.ui.generated.resources.budget_sign_in
import app.tandemforactual.ui.generated.resources.budget_sign_in_to_sync
import app.tandemforactual.ui.generated.resources.budget_sign_in_to_sync_detail
import app.tandemforactual.ui.generated.resources.budget_try_again
import app.tandemforactual.ui.generated.resources.shell_sample_caption
import app.tandemforactual.ui.generated.resources.sync_center_actual_ending_detail
import app.tandemforactual.ui.generated.resources.sync_center_actual_ending_title
import app.tandemforactual.ui.generated.resources.sync_center_actual_outdated_detail
import app.tandemforactual.ui.generated.resources.sync_center_actual_outdated_title
import com.composables.icons.lucide.Copy
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.NotepadText
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/** Alerts, overview heading, hints and month actions at the top of the budget list. */
internal fun LazyListScope.budgetOverviewItems(
    state: AppState,
    navigation: AppNavigation,
    mobileSession: TandemMobileSession,
    isLiveBudget: Boolean,
    liveBudgetMonth: LiveBudgetMonthSummary?,
    groupReorderStatus: BudgetReorderStatus,
    onCopyLastMonth: () -> Unit,
    onPlanTemplates: () -> Unit,
) {
    if (isLiveBudget) {
        if (isDemoBudgetId(state.selectedBudgetId)) {
            item(key = "budget-sample-note") {
                InlineMessage(stringResource(Res.string.shell_sample_caption), InlineMessageKind.INFO)
            }
        } else if (!mobileSession.isAuthenticated) {
            item(key = "budget-reauthentication-alert") {
                AnimatedReveal(visible = true) {
                    AttentionBanner(
                        stringResource(Res.string.budget_sign_in_to_sync),
                        stringResource(Res.string.budget_sign_in_to_sync_detail),
                        stringResource(Res.string.budget_sign_in),
                    ) {
                        navigation.open(AppRoute.SIGN_IN)
                    }
                }
            }
        }
        actualSupportBannerItems(mobileSession, navigation)
        state.undismissed(newerActual(mobileSession.serverVersions))?.let { newer ->
            item(key = "budget-actual-newer") { NewerActualNotice(newer, state) }
        }
        budgetPendingChangeBannerItems(state, navigation, mobileSession.pendingWrites)
    }
    item(key = "budget-overview-title") {
        Heading(stringResource(Res.string.budget_overview))
    }
    if (mobileSession.syncComplete(state.selectedBudgetId) && !state.hasDismissedBudgetHint) {
        item(key = "budget-getting-started-hint") {
            GettingStartedCard { state.hasDismissedBudgetHint = true }
        }
    }
    if (isLiveBudget) {
        groupReorderStatus.message?.let { message ->
            item(key = "budget-group-reorder-message") {
                InlineMessage(
                    message.resolve(),
                    if (groupReorderStatus.warning) InlineMessageKind.WARNING else InlineMessageKind.ERROR,
                    actionLabel = stringResource(Res.string.budget_try_again).takeIf { groupReorderStatus.pendingCount > 0 },
                    onAction =
                        {
                            mobileSession.budgetQueue.retryQueuedBudgetReorders(
                                state.selectedBudgetId,
                                state.encryptedPassword.takeIf(String::isNotBlank),
                            )
                        }.takeIf { groupReorderStatus.pendingCount > 0 },
                )
            }
        }
    }
    if (isLiveBudget && liveBudgetMonth != null) {
        item(key = "budget-copy-last-month") {
            BudgetMonthActionsCard(state, mobileSession, onCopyLastMonth, onPlanTemplates)
        }
    }
}

@Composable
private fun BudgetMonthActionsCard(
    state: AppState,
    mobileSession: TandemMobileSession,
    onCopyLastMonth: () -> Unit,
    onPlanTemplates: () -> Unit,
) {
    SurfaceCard {
        Column(Modifier.fillMaxWidth().padding(TandemSpacing.small)) {
            TandemActionButton(
                stringResource(Res.string.budget_copy_last_month),
                TandemActionButtonTone.NEUTRAL,
                modifier = Modifier.fillMaxWidth(),
                icon = Lucide.Copy,
                enabled = !state.readOnlyMode && !mobileSession.isPerformingBudgetAction,
                onClick = {
                    mobileSession.feedback.clearBudgetActionMessage()
                    onCopyLastMonth()
                },
            )
            Spacer(Modifier.height(TandemSpacing.extraSmall))
            TandemActionButton(
                stringResource(Res.string.budget_plan_templates),
                TandemActionButtonTone.NEUTRAL,
                modifier = Modifier.fillMaxWidth(),
                icon = Lucide.NotepadText,
                enabled = !mobileSession.isPerformingBudgetAction,
                onClick = {
                    mobileSession.feedback.clearBudgetActionMessage()
                    onPlanTemplates()
                },
            )
        }
    }
}

/** Card shown when the selected month has no saved plan. */
@Composable
internal fun BudgetMonthEmptyCard() {
    SurfaceCard {
        EmptyState(
            stringResource(Res.string.budget_no_plan),
            stringResource(Res.string.budget_no_plan_detail),
            modifier = Modifier.fillMaxWidth().padding(TandemSpacing.large),
        )
    }
}

/** Card shown while the selected month's plan loads. */
@Composable
internal fun BudgetMonthLoadingCard(selectedMonth: String) {
    val description = stringResource(Res.string.budget_loading_month, selectedMonth)
    SurfaceCard(Modifier.clearAndSetSemantics { contentDescription = description }) {
        SkeletonRows(count = 3)
    }
}

private class ActualSupportBanner(
    val title: StringResource,
    val detail: StringResource,
    val version: String,
    val target: String,
)

/** A warning while Tandem no longer supports the server's Actual release, or is about to stop. */
private fun LazyListScope.actualSupportBannerItems(
    mobileSession: TandemMobileSession,
    navigation: AppNavigation,
) {
    val banner =
        serverUpdateNotices(mobileSession.serverVersions, null).firstNotNullOfOrNull { notice ->
            when (notice) {
                is ServerUpdateNotice.Actual -> {
                    ActualSupportBanner(
                        Res.string.sync_center_actual_outdated_title,
                        Res.string.sync_center_actual_outdated_detail,
                        notice.version,
                        notice.minimum,
                    )
                }

                is ServerUpdateNotice.ActualEndingSoon -> {
                    ActualSupportBanner(
                        Res.string.sync_center_actual_ending_title,
                        Res.string.sync_center_actual_ending_detail,
                        notice.version,
                        notice.next,
                    )
                }

                is ServerUpdateNotice.Gateway -> {
                    null
                }
            }
        } ?: return
    item(key = "budget-actual-support") {
        AnimatedReveal(visible = true) {
            AttentionBanner(
                stringResource(banner.title, banner.version),
                stringResource(banner.detail, banner.target),
                stringResource(Res.string.budget_actual_update_details),
            ) {
                navigation.open(AppRoute.SYNC_CENTER)
            }
        }
    }
}
