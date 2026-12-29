package app.tandemforactual.ui.feature.onboarding

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import app.tandemforactual.api.client.BudgetCatalogItem
import app.tandemforactual.data.store.isDemoBudgetId
import app.tandemforactual.ui.core.format.formatDateAtEpochMilliseconds
import app.tandemforactual.ui.core.format.formatMomentAtEpochMilliseconds
import app.tandemforactual.ui.core.format.platformIsoDateAtEpochMilliseconds
import app.tandemforactual.ui.core.format.previousIsoDate
import app.tandemforactual.ui.core.format.resolve
import app.tandemforactual.ui.core.format.syncMomentFormatTemplates
import app.tandemforactual.ui.core.platform.DeviceConnectivity
import app.tandemforactual.ui.core.security.LocalEncryptedBudgetVault
import app.tandemforactual.ui.core.session.BudgetCopyState
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.observeBudgetCopies
import app.tandemforactual.ui.core.session.recoverExpected
import app.tandemforactual.ui.core.state.syncedCaption
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.budget_row_changes_waiting
import app.tandemforactual.ui.generated.resources.budget_row_not_downloaded
import app.tandemforactual.ui.generated.resources.budget_row_only_here
import app.tandemforactual.ui.generated.resources.security_encrypted_budget_locked
import app.tandemforactual.ui.generated.resources.shell_sample_caption
import app.tandemforactual.ui.generated.resources.switch_budget_only_here
import app.tandemforactual.ui.generated.resources.sync_changes_waiting
import app.tandemforactual.ui.generated.resources.sync_needs_review
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** What the rows of every budget list share: the state of each copy here, by budget id, and what can open now. */
internal class BudgetRowStates(
    private val copies: Map<String, BudgetCopyState>,
    private val offline: Boolean,
    private val nowEpochMs: Long,
    private val headedOnlyHere: Boolean = false,
) {
    fun of(budget: BudgetCatalogItem): BudgetCopyState? = copies[budget.budgetId]

    /** For rows under a heading that already says their copies are only on this device. */
    fun underOnlyHereHeading(): BudgetRowStates = BudgetRowStates(copies, offline, nowEpochMs, headedOnlyHere = true)

    /** Whether [budget] has to be downloaded first and there's no connection to do it with. */
    fun cannotOpen(budget: BudgetCatalogItem): Boolean = offline && of(budget)?.downloaded == false

    /** The one thing most worth knowing about [budget]'s copy, or null when Tandem knows nothing about it. */
    @Composable
    fun detail(budget: BudgetCatalogItem): String? {
        if (isDemoBudgetId(budget.budgetId)) return stringResource(Res.string.shell_sample_caption)
        val copy = of(budget) ?: return null
        return when {
            copy.needsReview -> stringResource(Res.string.sync_needs_review)
            copy.waiting > 0 -> pluralStringResource(Res.plurals.budget_row_changes_waiting, copy.waiting, copy.waiting)
            copy.waitingUncounted -> stringResource(Res.string.sync_changes_waiting)
            !copy.downloaded -> stringResource(Res.string.budget_row_not_downloaded)
            copy.locked -> stringResource(Res.string.security_encrypted_budget_locked)
            copy.onlyHere && !headedOnlyHere -> onlyHereDetail(copy)
            else -> copy.lastSyncedAtEpochMs?.let { syncedLabel(it) }
        }
    }

    @Composable
    private fun onlyHereDetail(copy: BudgetCopyState): String {
        val synced = copy.lastSyncedAtEpochMs?.let { syncedLabel(it) }
        return synced?.let { stringResource(Res.string.budget_row_only_here, it) }
            ?: stringResource(Res.string.switch_budget_only_here)
    }

    @Composable
    private fun syncedLabel(lastSyncedAtEpochMs: Long): String {
        val templates = syncMomentFormatTemplates()
        return syncedCaption(lastSyncedAtEpochMs, nowEpochMs) { moment, now ->
            val today = platformIsoDateAtEpochMilliseconds(now)
            val recent = platformIsoDateAtEpochMilliseconds(moment) in setOf(today, previousIsoDate(today))
            if (recent) formatMomentAtEpochMilliseconds(moment, now, templates) else formatDateAtEpochMilliseconds(moment)
        }.resolve()
    }
}

@Composable
internal fun rememberBudgetRowStates(
    mobileSession: TandemMobileSession,
    budgets: List<BudgetCatalogItem>,
): BudgetRowStates {
    val vault = LocalEncryptedBudgetVault.current
    val online by DeviceConnectivity.online.collectAsState()
    val cached by mobileSession.cachedBudgetsState.collectAsState()
    val moves = mobileSession.budgetQueue.budgetReorderQueue.moves
    val inputs = listOf(mobileSession, budgets, vault, cached, moves, mobileSession.boundEncryptedBudgetId, mobileSession.budgets)
    val copies by produceState(emptyMap<String, BudgetCopyState>(), inputs) {
        // Locking an encrypted budget closes its storage; the rows keep what they last said until the lists start again.
        recoverExpected({ mobileSession.observeBudgetCopies(budgets, vault).collect { value = it } }) {}
    }
    return BudgetRowStates(copies, offline = online == false, mobileSession.nowEpochMillis())
}
