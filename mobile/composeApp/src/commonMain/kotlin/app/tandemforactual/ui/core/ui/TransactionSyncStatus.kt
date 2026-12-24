@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.core.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.Icon
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import app.tandemforactual.data.database.OutboxOperationEntity
import app.tandemforactual.ui.core.CONFLICT_STATUS
import app.tandemforactual.ui.core.POST_ACTION
import app.tandemforactual.ui.core.QUEUED_STATUS
import app.tandemforactual.ui.core.REJECTED_STATUS
import app.tandemforactual.ui.core.SCHEDULE_ACTION_RECORD
import app.tandemforactual.ui.core.SENDING_STATUS
import app.tandemforactual.ui.core.TRANSACTION_RECORD
import app.tandemforactual.ui.core.UNCERTAIN_STATUS
import app.tandemforactual.ui.core.navigation.openNeedsReview
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.TransactionItem
import app.tandemforactual.ui.core.state.UNSYNCED_TRANSACTION_WRITE_STATUSES
import app.tandemforactual.ui.design.rows.RowStatusTag
import app.tandemforactual.ui.design.theme.TandemIconSize
import app.tandemforactual.ui.design.theme.TandemShapes
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.budget_waiting_to_sync
import app.tandemforactual.ui.generated.resources.sync_change_rejected
import app.tandemforactual.ui.generated.resources.sync_needs_review
import app.tandemforactual.ui.generated.resources.sync_rejected_title
import app.tandemforactual.ui.generated.resources.sync_uncertain_heading_sending
import app.tandemforactual.ui.generated.resources.sync_uncertain_heading_unknown
import app.tandemforactual.ui.generated.resources.transaction_sync_conflict_detail
import app.tandemforactual.ui.generated.resources.transaction_sync_queued_detail
import app.tandemforactual.ui.generated.resources.transaction_sync_rejected_detail
import app.tandemforactual.ui.generated.resources.transaction_sync_sending_detail
import app.tandemforactual.ui.generated.resources.transaction_sync_uncertain_detail
import app.tandemforactual.ui.generated.resources.transaction_sync_unconfirmed
import app.tandemforactual.ui.generated.resources.transaction_sync_waiting
import com.composables.icons.lucide.ChevronRight
import com.composables.icons.lucide.CircleAlert
import com.composables.icons.lucide.Clock
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.RefreshCw
import com.composables.icons.lucide.TriangleAlert
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

private fun transactionSyncRank(status: String): Int =
    when (status) {
        REJECTED_STATUS, CONFLICT_STATUS -> NEEDS_REVIEW_RANK
        UNCERTAIN_STATUS -> UNCERTAIN_RANK
        SENDING_STATUS -> SENDING_RANK
        else -> 0
    }

internal fun transactionSyncOperations(pendingWrites: List<OutboxOperationEntity>): Map<String, OutboxOperationEntity> {
    val unsent = pendingWrites.filter { it.status in UNSYNCED_TRANSACTION_WRITE_STATUSES }
    val changes =
        unsent
            .filter { it.recordType == TRANSACTION_RECORD }
            .groupBy { it.recordId }
            .mapValues { (_, operations) -> operations.maxBy { transactionSyncRank(it.status) } }
    val posts = unsent.filter { it.recordType == SCHEDULE_ACTION_RECORD && it.action == POST_ACTION }.associateBy { it.operationId }
    return changes + posts
}

/** The status that most needs the person's attention, or null with none. */
internal fun mostUrgentSyncStatus(statuses: List<String>): String? = statuses.maxByOrNull(::transactionSyncRank)

/** The status that most needs the person's attention, or null with none. */
internal fun mostUrgentSyncStatus(statuses: List<String>): String? = statuses.maxByOrNull(::transactionSyncRank)

/** The change a row waits on: its own, else for the other side of a waiting transfer the change of the transfer it follows. */
internal fun transactionSyncOperation(
    syncOperations: Map<String, OutboxOperationEntity>,
    item: TransactionItem,
): OutboxOperationEntity? =
    item.recordId?.let {
        syncOperations[it] ?: item.transferOwnerId?.let(syncOperations::get) ?: item.postedByOperationId?.let(syncOperations::get)
    }

