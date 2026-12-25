@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.activity

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.runtime.Composable
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.reviewEditCount
import app.tandemforactual.ui.core.session.waitingEditCount
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.core.ui.SyncNoticeCard
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.activity_sync_needs_review
import app.tandemforactual.ui.generated.resources.activity_sync_needs_review_detail
import app.tandemforactual.ui.generated.resources.activity_sync_waiting
import app.tandemforactual.ui.generated.resources.activity_sync_waiting_detail
import com.composables.icons.lucide.Clock
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.TriangleAlert
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** A notice for changes that are waiting to sync or need review. */
internal fun LazyListScope.activitySyncItem(
    mobileSession: TandemMobileSession,
    budgetId: String,
    navigation: AppNavigation,
) {
    item(key = "activity-sync") {
        ActivitySyncNotice(
            waiting = mobileSession.waitingEditCount(budgetId),
            needsReview = mobileSession.reviewEditCount(budgetId),
            onPending = { navigation.open(AppRoute.PENDING_CHANGES) },
            onReview = { navigation.open(AppRoute.SYNC_CENTER) },
        )
    }
}

@Composable
internal fun ActivitySyncNotice(
    waiting: Int,
    needsReview: Int,
    onPending: () -> Unit,
    onReview: () -> Unit,
) {
    AnimatedVisibility(needsReview + waiting > 0) {
        if (needsReview > 0) {
            SyncNoticeCard(
                Lucide.TriangleAlert,
                tandemPalette.warning,
                pluralStringResource(Res.plurals.activity_sync_needs_review, needsReview, needsReview),
                stringResource(Res.string.activity_sync_needs_review_detail),
                onClick = onReview,
            )
        } else {
            SyncNoticeCard(
                Lucide.Clock,
                tandemPalette.accent,
                pluralStringResource(Res.plurals.activity_sync_waiting, waiting, waiting),
                stringResource(Res.string.activity_sync_waiting_detail),
                onClick = onPending,
            )
        }
    }
}
