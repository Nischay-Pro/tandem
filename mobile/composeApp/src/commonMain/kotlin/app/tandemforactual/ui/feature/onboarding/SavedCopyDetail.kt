package app.tandemforactual.ui.feature.onboarding

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import app.tandemforactual.api.client.BudgetCatalogItem
import app.tandemforactual.ui.core.format.formatMomentAtEpochMilliseconds
import app.tandemforactual.ui.core.format.syncMomentFormatTemplates
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.expectedResult
import app.tandemforactual.ui.core.session.savedCopySyncTimes
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.session_dot_pair
import app.tandemforactual.ui.generated.resources.sync_last_synced_at
import org.jetbrains.compose.resources.stringResource

/** "Last synced ..." for each of [budgets] that is only saved here, by budget id. */
@Composable
internal fun rememberSavedCopyTimes(
    mobileSession: TandemMobileSession,
    budgets: List<BudgetCatalogItem>,
): Map<String, String> {
    val onServer = mobileSession.budgets.mapTo(mutableSetOf()) { it.budgetId }
    val savedOnly = budgets.map { it.budgetId }.filterNot { it in onServer }
    val times by produceState(emptyMap<String, Long>(), mobileSession, savedOnly) {
        value = expectedResult { mobileSession.savedCopySyncTimes(savedOnly) }.getOrDefault(emptyMap())
    }
    val templates = syncMomentFormatTemplates()
    return times.filterKeys { it in savedOnly }.mapValues { (_, syncedAt) ->
        stringResource(
            Res.string.sync_last_synced_at,
            formatMomentAtEpochMilliseconds(syncedAt, mobileSession.nowEpochMillis(), templates),
        )
    }
}

@Composable
internal fun savedCopyDetail(
    detail: String,
    lastSynced: String?,
): String = if (lastSynced == null) detail else stringResource(Res.string.session_dot_pair, detail, lastSynced)
