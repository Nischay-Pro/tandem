package app.tandemforactual.ui.core.session.planning

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.tandemforactual.data.planning.MaritalStatusRecord
import app.tandemforactual.data.planning.PensionEstimate
import app.tandemforactual.data.planning.PlanningSettings
import app.tandemforactual.data.planning.PlanningStore
import app.tandemforactual.data.planning.RetirementOutlook
import app.tandemforactual.data.planning.RetirementProfile
import app.tandemforactual.data.planning.RetirementTargets
import app.tandemforactual.data.planning.SpouseBenefit
import app.tandemforactual.data.planning.UkReliefSetting
import app.tandemforactual.data.planning.deletePensionEstimate
import app.tandemforactual.data.planning.deleteRetirementProfile
import app.tandemforactual.data.planning.deleteSpouseBenefit
import app.tandemforactual.data.planning.laterSpousalTopUps
import app.tandemforactual.data.planning.maritalStatus
import app.tandemforactual.data.planning.pensionEstimates
import app.tandemforactual.data.planning.retirementOutlook
import app.tandemforactual.data.planning.retirementProfiles
import app.tandemforactual.data.planning.save
import app.tandemforactual.data.planning.spouseBenefit
import app.tandemforactual.data.planning.ukPensionRelief
import app.tandemforactual.data.planning.withSpousalTopUp
import app.tandemforactual.data.regions.global.retirement.MaritalStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

internal interface RetirementPlanning {
    var retirementProfiles: List<RetirementProfile>
    val pensionEstimates: List<PensionEstimate>

    /** Single or married, set once in retirement setup for every plan; null until answered. */
    val maritalStatus: MaritalStatus?

    /** The spouse's Social Security benefit, for the spousal benefit; null until entered. */
    val spouseBenefit: SpouseBenefit?

    /** Where UK pension relief and transfers in come from and when relief arrives; null until saved. */
    val ukPensionRelief: UkReliefSetting?

    /** The budget [ukPensionRelief] was last read for, so a screen can wait until it has loaded. */
    val ukPensionReliefBudget: String?

    /** The assumptions behind the retirement simulation. */
    val retirementOutlook: RetirementOutlook?

    /** Pension estimates from their start age, with the Social Security spousal part added when it applies then. */
    val expectedPensions: List<PensionEstimate>
        get() = withSpousalTopUp(pensionEstimates, spouseBenefit, maritalStatus, retirementProfiles.firstNotNullOfOrNull { it.birthYear })

    /** [expectedPensions] plus spousal parts that start later, once the spouse turns 62, for the retirement simulation. */
    val pensionIncomes: List<PensionEstimate>
        get() =
            expectedPensions +
                laterSpousalTopUps(pensionEstimates, spouseBenefit, maritalStatus, retirementProfiles.firstNotNullOfOrNull { it.birthYear })

    /** Saves pension estimates by pension id, removing those with no amount. */
    suspend fun savePensionEstimates(
        budgetId: String,
        estimates: Map<String, PensionEstimate?>,
    ): Boolean

    suspend fun saveSpouseBenefit(
        budgetId: String,
        spouse: SpouseBenefit?,
    ): Boolean

    suspend fun saveUkPensionRelief(
        budgetId: String,
        relief: UkReliefSetting?,
    ): Boolean

    suspend fun saveRetirementProfile(
        budgetId: String,
        profile: RetirementProfile,
    ): Boolean

    suspend fun saveRetirementProfiles(
        budgetId: String,
        profiles: List<RetirementProfile>,
    ): Boolean

    /**
     * Saves the wizard's answers in one go: the chosen countries, the marital status when answered, and the plans kept,
     * removing plans no longer picked.
     */
    suspend fun saveRetirementSetup(
        budgetId: String,
        regions: List<String>,
        profiles: List<RetirementProfile>,
        status: MaritalStatus?,
    ): Boolean

    suspend fun saveRetirementOutlook(
        budgetId: String,
        outlook: RetirementOutlook,
    ): Boolean

    /** Removes every retirement record, which returns the page to the start of setup. */
    suspend fun clearRetirementSetup(budgetId: String): Boolean
}

