@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.sync

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import app.tandemforactual.ui.core.CATEGORY_FIELD
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.MerchantIconMatcherPack
import app.tandemforactual.ui.core.state.TransactionItem
import app.tandemforactual.ui.core.state.recordName
import app.tandemforactual.ui.core.state.stringValue
import app.tandemforactual.ui.core.state.transactionConflicts
import app.tandemforactual.ui.core.ui.LocalMaskNames
import app.tandemforactual.ui.core.ui.maskedName
import app.tandemforactual.ui.design.buttons.TandemActionButton
import app.tandemforactual.ui.design.buttons.TandemActionButtonTone
import app.tandemforactual.ui.design.cards.SurfaceCard
import app.tandemforactual.ui.design.feedback.EmptyStateCard
import app.tandemforactual.ui.design.rows.ListRow
import app.tandemforactual.ui.design.rows.RowLeading
import app.tandemforactual.ui.design.templates.PageColumn
import app.tandemforactual.ui.design.templates.PageLazyColumn
import app.tandemforactual.ui.design.templates.tandemListItemModifier
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.design.theme.tandemReduceMotion
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.sync_choose_budget_action
import app.tandemforactual.ui.generated.resources.sync_choose_budget_title
import app.tandemforactual.ui.generated.resources.sync_conflict_all_match
import app.tandemforactual.ui.generated.resources.sync_conflict_choose_budget_detail
import app.tandemforactual.ui.generated.resources.sync_conflict_items_changed
import app.tandemforactual.ui.generated.resources.sync_conflict_needs_review_title
import app.tandemforactual.ui.generated.resources.sync_conflict_none_discarded
import app.tandemforactual.ui.generated.resources.sync_conflict_nothing_to_review
import app.tandemforactual.ui.generated.resources.sync_conflict_review_first
import app.tandemforactual.ui.generated.resources.sync_conflict_until_choose
import app.tandemforactual.ui.generated.resources.sync_eyebrow
import app.tandemforactual.ui.generated.resources.sync_to_review_count
import app.tandemforactual.ui.generated.resources.sync_transaction_fallback
import app.tandemforactual.ui.generated.resources.sync_value_uncategorized
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Receipt
import com.composables.icons.lucide.TriangleAlert
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun ConflictInboxScreen(
    state: AppState,
    mobileSession: TandemMobileSession,
    navigation: AppNavigation,
    liveTransactions: List<TransactionItem>,
    merchantIconMatcher: MerchantIconMatcherPack?,
) {
    val isLiveBudget = state.selectedBudgetId.isNotBlank()
    if (!isLiveBudget) {
        PageColumn {
            EmptyStateCard(
                stringResource(Res.string.sync_choose_budget_title),
                stringResource(Res.string.sync_conflict_choose_budget_detail),
                actionLabel = stringResource(Res.string.sync_choose_budget_action),
                onAction = { navigation.open(AppRoute.BUDGET_CHOOSER) },
            )
        }
        return
    }
    val conflicts = conflictInboxItems(state, mobileSession, liveTransactions)
    PageLazyColumn {
        item(key = "conflicts-heading") {
            ConflictInboxHeading(conflicts.size)
        }
        items(conflicts, key = { "conflict:${it.id}" }) { conflict ->
            SurfaceCard(modifier = tandemListItemModifier(tandemReduceMotion)) {
                ConflictInboxRow(conflict, conflict.merchantIcon ?: merchantIconMatcher?.iconFor(conflict.title)) {
                    mobileSession.clearTransactionWriteMessage()
                    state.selectedConflictOperationId = conflict.id
                    navigation.open(AppRoute.CONFLICT_REVIEW)
                }
            }
        }
        if (conflicts.isNotEmpty()) {
            item(key = "conflicts-footer") {
                Column(verticalArrangement = Arrangement.spacedBy(TandemSpacing.large)) {
                    ConflictNote(
                        icon = Lucide.TriangleAlert,
                        title = stringResource(Res.string.sync_conflict_none_discarded),
                        detail = stringResource(Res.string.sync_conflict_until_choose),
                    )
                    TandemActionButton(
                        stringResource(Res.string.sync_conflict_review_first),
                        TandemActionButtonTone.PRIMARY,
                        Modifier.fillMaxWidth(),
                    ) {
                        mobileSession.clearTransactionWriteMessage()
                        state.selectedConflictOperationId = conflicts.first().id
                        navigation.open(AppRoute.CONFLICT_REVIEW)
                    }
                }
            }
        }
    }
}

@Composable
private fun conflictInboxItems(
    state: AppState,
    mobileSession: TandemMobileSession,
    liveTransactions: List<TransactionItem>,
): List<ConflictInboxItemUi> =
    mobileSession.pendingWrites
        .transactionConflicts()
        .map { operation ->
            val transaction = liveTransactions.firstOrNull { it.recordId == operation.recordId }
            val snapshot = conflictSnapshot(operation)
            val categoryId = snapshot?.stringValue(CATEGORY_FIELD)
            val privacy = state.conflictPrivacy
            val categoryName =
                (transaction?.category ?: categoryId?.let { id -> mobileSession.categoryRecords.shownName(id, privacy) })
                    ?.let(privacy::name)
                    ?: stringResource(Res.string.sync_value_uncategorized)
            ConflictInboxItemUi(
                operation.operationId,
                conflictPayeeTitle(operation, liveTransactions, mobileSession)?.let(privacy::name)
                    ?: stringResource(Res.string.sync_transaction_fallback),
                listOfNotNull(transactionIdentity(operation, transaction, state, mobileSession), categoryName).joinToString(" · "),
                transaction?.merchantIcon,
                transaction?.categoryIcon,
            )
        }

/** The title, explanation and count chip above the conflicts list. */
@Composable
private fun ConflictInboxHeading(count: Int) {
    Column(verticalArrangement = Arrangement.spacedBy(TandemSpacing.medium)) {
        SyncPageHeading(
            eyebrow = stringResource(Res.string.sync_eyebrow),
            title =
                stringResource(
                    if (count ==
                        0
                    ) {
                        Res.string.sync_conflict_nothing_to_review
                    } else {
                        Res.string.sync_conflict_needs_review_title
                    },
                ),
            detail =
                when (count) {
                    0 -> stringResource(Res.string.sync_conflict_all_match)
                    else -> pluralStringResource(Res.plurals.sync_conflict_items_changed, count, count)
                },
        )
        if (count > 0) {
            SyncCountChip(stringResource(Res.string.sync_to_review_count, count), tandemPalette.warning)
        }
    }
}

/** One conflict in the inbox: its payee, what changed, and the payee's logo unless names are hidden. */
@Composable
internal fun ConflictInboxRow(
    conflict: ConflictInboxItemUi,
    merchantIcon: DrawableResource?,
    onClick: () -> Unit,
) {
    ListRow(
        maskedName(conflict.title),
        conflict.description,
        leading = conflictInboxLeading(conflict, merchantIcon, LocalMaskNames.current),
        onClick = onClick,
    )
}

internal fun conflictInboxLeading(
    conflict: ConflictInboxItemUi,
    merchantIcon: DrawableResource?,
    maskNames: Boolean,
): RowLeading =
    if (maskNames) {
        RowLeading.Icon(conflict.categoryIcon ?: Lucide.Receipt)
    } else {
        RowLeading.Merchant(merchantIcon, fallback = conflict.categoryIcon ?: Lucide.Receipt)
    }
