package app.tandemforactual.data.planning

import app.tandemforactual.data.actual.UndoResult
import app.tandemforactual.data.actual.civilFromDays
import app.tandemforactual.data.regions.global.retirement.MaritalStatus
import app.tandemforactual.data.store.UnlockedWriteLock
import app.tandemforactual.data.store.WriteLock
import app.tandemforactual.data.store.requireWritable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject

/**
 * Reads and writes one budget's planning records. Writes become per-field messages sealed with the budget's planning
 * key, which [PlanningSync] exchanges with other devices; [writeLock] guards writes.
 */
class PlanningStore(
    private val dao: PlanningRecordDao,
    private val budgetId: String,
    private val currentCipher: () -> PlanningCipher,
    private val localYearAt: (Long) -> Int,
    private val writeLock: WriteLock,
    private val now: () -> Long,
) {
    constructor(
        dao: PlanningRecordDao,
        budgetId: String,
        cipher: PlanningCipher,
        writeLock: WriteLock = UnlockedWriteLock,
        now: () -> Long,
    ) : this(dao, budgetId, { cipher }, { utcYearAt(it) }, writeLock, now)

    /** Read on every use, so records stay readable after this device adopts a key shared by another device. */
    private val cipher: PlanningCipher get() = currentCipher()

    private val log = PlanningLog(dao, budgetId, now = now)

    private fun open(record: PlanningRecordEntity): JsonObject =
        Json
            .parseToJsonElement(
                cipher
                    .open(record.iv, record.ciphertext, PlanningCipher.recordIdentity(record.budgetId, record.recordId, record.recordType))
                    .decodeToString(),
            ).jsonObject

    /** Records of one type. A record this key can't open is left out rather than shown wrongly. */
    fun observe(recordType: String): Flow<List<Pair<String, JsonObject>>> =
        dao.observe(budgetId, recordType).map { records ->
            records.mapNotNull { record -> runCatching { record.recordId to open(record) }.getOrNull() }
        }

    /** One live record's body, or null when it is missing, deleted or sealed with a key this device doesn't hold. */
    suspend fun find(recordId: String): JsonObject? =
        dao.find(budgetId, recordId)?.takeIf { !it.deleted }?.let { record -> runCatching { open(record) }.getOrNull() }

    /**
     * Every live planning record as id, type and body, for a backup; records this key can't open are left out, and so
     * are receipt photos when the budget leaves them out of backups.
     */
    suspend fun backupRecords(): List<Triple<String, String, JsonObject>> =
        dao
            .all(budgetId)
            .filter { !it.deleted && isBackedUp(it.recordType) }
            .mapNotNull { record -> runCatching { Triple(record.recordId, record.recordType, open(record)) }.getOrNull() }
            .let(ReceiptPhotos::forBackup)
            .sortedWith(compareBy({ it.second }, { it.first }))

    suspend fun put(
        recordId: String,
        recordType: String,
        body: JsonObject,
    ) = write(recordId, recordType, body, deleted = false)

    suspend fun delete(
        recordId: String,
        recordType: String,
    ) = write(recordId, recordType, JsonObject(emptyMap()), deleted = true)

    /** Records the fields that changed as messages stamped with this budget's clock, then rebuilds the record from them. */
    private suspend fun write(
        recordId: String,
        recordType: String,
        body: JsonObject,
        deleted: Boolean,
    ) {
        writeLock.requireWritable(budgetId)
        log.write(cipher, recordType, recordId, body, deleted)
    }

    /** Where this device's planning changes stand now; [undoSince] takes back everything saved after it. */
    suspend fun changeMark(): String = log.mark().toString()

    /** Undoes this device's changes after [mark] by writing the earlier values as new, synced changes. */
    suspend fun undoSince(mark: String): UndoResult {
        writeLock.requireWritable(budgetId)
        return log.undoSince(cipher, mark)
    }

    /** The newest planning changes from every device, as Change history shows them. */
    suspend fun history(limit: Int): PlanningHistory = PlanningHistory(log.mark().node, log.history(cipher, limit))

    /** Undoes one change set from [history], the way undoing a budget change does. */
    suspend fun undo(changeId: String): UndoResult {
        writeLock.requireWritable(budgetId)
        return log.undo(cipher, changeId)
    }

    /** Records with changes extension sync hasn't stored yet. */
    fun pendingChanges(): Flow<List<PendingPlanningChange>> =
        combine(dao.observePending(budgetId), dao.observeRecordIds(budgetId)) { rows, _ ->
            rows.groupBy { it.recordId }.map { (recordId, cells) ->
                PendingPlanningChange(cells.first().recordType, recordId, cells.map { it.field }.filter { it != TOMBSTONE }, find(recordId))
            }
        }

    fun savingsGoals(): Flow<List<SavingsGoal>> =
        observe(SavingsGoal.TYPE).map { list -> list.map { (id, body) -> SavingsGoal.fromJson(id, body) } }

    fun debtTerms(): Flow<List<DebtTerms>> = observe(DebtTerms.TYPE).map { list -> list.map { (id, body) -> DebtTerms.fromJson(id, body) } }

    suspend fun save(goal: SavingsGoal) = put(goal.id, SavingsGoal.TYPE, goal.toJson())

    suspend fun save(terms: DebtTerms) = put(terms.id, DebtTerms.TYPE, terms.toJson())

    fun retirementProfiles(): Flow<List<RetirementProfile>> =
        dao.observe(budgetId, RetirementProfile.TYPE).map { records ->
            records.mapNotNull { record ->
                val savedYear = savedYear(record.updatedAtEpochMs, localYearAt)
                runCatching { RetirementProfile.fromJson(record.recordId, open(record), savedYear) }.getOrNull()
            }
        }

    /** The settings record, with checkup findings marked as fine on any device added to its own list. */
    fun settings(): Flow<PlanningSettings> =
        combine(observe(PlanningSettings.TYPE), observe(IgnoredCheck.TYPE)) { settings, checks ->
            val saved = settings.firstOrNull()?.let { PlanningSettings.fromJson(it.second) } ?: PlanningSettings()
            saved.copy(ignoredChecks = (saved.ignoredChecks + checks.mapNotNull { IgnoredCheck.fromJson(it.second) }).distinct())
        }

    suspend fun ignoreChecks(keys: List<String>) =
        keys.distinct().forEach {
            put(IgnoredCheck.id(it), IgnoredCheck.TYPE, IgnoredCheck.toJson(it))
        }

    suspend fun save(settings: PlanningSettings) = put(PlanningSettings.ID, PlanningSettings.TYPE, settings.toJson())

    suspend fun deleteRetirementProfile(planId: String) = delete(planId, RetirementProfile.TYPE)

    fun reimbursements(): Flow<List<Reimbursement>> =
        observe(Reimbursement.TYPE).map { list -> list.map { (id, body) -> Reimbursement.fromJson(id, body) } }

    suspend fun save(reimbursement: Reimbursement) = put(reimbursement.transactionId, Reimbursement.TYPE, reimbursement.toJson())

    suspend fun deleteReimbursement(transactionId: String) = delete(transactionId, Reimbursement.TYPE)

    fun sharedBills(): Flow<List<SharedBill>> =
        observe(SharedBill.TYPE).map { list -> list.map { (id, body) -> SharedBill.fromJson(id, body) } }

    suspend fun save(bill: SharedBill) = put(bill.id, SharedBill.TYPE, bill.toJson())

    suspend fun deleteSharedBill(id: String) = delete(id, SharedBill.TYPE)

    suspend fun save(profile: RetirementProfile) = put(profile.planId, RetirementProfile.TYPE, profile.toJson())

    fun jurisdictionPeriods(): Flow<List<JurisdictionPeriod>> =
        observe(JurisdictionPeriod.TYPE).map { list -> list.mapNotNull { (id, body) -> JurisdictionPeriod.fromJson(id, body) } }

    suspend fun save(period: JurisdictionPeriod) = put(period.id, JurisdictionPeriod.TYPE, period.toJson())

    suspend fun deleteJurisdictionPeriod(id: String) = delete(id, JurisdictionPeriod.TYPE)

    fun pensionEstimates(): Flow<List<PensionEstimate>> =
        observe(PensionEstimate.TYPE).map { list -> list.mapNotNull { (id, body) -> PensionEstimate.fromJson(id, body) } }

    suspend fun save(estimate: PensionEstimate) = put(estimate.pensionId, PensionEstimate.TYPE, estimate.toJson())

    suspend fun deletePensionEstimate(pensionId: String) = delete(pensionId, PensionEstimate.TYPE)

    fun spouseBenefit(): Flow<SpouseBenefit?> =
        observe(SpouseBenefit.TYPE).map { list -> list.firstNotNullOfOrNull { SpouseBenefit.fromJson(it.second) } }

    suspend fun save(spouse: SpouseBenefit) = put(SpouseBenefit.ID, SpouseBenefit.TYPE, spouse.toJson())

    suspend fun deleteSpouseBenefit() = delete(SpouseBenefit.ID, SpouseBenefit.TYPE)

    fun ukPensionRelief(): Flow<UkPensionPayees?> =
        observe(UkPensionPayees.TYPE).map { list -> list.firstOrNull()?.let { UkPensionPayees.fromJson(it.second) } }

    suspend fun save(relief: UkPensionPayees) = put(UkPensionPayees.ID, UkPensionPayees.TYPE, relief.toJson())

    fun accountCurrencies(): Flow<List<AccountCurrency>> =
        observe(AccountCurrency.TYPE).map { list -> list.map { (_, body) -> AccountCurrency.fromJson(body) } }

    /** A blank currency clears it, so the account goes back to the budget's own currency. */
    suspend fun save(currency: AccountCurrency) =
        if (currency.currency.isBlank()) {
            delete(currency.id, AccountCurrency.TYPE)
        } else {
            put(currency.id, AccountCurrency.TYPE, currency.toJson())
        }

    fun accountKinds(): Flow<List<AccountKindChoice>> =
        observe(AccountKindChoice.TYPE).map { list -> list.mapNotNull { (_, body) -> AccountKindChoice.fromJson(body) } }

    suspend fun save(choice: AccountKindChoice) = put(choice.id, AccountKindChoice.TYPE, choice.toJson())

    suspend fun deleteAccountKind(accountId: String) = delete(AccountKindChoice.id(accountId), AccountKindChoice.TYPE)

    fun exchangeRates(): Flow<List<ExchangeRate>> =
        observe(ExchangeRate.TYPE).map { list -> list.map { (id, body) -> ExchangeRate.fromJson(id, body) } }

    suspend fun save(rate: ExchangeRate) = put(rate.id, ExchangeRate.TYPE, rate.toJson())

    suspend fun deleteExchangeRate(rate: ExchangeRate) = delete(rate.id, ExchangeRate.TYPE)

    fun deviceNames(): Flow<List<DeviceName>> = observe(DeviceName.TYPE).map { list -> list.map { (_, body) -> DeviceName.fromJson(body) } }

    suspend fun save(name: DeviceName) = put(name.id, DeviceName.TYPE, name.toJson())

    fun customReports(): Flow<List<CustomReport>> =
        observe(CustomReport.TYPE).map { list ->
            list.map { (id, body) -> CustomReport.fromJson(id, body) }.sortedBy { it.name.lowercase() }
        }

    suspend fun save(report: CustomReport) = put(report.id, CustomReport.TYPE, report.toJson())

    suspend fun deleteCustomReport(id: String) = delete(id, CustomReport.TYPE)

    fun savedSearches(): Flow<List<SavedSearch>> =
        observe(SavedSearch.TYPE).map { list -> list.map { (id, body) -> SavedSearch.fromJson(id, body) }.sortedBy { it.name.lowercase() } }

    suspend fun save(search: SavedSearch) = put(search.id, SavedSearch.TYPE, search.toJson())

    suspend fun deleteSavedSearch(id: String) = delete(id, SavedSearch.TYPE)

    fun transactionTemplates(): Flow<List<TransactionTemplate>> =
        observe(TransactionTemplate.TYPE).map { list ->
            list.mapNotNull { (id, body) -> TransactionTemplate.fromJson(id, body) }.sortedBy { it.payeeName.lowercase() }
        }

    suspend fun save(template: TransactionTemplate) = put(template.id, TransactionTemplate.TYPE, template.toJson())

    suspend fun deleteTransactionTemplate(id: String) = delete(id, TransactionTemplate.TYPE)

    fun targetSnoozes(): Flow<List<TargetSnooze>> =
        observe(TargetSnooze.TYPE).map { list -> list.mapNotNull { (_, body) -> TargetSnooze.fromJson(body) } }

    suspend fun save(snooze: TargetSnooze) = put(snooze.id, TargetSnooze.TYPE, snooze.toJson())

    suspend fun deleteTargetSnooze(categoryId: String) = delete(TargetSnooze.id(categoryId), TargetSnooze.TYPE)

    fun accountIcons(): Flow<List<AccountIconChoice>> =
        observe(AccountIconChoice.TYPE).map { list -> list.mapNotNull { (_, body) -> AccountIconChoice.fromJson(body) } }

    suspend fun save(choice: AccountIconChoice) = put(choice.id, AccountIconChoice.TYPE, choice.toJson())

    suspend fun deleteAccountIcon(accountId: String) = delete(AccountIconChoice.id(accountId), AccountIconChoice.TYPE)

    /** The accounts whose bank sync reverses each amount. */
    fun bankSyncSignFlips(): Flow<Set<String>> =
        observe(BankSyncSignFlip.TYPE).map { list -> list.mapNotNull { (_, body) -> BankSyncSignFlip.fromJson(body)?.accountId }.toSet() }

    suspend fun setBankSyncSignFlip(
        accountId: String,
        flip: Boolean,
    ) {
        val flipped = BankSyncSignFlip(accountId)
        if (flip) put(flipped.id, BankSyncSignFlip.TYPE, flipped.toJson()) else delete(flipped.id, BankSyncSignFlip.TYPE)
    }

    fun depositTerms(): Flow<List<DepositTerms>> =
        observe(DepositTerms.TYPE).map { list -> list.map { (id, body) -> DepositTerms.fromJson(id, body) } }

    suspend fun save(terms: DepositTerms) = put(terms.id, DepositTerms.TYPE, terms.toJson())

    suspend fun deleteDepositTerms(id: String) = delete(id, DepositTerms.TYPE)

    fun holdings(): Flow<List<Holding>> =
        observe(Holding.TYPE).map { list -> list.map { (id, body) -> Holding.fromJson(id, body) }.sortedBy { it.name.lowercase() } }

    suspend fun save(holding: Holding) = put(holding.id, Holding.TYPE, holding.toJson())

    suspend fun deleteHolding(id: String) = delete(id, Holding.TYPE)

    fun paymentFormats(): Flow<List<CustomPaymentFormat>> =
        observe(CustomPaymentFormat.TYPE).map { list ->
            list.map { (id, body) -> CustomPaymentFormat.fromJson(id, body) }.sortedBy { it.name.lowercase() }
        }

    suspend fun save(format: CustomPaymentFormat) = put(format.id, CustomPaymentFormat.TYPE, format.toJson())

    suspend fun deletePaymentFormat(id: String) = delete(id, CustomPaymentFormat.TYPE)

    fun paySchedule(): Flow<PaySchedule?> =
        observe(PaySchedule.TYPE).map { list ->
            list.firstNotNullOfOrNull {
                PaySchedule.fromJson(it.second)
            }
        }

    suspend fun save(pay: PaySchedule) = put(PaySchedule.ID, PaySchedule.TYPE, pay.toJson())

    suspend fun deletePaySchedule() = delete(PaySchedule.ID, PaySchedule.TYPE)

    fun retirementOutlook(): Flow<RetirementOutlook?> =
        observe(RetirementOutlook.TYPE).map { list -> list.firstNotNullOfOrNull { RetirementOutlook.fromJson(it.second) } }

    suspend fun save(outlook: RetirementOutlook) = put(RetirementOutlook.ID, RetirementOutlook.TYPE, outlook.toJson())

    fun maritalStatus(): Flow<MaritalStatus?> =
        observe(MaritalStatusRecord.TYPE).map { list -> list.firstNotNullOfOrNull { MaritalStatusRecord.fromJson(it.second) } }

    suspend fun save(status: MaritalStatus) = put(MaritalStatusRecord.ID, MaritalStatusRecord.TYPE, MaritalStatusRecord.toJson(status))

    fun household(): Flow<Household?> = observe(Household.TYPE).map { list -> list.firstOrNull()?.let { Household.fromJson(it.second) } }

    suspend fun save(household: Household) = put(Household.ID, Household.TYPE, household.toJson())

    suspend fun deleteHousehold() = delete(Household.ID, Household.TYPE)

    companion object {
        /** The year a record was last changed, from its newest message; an undated one gives none. */
        internal fun savedYear(
            updatedAtEpochMs: Long,
            yearAt: (Long) -> Int,
        ): Int? = updatedAtEpochMs.takeIf { it > 1_500_000_000_000 }?.let(yearAt)

        internal fun utcYearAt(epochMillis: Long): Int = civilFromDays(epochMillis / 86_400_000).first.toInt()

        /** Planning and profile records are what a planning backup holds; anything else on the device stays out. */
        fun isBackedUp(recordType: String): Boolean = recordType.startsWith("planning.") || recordType.startsWith("profile.")
    }
}
