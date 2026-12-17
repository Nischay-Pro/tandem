package app.tandemforactual.ui.core.session.planning

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.tandemforactual.data.counting.CountingOptions
import app.tandemforactual.data.planning.JurisdictionPeriod
import app.tandemforactual.data.planning.JurisdictionTimeline
import app.tandemforactual.data.planning.PlanningSettings
import app.tandemforactual.data.planning.PlanningStore
import app.tandemforactual.data.planning.countingOptions
import app.tandemforactual.data.planning.deleteJurisdictionPeriod
import app.tandemforactual.data.planning.ignoreChecks
import app.tandemforactual.data.planning.jurisdictionPeriods
import app.tandemforactual.data.planning.save
import app.tandemforactual.data.planning.settings
import app.tandemforactual.data.regions.Region
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

internal interface CoveragePlanning {
    var settings: PlanningSettings
    var jurisdictionPeriods: List<JurisdictionPeriod>

    /** The budget's "What counts in totals" choices. */
    val countingOptions: CountingOptions

    suspend fun saveCountingOptions(
        budgetId: String,
        options: CountingOptions,
    ): Boolean

    suspend fun saveJurisdictionPeriods(
        budgetId: String,
        periods: List<JurisdictionPeriod>,
    ): Boolean

    suspend fun deleteJurisdictionPeriod(
        budgetId: String,
        id: String,
    ): Boolean

    /** Adds [region] to the countries planning covers, so its plans are offered in retirement setup. */
    suspend fun addRegion(
        budgetId: String,
        region: Region,
    )

    /** Hides budget checkup findings the person has marked as fine, keyed `KIND:id`. */
    suspend fun ignoreChecks(
        budgetId: String,
        keys: List<String>,
    )
}

internal class CoveragePlanningState(
    private val stores: PlanningStoreAccess,
) : CoveragePlanning {
    override var settings by mutableStateOf(PlanningSettings())
    override var jurisdictionPeriods by mutableStateOf<List<JurisdictionPeriod>>(emptyList())
    override var countingOptions by mutableStateOf(CountingOptions())
        private set

    override suspend fun saveCountingOptions(
        budgetId: String,
        options: CountingOptions,
    ): Boolean = stores.writableStore(budgetId)?.save(options) != null

    override suspend fun saveJurisdictionPeriods(
        budgetId: String,
        periods: List<JurisdictionPeriod>,
    ): Boolean {
        val store = stores.writableStore(budgetId) ?: return false
        periods.forEach { store.save(it) }
        return true
    }

    override suspend fun deleteJurisdictionPeriod(
        budgetId: String,
        id: String,
    ): Boolean = stores.writableStore(budgetId)?.deleteJurisdictionPeriod(id) != null

    override suspend fun addRegion(
        budgetId: String,
        region: Region,
    ) {
        val regions = JurisdictionTimeline.regionsWith(settings.regions, region)
        if (regions == settings.regions) return
        stores.writableStore(budgetId)?.save(settings.copy(regions = regions))
    }

    override suspend fun ignoreChecks(
        budgetId: String,
        keys: List<String>,
    ) {
        stores.writableStore(budgetId)?.ignoreChecks(keys)
    }

    fun observe(
        scope: CoroutineScope,
        store: PlanningStore,
    ) {
        scope.launch { store.settings().collect { settings = it } }
        scope.launch { store.jurisdictionPeriods().collect { jurisdictionPeriods = it } }
        scope.launch { store.countingOptions().collect { countingOptions = it } }
    }
}