internal class RetirementPlanningState(
    private val stores: PlanningStoreAccess,
    private val settings: () -> PlanningSettings,
) : RetirementPlanning {
    override var retirementProfiles by mutableStateOf<List<RetirementProfile>>(emptyList())
    override var pensionEstimates by mutableStateOf<List<PensionEstimate>>(emptyList())
        private set
    override var maritalStatus by mutableStateOf<MaritalStatus?>(null)
        private set
    override var spouseBenefit by mutableStateOf<SpouseBenefit?>(null)
        private set
    override var ukPensionRelief by mutableStateOf<UkReliefSetting?>(null)
        private set
    override var ukPensionReliefBudget by mutableStateOf<String?>(null)
        private set
    override var retirementOutlook by mutableStateOf<RetirementOutlook?>(null)
        private set

    override suspend fun savePensionEstimates(
        budgetId: String,
        estimates: Map<String, PensionEstimate?>,
    ): Boolean {
        val store = stores.writableStore(budgetId) ?: return false
        estimates.forEach { (pensionId, estimate) ->
            if (estimate == null) store.deletePensionEstimate(pensionId) else store.save(estimate)
        }
        return true
    }

    override suspend fun saveSpouseBenefit(
        budgetId: String,
        spouse: SpouseBenefit?,
    ): Boolean {
        if (spouse == spouseBenefit) return true
        val store = stores.writableStore(budgetId) ?: return false
        if (spouse == null) store.deleteSpouseBenefit() else store.save(spouse)
        return true
    }

    override suspend fun saveUkPensionRelief(
        budgetId: String,
        relief: UkReliefSetting?,
    ): Boolean {
        if (relief == null || relief == ukPensionRelief) return true
        val store = stores.writableStore(budgetId) ?: return false
        store.save(relief)
        return true
    }

    override suspend fun saveRetirementProfile(
        budgetId: String,
        profile: RetirementProfile,
    ): Boolean = stores.writableStore(budgetId)?.save(profile) != null

    override suspend fun saveRetirementProfiles(
        budgetId: String,
        profiles: List<RetirementProfile>,
    ): Boolean {
        val store = stores.writableStore(budgetId) ?: return false
        profiles.forEach { store.save(it) }
        return true
    }

    override suspend fun saveRetirementSetup(
        budgetId: String,
        regions: List<String>,
        profiles: List<RetirementProfile>,
        status: MaritalStatus?,
    ): Boolean {
        val store = stores.writableStore(budgetId) ?: return false
        store.save(settings().copy(regions = regions))
        if (status != null && status != maritalStatus) store.save(status)
        retirementProfiles.filter { old -> profiles.none { it.planId == old.planId } }.forEach { store.deleteRetirementProfile(it.planId) }
        profiles.forEach { store.save(it) }
        return true
    }

    override suspend fun saveRetirementOutlook(
        budgetId: String,
        outlook: RetirementOutlook,
    ): Boolean = stores.writableStore(budgetId)?.save(outlook) != null

    override suspend fun clearRetirementSetup(budgetId: String): Boolean {
        val store = stores.writableStore(budgetId) ?: return false
        retirementProfiles.forEach { store.deleteRetirementProfile(it.planId) }
        pensionEstimates.forEach { store.deletePensionEstimate(it.pensionId) }
        store.deleteSpouseBenefit()
        store.delete(RetirementOutlook.ID, RetirementOutlook.TYPE)
        store.delete(MaritalStatusRecord.ID, MaritalStatusRecord.TYPE)
        store.delete(UkReliefSetting.ID, UkReliefSetting.TYPE)
        store.delete(RetirementTargets.ID, RetirementTargets.TYPE)
        return true
    }

    fun observe(
        scope: CoroutineScope,
        store: PlanningStore,
        budgetId: String,
    ) {
        scope.launch { store.retirementProfiles().collect { retirementProfiles = it } }
        scope.launch { store.pensionEstimates().collect { pensionEstimates = it } }
        scope.launch { store.retirementOutlook().collect { retirementOutlook = it } }
        scope.launch { store.maritalStatus().collect { maritalStatus = it } }
        scope.launch {
            store.ukPensionRelief().collect {
                ukPensionRelief = it
                ukPensionReliefBudget = budgetId
            }
        }
        scope.launch { store.spouseBenefit().collect { spouseBenefit = it } }
    }
}