/** What tapping [item] opens: the transfer a waiting other side follows, since only that one can be changed. */
internal fun transactionToOpen(
    syncOperations: Map<String, OutboxOperationEntity>,
    items: List<TransactionItem>,
    item: TransactionItem,
): TransactionItem {
    val ownerId = item.transferOwnerId?.takeIf { item.recordId !in syncOperations && it in syncOperations }
    return ownerId?.let { id -> items.firstOrNull { it.recordId == id } } ?: item
}

internal fun transactionSyncNeedsReview(status: String): Boolean = transactionSyncRank(status) >= UNCERTAIN_RANK

internal fun transactionSyncShortLabel(status: String): StringResource =
    when (status) {
        QUEUED_STATUS -> Res.string.transaction_sync_waiting
        SENDING_STATUS -> Res.string.sync_uncertain_heading_sending
        UNCERTAIN_STATUS -> Res.string.transaction_sync_unconfirmed
        REJECTED_STATUS -> Res.string.sync_rejected_title
        else -> Res.string.sync_needs_review
    }

@Composable
internal fun transactionSyncColor(status: String): Color =
    when (status) {
        REJECTED_STATUS -> tandemPalette.negative
        CONFLICT_STATUS, UNCERTAIN_STATUS -> tandemPalette.warning
        else -> tandemPalette.accent
    }

/** The tag a row shows for a change that has not finished syncing: Waiting, or what needs attention. */
@Composable
internal fun TransactionSyncChip(status: String) {
    RowStatusTag(stringResource(transactionSyncShortLabel(status)), transactionSyncColor(status))
}

@Composable
internal fun SyncNoticeCard(
    icon: ImageVector,
    color: Color,
    title: String,
    detail: String,
    onClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val palette = tandemPalette
    val shape = RoundedCornerShape(TandemShapes.medium)
    Row(
        modifier
            .fillMaxWidth()
            .clip(shape)
            .background(color.copy(alpha = 0.12f))
            .then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier)
            .padding(TandemSpacing.medium),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(TandemSpacing.small),
    ) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(TandemIconSize.medium), tint = color)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(TandemSpacing.xxSmall)) {
            Text(title, color = palette.text, fontSize = TandemTypography.body, fontWeight = FontWeight.SemiBold)
            Text(detail, color = palette.muted, fontSize = TandemTypography.caption)
        }
        if (onClick != null) {
            Icon(Lucide.ChevronRight, contentDescription = null, modifier = Modifier.size(TandemIconSize.medium), tint = palette.muted)
        }
    }
}

@Composable
internal fun TransactionSyncNotice(
    operation: OutboxOperationEntity,
    state: AppState,
    navigation: AppNavigation,
) {
    val status = operation.status
    val (icon, title, detail) =
        when (status) {
            QUEUED_STATUS -> {
                Triple(Lucide.Clock, Res.string.budget_waiting_to_sync, Res.string.transaction_sync_queued_detail)
            }

            SENDING_STATUS -> {
                Triple(Lucide.RefreshCw, Res.string.sync_uncertain_heading_sending, Res.string.transaction_sync_sending_detail)
            }

            UNCERTAIN_STATUS -> {
                Triple(Lucide.CircleAlert, Res.string.sync_uncertain_heading_unknown, Res.string.transaction_sync_uncertain_detail)
            }

            REJECTED_STATUS -> {
                Triple(Lucide.TriangleAlert, Res.string.sync_change_rejected, Res.string.transaction_sync_rejected_detail)
            }

            else -> {
                Triple(Lucide.TriangleAlert, Res.string.sync_needs_review, Res.string.transaction_sync_conflict_detail)
            }
        }
    SyncNoticeCard(icon, transactionSyncColor(status), stringResource(title), stringResource(detail), onClick = {
        if (transactionSyncNeedsReview(status)) {
            openNeedsReview(state, navigation, operation, null, null)
        } else {
            navigation.open(AppRoute.PENDING_CHANGES)
        }
    })
}

private const val NEEDS_REVIEW_RANK = 3
private const val UNCERTAIN_RANK = 2
private const val SENDING_RANK = 1
