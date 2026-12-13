package app.tandemforactual.ui.core.session

import app.tandemforactual.api.client.BudgetCatalogItem
import app.tandemforactual.api.client.DemoBudgetBuilder
import app.tandemforactual.data.store.DEMO_BUDGET_PREFIX
import app.tandemforactual.data.store.applyFullSnapshot
import app.tandemforactual.data.store.findCachedBudgetIds
import app.tandemforactual.data.store.isDemoBudgetId
import app.tandemforactual.ui.core.EMPTY_BUDGET
import app.tandemforactual.ui.core.ENVELOPE_BUDGET_TYPE
import app.tandemforactual.ui.core.TRACKING_BUDGET_TYPE
import app.tandemforactual.ui.core.format.platformTodayIsoDate
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.session_sample_budget_envelope
import app.tandemforactual.ui.generated.resources.session_sample_budget_tracking
import kotlin.uuid.Uuid
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getString

/** The two sample households: an envelope budget and a tracking one. */
internal enum class SampleBudget(
    val variant: String,
    val title: StringResource,
) {
    ENVELOPE(ENVELOPE_BUDGET_TYPE, Res.string.session_sample_budget_envelope),
    TRACKING(TRACKING_BUDGET_TYPE, Res.string.session_sample_budget_tracking),
    ;

    val budgetId: String get() = DEMO_BUDGET_PREFIX + variant
}

/** What to call a budget kept on this device: the sample's own name, or null for one of the user's. */
internal fun sampleBudgetName(budgetId: String): StringResource? =
    SampleBudget.entries.firstOrNull { it.budgetId == budgetId }?.title
        ?: if (isDemoBudgetId(budgetId)) SampleBudget.ENVELOPE.title else null

/**
 * Builds [sample] on this device from the bundled demo household, dated to today, and keeps it like a budget that
 * synced; it never reaches a server. Null when the device can't store it.
 */
internal suspend fun TandemMobileSession.installSampleBudget(sample: SampleBudget): BudgetCatalogItem? {
    val localRepository = repository ?: return null
    val files = apiClient.budgetFiles ?: return null
    val snapshot =
        expectedResult {
            withContext(Dispatchers.Default) {
                DemoBudgetBuilder(files, nowEpochMillis) { Uuid.random().toString() }.build(
                    sample.budgetId,
                    sample.variant,
                    Res.readBytes(EMPTY_BUDGET),
                    Res.readBytes(SAMPLE_BUDGET_FILE).decodeToString(),
                    platformTodayIsoDate(),
                )
            }
        }.getOrNull() ?: return null
    localRepository.applyFullSnapshot(
        snapshot.budgetId,
        snapshot.generation,
        snapshot.cursor,
        expectedCheckpoint = null,
        records = snapshot.records,
        displaySettings = snapshot.displaySettings,
    )
    loadCachedBudgets()
    return BudgetCatalogItem(sample.budgetId, getString(sample.title), isEncrypted = false)
}

/** Removes every sample budget from this device, as signing in to a real budget does first. */
internal suspend fun TandemMobileSession.removeSampleBudgets() {
    repository
        ?.findCachedBudgetIds()
        .orEmpty()
        .filter(::isDemoBudgetId)
        .forEach { removeBudgetFromDevice(it, vault = null) }
}

private const val SAMPLE_BUDGET_FILE = "files/demo-budget.json"
