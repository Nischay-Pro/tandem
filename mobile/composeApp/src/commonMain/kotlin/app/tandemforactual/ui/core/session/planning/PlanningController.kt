package app.tandemforactual.ui.core.session.planning

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.api.client.WebDavClient
import app.tandemforactual.data.database.TandemDatabase
import app.tandemforactual.data.planning.AccountCurrency
import app.tandemforactual.data.planning.AccountIconChoice
import app.tandemforactual.data.planning.AccountKind
import app.tandemforactual.data.planning.AccountKindChoice
import app.tandemforactual.data.planning.CardNetwork
import app.tandemforactual.data.planning.CustomPaymentFormat
import app.tandemforactual.data.planning.CustomReport
import app.tandemforactual.data.planning.DebtTerms
import app.tandemforactual.data.planning.DepositTerms
import app.tandemforactual.data.planning.DeviceName
import app.tandemforactual.data.planning.ExchangeRate
import app.tandemforactual.data.planning.ForeignTransactionFee
import app.tandemforactual.data.planning.Holding
import app.tandemforactual.data.planning.Household
import app.tandemforactual.data.planning.JurisdictionPeriod
import app.tandemforactual.data.planning.JurisdictionTimeline
import app.tandemforactual.data.planning.PaySchedule
import app.tandemforactual.data.planning.PendingPlanningChange
import app.tandemforactual.data.planning.PensionEstimate
import app.tandemforactual.data.planning.PlanningKeyMismatchException
import app.tandemforactual.data.planning.PlanningSettings
import app.tandemforactual.data.planning.PlanningStore
import app.tandemforactual.data.planning.PlanningSync
import app.tandemforactual.data.planning.PlanningTransport
import app.tandemforactual.data.planning.Reimbursement
import app.tandemforactual.data.planning.RetirementOutlook
import app.tandemforactual.data.planning.RetirementProfile
import app.tandemforactual.data.planning.SavedSearch
import app.tandemforactual.data.planning.SavingsGoal
import app.tandemforactual.data.planning.SharedBill
import app.tandemforactual.data.planning.SpouseBenefit
import app.tandemforactual.data.planning.TargetSnooze
import app.tandemforactual.data.planning.TransactionTemplate
import app.tandemforactual.data.planning.UkReliefSetting
import app.tandemforactual.data.planning.accountCurrencies
import app.tandemforactual.data.planning.accountIcons
import app.tandemforactual.data.planning.accountKinds
import app.tandemforactual.data.planning.customReports
import app.tandemforactual.data.planning.debtTerms
import app.tandemforactual.data.planning.deleteAccountIcon
import app.tandemforactual.data.planning.deleteAccountKind
import app.tandemforactual.data.planning.deleteCustomReport
import app.tandemforactual.data.planning.deleteDepositTerms
import app.tandemforactual.data.planning.deleteExchangeRate
import app.tandemforactual.data.planning.deleteHolding
import app.tandemforactual.data.planning.deleteHousehold
import app.tandemforactual.data.planning.deleteJurisdictionPeriod
import app.tandemforactual.data.planning.deletePaySchedule
import app.tandemforactual.data.planning.deletePaymentFormat
import app.tandemforactual.data.planning.deletePensionEstimate
import app.tandemforactual.data.planning.deleteReimbursement
import app.tandemforactual.data.planning.deleteRetirementProfile
import app.tandemforactual.data.planning.deleteSavedSearch
import app.tandemforactual.data.planning.deleteSharedBill
import app.tandemforactual.data.planning.deleteSpouseBenefit
import app.tandemforactual.data.planning.deleteTargetSnooze
import app.tandemforactual.data.planning.deleteTransactionTemplate
import app.tandemforactual.data.planning.depositTerms
import app.tandemforactual.data.planning.deviceNames
import app.tandemforactual.data.planning.exchangeRates
import app.tandemforactual.data.planning.foreignTransactionFees
import app.tandemforactual.data.planning.holdings
import app.tandemforactual.data.planning.household
import app.tandemforactual.data.planning.ignoreChecks
import app.tandemforactual.data.planning.jurisdictionPeriods
import app.tandemforactual.data.planning.laterSpousalTopUps
import app.tandemforactual.data.planning.maritalStatus
import app.tandemforactual.data.planning.paySchedule
import app.tandemforactual.data.planning.paymentFormats
import app.tandemforactual.data.planning.pensionEstimates
import app.tandemforactual.data.planning.recentCurrencies
import app.tandemforactual.data.planning.reimbursements
import app.tandemforactual.data.planning.retirementOutlook
import app.tandemforactual.data.planning.retirementProfiles
import app.tandemforactual.data.planning.save
import app.tandemforactual.data.planning.savedSearches
import app.tandemforactual.data.planning.savingsGoals
import app.tandemforactual.data.planning.settings
import app.tandemforactual.data.planning.sharedBills
import app.tandemforactual.data.planning.spouseBenefit
import app.tandemforactual.data.planning.targetSnoozes
import app.tandemforactual.data.planning.transactionTemplates
import app.tandemforactual.data.planning.ukPensionRelief
import app.tandemforactual.data.planning.withSpousalTopUp
import app.tandemforactual.data.regions.Region
import app.tandemforactual.data.regions.global.retirement.MaritalStatus
import app.tandemforactual.data.store.ReadOnlyReason
import app.tandemforactual.data.store.WriteLock
import app.tandemforactual.data.store.reasonFor
import app.tandemforactual.ui.core.format.currentMonthId
import app.tandemforactual.ui.core.session.PlanningKeyring
import app.tandemforactual.ui.core.session.StartOverMark
import app.tandemforactual.ui.core.session.runCatchingExceptCancellation
import app.tandemforactual.ui.core.state.PlanningSyncStatus
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** Planning records Actual doesn't hold, kept encrypted on the device and optionally shared through extension sync. */
internal class PlanningController(
    private val apiClient: TandemApiClient,
    private val database: () -> TandemDatabase?,
    internal val writeLock: WriteLock,
    private val nowEpochMillis: () -> Long,
    /** Budgets this device has open with their Actual key; their planning key follows that key and is never replaced. */
    val budgetsOpenWithActualKey: StateFlow<Set<String>> = apiClient.budgetsOpenWithKey,
    private val onReadOnly: (ReadOnlyReason) -> Unit,
) {
    var keyring = PlanningKeyring(null)
    var savingsGoals by mutableStateOf<List<SavingsGoal>>(emptyList())
        private set
    var debtTerms by mutableStateOf<List<DebtTerms>>(emptyList())
        private set
    var depositTerms by mutableStateOf<List<DepositTerms>>(emptyList())
        private set
    var holdings by mutableStateOf<List<Holding>>(emptyList())
        private set
    var retirementProfiles by mutableStateOf<List<RetirementProfile>>(emptyList())
    var reimbursements by mutableStateOf<List<Reimbursement>>(emptyList())
    var sharedBills by mutableStateOf<List<SharedBill>>(emptyList())
    var pensionEstimates by mutableStateOf<List<PensionEstimate>>(emptyList())
        private set
    var settings by mutableStateOf(PlanningSettings())
    var jurisdictionPeriods by mutableStateOf<List<JurisdictionPeriod>>(emptyList())
    var accountCurrencies by mutableStateOf<Map<String, String>>(emptyMap())
        private set
    var accountKinds by mutableStateOf<Map<String, AccountKind>>(emptyMap())
        private set
    var accountCardNetworks by mutableStateOf<Map<String, CardNetwork>>(emptyMap())
        private set

    /** The symbol picked for each account, by account id. */
    var accountIcons by mutableStateOf<Map<String, String>>(emptyMap())
        private set
    var exchangeRates by mutableStateOf<List<ExchangeRate>>(emptyList())
        private set
    var deviceNames by mutableStateOf<Map<String, String>>(emptyMap())
        private set

    /** What each card charges for purchases in another currency, by account id. */
    var foreignTransactionFees by mutableStateOf<Map<String, ForeignTransactionFee>>(emptyMap())
        private set

    /** The currencies amounts were last typed in, newest first. */
    var recentCurrencies by mutableStateOf<List<String>>(emptyList())
        private set

    suspend fun saveAccountCurrency(
        budgetId: String,
        accountId: String,
        currency: String,
    ): Boolean {
        val store = writableStore(budgetId) ?: return false
        store.save(AccountCurrency(accountId, currency))
        return true
    }

    suspend fun saveAccountKind(
        budgetId: String,
        accountId: String,
        kind: AccountKind,
    ) {
        val network = accountCardNetworks[accountId]?.takeIf { kind == AccountKind.CREDIT_CARD }
        writableStore(budgetId)?.save(AccountKindChoice(accountId, kind, network))
    }

    /** Sets a credit card's network; choosing one also confirms the account is a credit card. */
    suspend fun saveCardNetwork(
        budgetId: String,
        accountId: String,
        network: CardNetwork?,
    ) {
        writableStore(budgetId)?.save(AccountKindChoice(accountId, AccountKind.CREDIT_CARD, network))
    }

    /** Shows [icon] for the account, or its usual icon again when null. */
    suspend fun saveAccountIcon(
        budgetId: String,
        accountId: String,
        icon: String?,
    ) {
        val store = writableStore(budgetId) ?: return
        if (icon == null) store.deleteAccountIcon(accountId) else store.save(AccountIconChoice(accountId, icon))
    }

    /** Keeps a kind chosen for an account added offline once Actual gives it a real id. */
    suspend fun moveAccountKind(
        budgetId: String,
        fromAccountId: String,
        toAccountId: String,
    ) {
        val store = writableStore(budgetId) ?: return
        val choice =
            store
                .accountKinds()
                .first()
                .firstOrNull { it.accountId == fromAccountId } ?: return
        store.save(choice.copy(accountId = toAccountId))
        store.deleteAccountKind(fromAccountId)
    }

    /** Saves pension estimates by pension id, removing those with no amount. */
    suspend fun savePensionEstimates(
        budgetId: String,
        estimates: Map<String, PensionEstimate?>,
    ): Boolean {
        val store = writableStore(budgetId) ?: return false
        estimates.forEach { (pensionId, estimate) ->
            if (estimate == null) store.deletePensionEstimate(pensionId) else store.save(estimate)
        }
        return true
    }

    suspend fun saveExchangeRate(
        budgetId: String,
        rate: ExchangeRate,
    ): Boolean {
        val store = writableStore(budgetId) ?: return false
        store.save(rate)
        return true
    }

    suspend fun deleteExchangeRate(
        budgetId: String,
        rate: ExchangeRate,
    ): Boolean {
        val store = writableStore(budgetId) ?: return false
        store.deleteExchangeRate(rate)
        return true
    }

    /** Names this device's Actual node, so change history on every device can say which device made an edit. */
    suspend fun nameDevice(
        budgetId: String,
        node: String,
        name: String,
    ) {
        if (node.isBlank() || name.isBlank()) return
        writableStore(budgetId)?.save(DeviceName(node, name.trim().take(40)))
    }

    var customReports by mutableStateOf<List<CustomReport>>(emptyList())
        private set
    var savedSearches by mutableStateOf<List<SavedSearch>>(emptyList())
        private set

    /** One-tap entries for new transactions, by payee. */
    var transactionTemplates by mutableStateOf<List<TransactionTemplate>>(emptyList())
        private set

    /** Budget targets set aside for one month each; a snooze for another month has no effect. */
    var targetSnoozes by mutableStateOf<List<TargetSnooze>>(emptyList())
        private set

    /** The categories whose target is snoozed in [month]; only the current month counts, so past snoozes have lapsed. */
    fun snoozedTargets(month: String): Set<String> =
        if (month == currentMonthId()) TargetSnooze.snoozedIn(targetSnoozes, month) else emptySet()

    suspend fun snoozeTarget(
        budgetId: String,
        categoryId: String,
        month: String,
    ): Boolean = writableStore(budgetId)?.save(TargetSnooze(categoryId, month)) != null

    suspend fun unsnoozeTarget(
        budgetId: String,
        categoryId: String,
    ): Boolean = writableStore(budgetId)?.deleteTargetSnooze(categoryId) != null

    /** When pay arrives, for the paycheck planner. */
    var paySchedule by mutableStateOf<PaySchedule?>(null)
        private set

    /** Who owns which accounts and which costs are shared, when the household has been set up. */
    var household by mutableStateOf<Household?>(null)
        private set

    suspend fun saveHousehold(
        budgetId: String,
        household: Household?,
    ): Boolean {
        val store = writableStore(budgetId) ?: return false
        if (household == null) store.deleteHousehold() else store.save(household)
        return true
    }

    /** Single or married, set once in retirement setup for every plan; null until answered. */
    var maritalStatus by mutableStateOf<MaritalStatus?>(null)
        private set

    /** The spouse's Social Security benefit, for the spousal benefit; null until entered. */
    var spouseBenefit by mutableStateOf<SpouseBenefit?>(null)
        private set

    /** Pension estimates from their start age, with the Social Security spousal part added when it applies then. */
    val expectedPensions: List<PensionEstimate>
        get() = withSpousalTopUp(pensionEstimates, spouseBenefit, maritalStatus, retirementProfiles.firstNotNullOfOrNull { it.birthYear })

    /** [expectedPensions] plus spousal parts that start later, once the spouse turns 62, for the retirement simulation. */
    val pensionIncomes: List<PensionEstimate>
        get() =
            expectedPensions +
                laterSpousalTopUps(pensionEstimates, spouseBenefit, maritalStatus, retirementProfiles.firstNotNullOfOrNull { it.birthYear })

    suspend fun saveSpouseBenefit(
        budgetId: String,
        spouse: SpouseBenefit?,
    ): Boolean {
        if (spouse == spouseBenefit) return true
        val store = writableStore(budgetId) ?: return false
        if (spouse == null) store.deleteSpouseBenefit() else store.save(spouse)
        return true
    }

    /** Where UK pension relief and transfers in come from and when relief arrives; null until saved. */
    var ukPensionRelief by mutableStateOf<UkReliefSetting?>(null)
        private set

    /** The budget [ukPensionRelief] was last read for, so a screen can wait until it has loaded. */
    var ukPensionReliefBudget by mutableStateOf<String?>(null)
        private set

    suspend fun saveUkPensionRelief(
        budgetId: String,
        relief: UkReliefSetting?,
    ): Boolean {
        if (relief == null || relief == ukPensionRelief) return true
        val store = writableStore(budgetId) ?: return false
        store.save(relief)
        return true
    }

    /** The assumptions behind the retirement simulation. */
    var retirementOutlook by mutableStateOf<RetirementOutlook?>(null)
        private set

    /** Payment message formats the user wrote, tried before the built-in ones. */
    var paymentFormats by mutableStateOf<List<CustomPaymentFormat>>(emptyList())
        private set

    internal fun planningStore(budgetId: String): PlanningStore? =
        database()?.let {
            PlanningStore(
                it.planningRecordDao(),
                budgetId,
                { keyring.cipherFor(budgetId) },
                writeLock = writeLock,
                now = nowEpochMillis,
            )
        }

    /** The store for a change, or null after saying why when the budget is read-only. */
    internal suspend fun writableStore(budgetId: String): PlanningStore? {
        writeLock.reasonFor(budgetId)?.let {
            onReadOnly(it)
            return null
        }
        return planningStore(budgetId)
    }

    var syncStatus by mutableStateOf(PlanningSyncStatus.OFF)
        internal set

    /** Records with changes extension sync hasn't stored yet, for the pending changes list. */
    var pendingChanges by mutableStateOf<List<PendingPlanningChange>>(emptyList())
        private set

    /** How much the server's extension sync stores per budget, once known; null when unknown or sync is off. */
    var serverBudgetBytes by mutableStateOf<Long?>(null)
        private set

    /** An expired sign-in was replaced, so planning details wait for the next sync instead of asking to sign in. */
    internal fun signedInAgain() {
        if (syncStatus == PlanningSyncStatus.SIGN_IN_EXPIRED) syncStatus = PlanningSyncStatus.WAITING
    }

    /** Opens the planning sync backend this device chose, one budget at a time. */
    internal val route =
        PlanningSyncRoute(apiClient, database, { keyring.key(it) }) { url, user, password ->
            WebDavClient.connect(url, user, password)
        }

    /** The backend this device chose, from its settings; turning sync off, or another choice, shows straight away. */
    internal var syncAccess: PlanningSyncAccess
        get() = route.access ?: PlanningSyncAccess(PlanningSyncBackend.OFF)
        set(value) {
            val old = route.access
            if (old == null || value.backend != old.backend || value.folder != old.folder || value.webDavUrl != old.webDavUrl) {
                syncStatus = if (value.backend == PlanningSyncBackend.OFF) PlanningSyncStatus.OFF else PlanningSyncStatus.WAITING
            }
            route.access = value
        }

    private fun budgetBytes() = apiClient.extensionBudgetBytes.takeIf { route.access?.backend == PlanningSyncBackend.GATEWAY }

    /**
     * Shares planning records through the backend this device chose: Tandem's extension service when the server runs
     * it, or a shared folder. It never blocks budget sync: any failure leaves the records on this device to try again.
     */
    suspend fun sync(budgetId: String) {
        val database = database() ?: return
        val dao = database.planningRecordDao()
        syncStatus =
            planningSyncOutcome {
                planningExchangeLock.withLock {
                    route
                        .run(budgetId) { transport ->
                            serverBudgetBytes = budgetBytes()
                            val sync = PlanningSync(dao, budgetId, transport, writeLock = writeLock, now = nowEpochMillis)
                            withContext(Dispatchers.Default) {
                                try {
                                    exchangePlanning(apiClient, keyring, sync, budgetId)
                                    if (keyring.startOverMark(budgetId) is StartOverMark.Refused) keyring.setStartOverMark(budgetId, null)
                                } catch (mismatch: PlanningKeyMismatchException) {
                                    learnRefusedKey(budgetId, mismatch.keyId)
                                    keyStatus.couldNotUnwrap(budgetId, mismatch.keyId)
                                    throw mismatch
                                }
                            }
                        }.also { serverBudgetBytes = budgetBytes() }
                }
            }
        if (syncStatus == PlanningSyncStatus.SYNCED) keyStatus.synced(budgetId)
        LastPlanningSync.save(database, budgetId, syncStatus)
    }

    fun keyFollowsActual(budgetId: String): Boolean = planningKeyFollowsActual(budgetId, budgetsOpenWithActualKey.value)

    /**
     * Replaces the planning key and its recovery key, as after losing a device. Other devices need the new recovery key to
     * keep syncing; the lost one can't read anything synced afterwards.
     */
    suspend fun replacePlanningKey(budgetId: String): PlanningKeyReplacement {
        val dao = database()?.planningRecordDao() ?: return PlanningKeyReplacement.BUDGET_NOT_OPEN
        if (writableStore(budgetId) == null) return PlanningKeyReplacement.READ_ONLY
        if (keyFollowsActual(budgetId)) return PlanningKeyReplacement.FOLLOWS_ACTUAL_KEY
        var outcome = PlanningKeyReplacement.SYNC_OFF
        try {
            planningExchangeLock.withLock {
                route.run(budgetId) { transport ->
                    outcome =
                        withContext(Dispatchers.Default) {
                            val sync = PlanningSync(dao, budgetId, transport, writeLock = writeLock, now = nowEpochMillis)
                            replaceLostDeviceKey(keyring, sync, transport, budgetId)
                        }
                }
            }
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            outcome = replacementFailure(error)
        }
        if (outcome == PlanningKeyReplacement.REPLACED) sync(budgetId)
        return outcome
    }

    /**
     * Uses the recovery key from another device once it's shown to unwrap the shared key as it is now, then tries planning
     * sync again. A key that doesn't, or that can't be checked, changes nothing. A start over still pending is settled
     * first, under the same lock as every planning exchange.
     */
    suspend fun useRecoveryKey(
        budgetId: String,
        key: ByteArray,
    ): RecoveryKeyEntry {
        var opens: Boolean? = null
        runCatchingExceptCancellation {
            planningExchangeLock.withLock {
                route.run(budgetId) { transport ->
                    withContext(Dispatchers.Default) {
                        val sync = planningSync(budgetId, transport)
                        settleStartOver(keyring, sync, budgetId)
                        opens = sync.opensSharedKey(key)
                        if (opens == true) {
                            keyring.setRecoveryKey(budgetId, key)
                            keyring.markRecoveryKeySaved(budgetId)
                        }
                    }
                }
            }
        }
        val entry =
            when (opens) {
                true -> RecoveryKeyEntry.USED
                false -> RecoveryKeyEntry.WRONG
                null -> RecoveryKeyEntry.UNCHECKED
            }
        if (entry == RecoveryKeyEntry.USED) sync(budgetId)
        return entry
    }

    /** A refusal whose key wasn't known yet takes the shared key this device just failed to unwrap. */
    private fun learnRefusedKey(
        budgetId: String,
        keyId: String,
    ) {
        val mark = keyring.startOverMark(budgetId)
        if (mark is StartOverMark.Refused && mark.keyId == null) keyring.setStartOverMark(budgetId, StartOverMark.Refused(keyId))
    }

    /** Each budget's shared-key standing from this device's own planning syncs. */
    val keyStatus = PlanningKeyStatus()

    val startOver = PlanningStartOverController(apiClient, this)

    internal val hasDatabase: Boolean get() = database() != null

    internal fun planningSync(
        budgetId: String,
        transport: PlanningTransport,
    ) = PlanningSync(checkNotNull(database()).planningRecordDao(), budgetId, transport, writeLock = writeLock, now = nowEpochMillis)

    suspend fun saveSharedBill(
        budgetId: String,
        bill: SharedBill,
    ): Boolean {
        val store = writableStore(budgetId) ?: return false
        store.save(bill)
        return true
    }

    suspend fun deleteSharedBill(
        budgetId: String,
        id: String,
    ): Boolean {
        val store = writableStore(budgetId) ?: return false
        store.deleteSharedBill(id)
        return true
    }

    suspend fun saveReimbursement(
        budgetId: String,
        reimbursement: Reimbursement,
    ): Boolean {
        val store = writableStore(budgetId) ?: return false
        store.save(reimbursement)
        return true
    }

    suspend fun deleteReimbursement(
        budgetId: String,
        transactionId: String,
    ) {
        writableStore(budgetId)?.deleteReimbursement(transactionId)
    }

    suspend fun saveRetirementProfile(
        budgetId: String,
        profile: RetirementProfile,
    ): Boolean = writableStore(budgetId)?.save(profile) != null

    suspend fun saveRetirementProfiles(
        budgetId: String,
        profiles: List<RetirementProfile>,
    ): Boolean {
        val store = writableStore(budgetId) ?: return false
        profiles.forEach { store.save(it) }
        return true
    }

    /**
     * Saves the wizard's answers in one go: the chosen countries, the marital status when answered, and the plans kept,
     * removing plans no longer picked.
     */
    suspend fun saveRetirementSetup(
        budgetId: String,
        regions: List<String>,
        profiles: List<RetirementProfile>,
        status: MaritalStatus?,
    ): Boolean {
        val store = writableStore(budgetId) ?: return false
        store.save(settings.copy(regions = regions))
        if (status != null && status != maritalStatus) store.save(status)
        retirementProfiles.filter { old -> profiles.none { it.planId == old.planId } }.forEach { store.deleteRetirementProfile(it.planId) }
        profiles.forEach { store.save(it) }
        return true
    }

    suspend fun saveJurisdictionPeriods(
        budgetId: String,
        periods: List<JurisdictionPeriod>,
    ): Boolean {
        val store = writableStore(budgetId) ?: return false
        periods.forEach { store.save(it) }
        return true
    }

    suspend fun deleteJurisdictionPeriod(
        budgetId: String,
        id: String,
    ): Boolean = writableStore(budgetId)?.deleteJurisdictionPeriod(id) != null

    /** Adds [region] to the countries planning covers, so its plans are offered in retirement setup. */
    suspend fun addRegion(
        budgetId: String,
        region: Region,
    ) {
        val regions = JurisdictionTimeline.regionsWith(settings.regions, region)
        if (regions == settings.regions) return
        writableStore(budgetId)?.save(settings.copy(regions = regions))
    }

    /** Hides budget checkup findings the person has marked as fine, keyed `KIND:id`. */
    suspend fun ignoreChecks(
        budgetId: String,
        keys: List<String>,
    ) {
        writableStore(budgetId)?.ignoreChecks(keys)
    }

    suspend fun saveSavingsGoal(
        budgetId: String,
        goal: SavingsGoal,
    ) {
        writableStore(budgetId)?.save(goal)
    }

    suspend fun deleteSavingsGoal(
        budgetId: String,
        goalId: String,
    ) {
        writableStore(budgetId)?.delete(goalId, SavingsGoal.TYPE)
    }

    suspend fun saveDepositTerms(
        budgetId: String,
        terms: DepositTerms,
    ): Boolean = writableStore(budgetId)?.save(terms) != null

    suspend fun deleteDepositTerms(
        budgetId: String,
        id: String,
    ): Boolean = writableStore(budgetId)?.deleteDepositTerms(id) != null

    suspend fun saveHolding(
        budgetId: String,
        holding: Holding,
    ): Boolean = writableStore(budgetId)?.save(holding) != null

    suspend fun deleteHolding(
        budgetId: String,
        id: String,
    ): Boolean = writableStore(budgetId)?.deleteHolding(id) != null

    suspend fun saveDebtTerms(
        budgetId: String,
        terms: DebtTerms,
    ) {
        writableStore(budgetId)?.save(terms)
    }

    suspend fun saveCustomReport(
        budgetId: String,
        report: CustomReport,
    ): Boolean {
        val store = writableStore(budgetId) ?: return false
        store.save(report)
        return true
    }

    suspend fun deleteCustomReport(
        budgetId: String,
        id: String,
    ): Boolean {
        val store = writableStore(budgetId) ?: return false
        store.deleteCustomReport(id)
        return true
    }

    suspend fun saveSearch(
        budgetId: String,
        search: SavedSearch,
    ): Boolean = writableStore(budgetId)?.save(search) != null

    suspend fun deleteSavedSearch(
        budgetId: String,
        id: String,
    ): Boolean {
        val store = writableStore(budgetId) ?: return false
        store.deleteSavedSearch(id)
        return true
    }

    suspend fun saveTransactionTemplate(
        budgetId: String,
        template: TransactionTemplate,
    ): Boolean = writableStore(budgetId)?.save(template) != null

    suspend fun deleteTransactionTemplate(
        budgetId: String,
        id: String,
    ): Boolean = writableStore(budgetId)?.deleteTransactionTemplate(id) != null

    suspend fun savePaySchedule(
        budgetId: String,
        pay: PaySchedule,
    ): Boolean = writableStore(budgetId)?.save(pay) != null

    suspend fun deletePaySchedule(budgetId: String): Boolean = writableStore(budgetId)?.deletePaySchedule() != null

    suspend fun saveRetirementOutlook(
        budgetId: String,
        outlook: RetirementOutlook,
    ): Boolean = writableStore(budgetId)?.save(outlook) != null

    suspend fun savePaymentFormat(
        budgetId: String,
        format: CustomPaymentFormat,
    ): Boolean = writableStore(budgetId)?.save(format) != null

    suspend fun deletePaymentFormat(
        budgetId: String,
        id: String,
    ): Boolean = writableStore(budgetId)?.deletePaymentFormat(id) != null

    /** Every planning and profile record in the budget, or null when its planning store isn't open. */
    suspend fun backupRecords(budgetId: String): List<Triple<String, String, kotlinx.serialization.json.JsonObject>>? =
        planningStore(budgetId)?.backupRecords()

    /** Writes every planning record back from a backup; records already on the device with the same id are replaced. */
    suspend fun restore(
        budgetId: String,
        records: List<Triple<String, String, kotlinx.serialization.json.JsonObject>>,
    ): Int {
        val store = writableStore(budgetId) ?: return 0
        records.forEach { (id, type, body) -> store.put(id, type, body) }
        return records.size
    }

    /** Keeps the state above in step with the open budget's planning records. */
    fun CoroutineScope.observe(budgetId: String) {
        val store = planningStore(budgetId) ?: return
        launch {
            val problem = database()?.let { LastPlanningSync.problem(it, budgetId) }
            if (problem != null && syncStatus == PlanningSyncStatus.WAITING) syncStatus = problem
        }
        launch { store.savingsGoals().collect { savingsGoals = it } }
        launch { store.debtTerms().collect { debtTerms = it } }
        launch { store.depositTerms().collect { depositTerms = it } }
        launch { store.holdings().collect { holdings = it } }
        launch { store.retirementProfiles().collect { retirementProfiles = it } }
        launch { store.reimbursements().collect { reimbursements = it } }
        launch { store.sharedBills().collect { sharedBills = it } }
        launch { store.settings().collect { settings = it } }
        launch { store.jurisdictionPeriods().collect { jurisdictionPeriods = it } }
        launch { store.pensionEstimates().collect { pensionEstimates = it } }
        launch {
            store.accountCurrencies().collect { list ->
                accountCurrencies = list.associate { it.accountId to it.currency }
            }
        }
        launch {
            store.accountKinds().collect { list ->
                accountKinds = list.associate { it.accountId to it.kind }
                accountCardNetworks = list.mapNotNull { choice -> choice.network?.let { choice.accountId to it } }.toMap()
            }
        }
        launch { store.exchangeRates().collect { exchangeRates = it } }
        launch { store.foreignTransactionFees().collect { list -> foreignTransactionFees = list.associateBy { it.accountId } } }
        launch { store.recentCurrencies().collect { recentCurrencies = it } }
        launch { store.deviceNames().collect { list -> deviceNames = list.associate { it.node to it.name } } }
        launch { store.customReports().collect { customReports = it } }
        launch { store.savedSearches().collect { savedSearches = it } }
        launch { store.transactionTemplates().collect { transactionTemplates = it } }
        launch { store.targetSnoozes().collect { targetSnoozes = it } }
        launch { store.accountIcons().collect { list -> accountIcons = list.associate { it.accountId to it.icon } } }
        launch { store.paymentFormats().collect { paymentFormats = it } }
        launch { store.paySchedule().collect { paySchedule = it } }
        launch { store.retirementOutlook().collect { retirementOutlook = it } }
        launch { store.household().collect { household = it } }
        launch { store.maritalStatus().collect { maritalStatus = it } }
        launch {
            store.ukPensionRelief().collect {
                ukPensionRelief = it
                ukPensionReliefBudget = budgetId
            }
        }
        launch { store.spouseBenefit().collect { spouseBenefit = it } }
        launch { store.pendingChanges().collect { pendingChanges = it } }
    }
}

/** What an extension sync failure with HTTP [status] (null when unreachable) means for planning details. */
internal fun extensionFailureStatus(
    status: Int?,
    code: String? = null,
): PlanningSyncStatus =
    when {
        code == "quota_exceeded" -> PlanningSyncStatus.STORAGE_FULL
        status == 401 -> PlanningSyncStatus.SIGN_IN_EXPIRED
        status == 403 -> PlanningSyncStatus.NO_ACCESS
        status == 429 -> PlanningSyncStatus.BUSY
        else -> PlanningSyncStatus.WAITING
    }
