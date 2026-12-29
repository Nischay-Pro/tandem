package app.tandemforactual.ui.core.watch

import app.tandemforactual.data.actual.ActualDates
import app.tandemforactual.data.database.BudgetRecordEntity
import app.tandemforactual.data.database.TandemDatabase
import app.tandemforactual.data.planning.monthStartOf
import app.tandemforactual.data.store.AppPreferencesStore
import app.tandemforactual.data.store.BudgetDisplaySettings
import app.tandemforactual.data.store.LocalBudgetRepository
import app.tandemforactual.data.store.ReadingOnly
import app.tandemforactual.data.store.WatchMonthCategory
import app.tandemforactual.data.store.WatchSettings
import app.tandemforactual.data.store.WatchSummaryText
import app.tandemforactual.data.store.dailyAllowance
import app.tandemforactual.data.store.findRecords
import app.tandemforactual.data.store.findRecordsByIds
import app.tandemforactual.data.store.queuedBudgetMonth
import app.tandemforactual.data.store.readBudgetDisplaySettings
import app.tandemforactual.data.store.readSyncState
import app.tandemforactual.data.store.sharedBudgetId
import app.tandemforactual.data.store.upcomingBills
import app.tandemforactual.data.store.watchBudgetTag
import app.tandemforactual.data.store.watchMonthCategories
import app.tandemforactual.data.store.watchShownCategories
import app.tandemforactual.ui.core.ACCOUNT_RECORD
import app.tandemforactual.ui.core.AFTER_AMOUNT_SYMBOL_POSITION
import app.tandemforactual.ui.core.CLOSED_FIELD
import app.tandemforactual.ui.core.LAST_TRANSACTION_ACCOUNT_ID_KEY
import app.tandemforactual.ui.core.NAME_FIELD
import app.tandemforactual.ui.core.PAYEE_RECORD
import app.tandemforactual.ui.core.SELECTED_BUDGET_ENCRYPTED_KEY
import app.tandemforactual.ui.core.SELECTED_BUDGET_KEY
import app.tandemforactual.ui.core.TOTAL_BALANCE_FIELD
import app.tandemforactual.ui.core.TO_BUDGET_FIELD
import app.tandemforactual.ui.core.TRANSACTION_RECORD
import app.tandemforactual.ui.core.automation.AutomationAccess
import app.tandemforactual.ui.core.automation.AutomationException
import app.tandemforactual.ui.core.automation.AutomationTarget
import app.tandemforactual.ui.core.format.monthIdOf
import app.tandemforactual.ui.core.format.numberSeparators
import app.tandemforactual.ui.core.format.visibleDecimals
import app.tandemforactual.ui.core.session.REPLACED_BUDGET_ERROR_CODES
import app.tandemforactual.ui.core.state.booleanValue
import app.tandemforactual.ui.core.state.editingLocked
import app.tandemforactual.ui.core.state.longValue
import app.tandemforactual.ui.core.state.recordBody
import app.tandemforactual.ui.core.state.recordName
import app.tandemforactual.ui.core.state.stringValue
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.accounts_no_payee
import app.tandemforactual.ui.generated.resources.header_account
import app.tandemforactual.ui.generated.resources.menu_budget_fallback
import app.tandemforactual.watch.WatchCategory
import app.tandemforactual.watch.WatchChoice
import app.tandemforactual.watch.WatchMoneyFormat
import app.tandemforactual.watch.WatchState
import app.tandemforactual.watch.WatchSummary
import app.tandemforactual.watch.WatchTransaction
import org.jetbrains.compose.resources.getString

private const val RECENT_DAYS = 60

/**
 * What a paired watch shows for the open budget, or null when none is open so the watch clears. An encrypted budget
 * stays locked unless reads are allowed and [openBudget] opens it without asking; hidden amounts are never sent.
 */
suspend fun watchSummary(
    mainDatabase: TandemDatabase,
    preferences: Map<String, String>,
    todayIso: String,
    nowEpochMs: Long,
    openBudget: suspend (AutomationTarget) -> TandemDatabase,
): WatchSummary? {
    val budgetId = sharedBudgetId(preferences) ?: return null
    val settings = WatchSettings.from(preferences)
    val target = AutomationTarget(budgetId, preferences[SELECTED_BUDGET_ENCRYPTED_KEY]?.toBooleanStrictOrNull() == true)
    val tag = AppPreferencesStore(mainDatabase).watchBudgetTag(budgetId)
    val locked =
        WatchSummary(
            version = WatchSummary.VERSION,
            state = WatchState.LOCKED,
            budgetName = preferences[SELECTED_BUDGET_KEY]?.takeIf(String::isNotBlank) ?: getString(Res.string.menu_budget_fallback),
            sentAtEpochMs = nowEpochMs,
            quickAdd = settings.quickAddEnabled && !editingLocked(preferences),
            budgetTag = tag,
        )
    if (target.encrypted && !AutomationAccess.readsAllowed(preferences)) return locked
    val database =
        try {
            openBudget(target)
        } catch (_: AutomationException) {
            return locked
        }
    try {
        val visible =
            visibleSummary(
                LocalBudgetRepository(database, writeLock = ReadingOnly) { nowEpochMs },
                budgetId,
                locked,
                settings,
                preferences,
                todayIso,
            )
        return visible.forPrivacy(preferences)
    } finally {
        if (database !== mainDatabase) database.close()
    }
}

/** Builds a Wear summary from the budget repository already open in Tandem's unlocked foreground session. */
suspend fun watchSummaryFromOpenSession(
    repository: LocalBudgetRepository,
    preferences: Map<String, String>,
    todayIso: String,
    nowEpochMs: Long,
    budgetTag: String? = null,
): WatchSummary? {
    val budgetId = sharedBudgetId(preferences) ?: return null
    val settings = WatchSettings.from(preferences)
    val base =
        WatchSummary(
            version = WatchSummary.VERSION,
            state = WatchState.LOCKED,
            budgetName = preferences[SELECTED_BUDGET_KEY]?.takeIf(String::isNotBlank) ?: getString(Res.string.menu_budget_fallback),
            sentAtEpochMs = nowEpochMs,
            quickAdd = settings.quickAddEnabled && !editingLocked(preferences),
            budgetTag = budgetTag,
        )
    val visible = visibleSummary(repository, budgetId, base, settings, preferences, todayIso)
    return visible.forPrivacy(preferences)
}

/** The names an Apple Watch summary falls back on, in the device language. */
suspend fun watchSummaryText(): WatchSummaryText =
    WatchSummaryText(getString(Res.string.menu_budget_fallback), getString(Res.string.accounts_no_payee))

/** The same summary with every amount and recent transaction left out. */
fun WatchSummary.withoutAmounts(): WatchSummary =
    copy(
        state = WatchState.AMOUNTS_HIDDEN,
        toBudgetMinor = null,
        leftToSpendMinor = null,
        perDayMinor = null,
        categories = categories.map { WatchCategory(it.id, it.name) },
        bills = bills.map { it.copy(amountMinor = null, amountHighMinor = null, approximate = false) },
    )

private suspend fun visibleSummary(
    repository: LocalBudgetRepository,
    budgetId: String,
    base: WatchSummary,
    settings: WatchSettings,
    preferences: Map<String, String>,
    todayIso: String,
): WatchSummary {
    val month = repository.queuedBudgetMonth(budgetId, monthIdOf(todayIso))
    val categories = month?.let(::watchMonthCategories).orEmpty()
    val byId = categories.associateBy { it.id }
    val pinned = watchShownCategories(categories, preferences, budgetId)
    val recent =
        repository
            .findRecords(budgetId, TRANSACTION_RECORD, fromDate = ActualDates.addDays(todayIso, -RECENT_DAYS))
            .filter { it.transfer != true && !it.isParent && it.amountMinor != null }
            .sortedByDescending { it.recordDate }
    val payees = payeeNames(repository, budgetId, recent)
    val noPayee = getString(Res.string.accounts_no_payee)
    val pinnedIds = pinned.map { it.id }.toSet()
    val bills = upcomingBills(repository, budgetId, todayIso)
    val allowance = month?.longValue(TOTAL_BALANCE_FIELD)?.let { dailyAllowance(it, todayIso, monthStartOf(preferences)) }
    return base.copy(
        state = WatchState.VISIBLE,
        // A budget the server no longer has must not read as synced on the watch or tile.
        syncedAtEpochMs =
            repository
                .readSyncState(budgetId)
                ?.takeUnless { it.lastErrorCode in REPLACED_BUDGET_ERROR_CODES }
                ?.lastSyncedAtEpochMs,
        toBudgetMinor = month?.longValue(TO_BUDGET_FIELD),
        leftToSpendMinor = month?.longValue(TOTAL_BALANCE_FIELD),
        perDayMinor = allowance?.perDayMinor,
        daysLeft = allowance?.daysLeft,
        perDayFirst = settings.perDayFirst,
        nextBillOnGlance = settings.nextBillOnGlance,
        categoriesOnGlance = settings.categoriesOnGlance,
        categories = pinned.map { it.toWatch(recent.filter { record -> record.categoryId == it.id }, payees, noPayee) },
        quickCategories =
            recent
                .mapNotNull { it.categoryId?.takeUnless(pinnedIds::contains)?.let(byId::get) }
                .distinctBy { it.id }
                .take(WatchSummary.MAX_CATEGORIES)
                .map { WatchChoice(it.id, it.name) },
        recentPayees = recent.mapNotNull { it.payeeId?.let(payees::get) }.distinct().take(WatchSummary.MAX_CATEGORIES),
        accountName = watchAccount(repository, budgetId, preferences)?.second,
        bills = bills.take(WatchSummary.MAX_BILLS).map { it.toWatch() },
        billsMore = (bills.size - WatchSummary.MAX_BILLS).coerceAtLeast(0),
        money = watchMoneyFormat(repository.readBudgetDisplaySettings(budgetId)),
    )
}

private fun WatchMonthCategory.toWatch(
    transactions: List<BudgetRecordEntity>,
    payees: Map<String, String>,
    noPayee: String,
): WatchCategory =
    WatchCategory(
        id = id,
        name = name,
        budgetedMinor = budgetedMinor,
        spentMinor = spentMinor,
        leftMinor = balanceMinor,
        recent =
            transactions.take(WatchSummary.MAX_RECENT).map {
                WatchTransaction(it.payeeId?.let(payees::get) ?: noPayee, it.amountMinor ?: 0, it.recordDate.orEmpty())
            },
    )

private suspend fun payeeNames(
    repository: LocalBudgetRepository,
    budgetId: String,
    transactions: List<BudgetRecordEntity>,
): Map<String, String> {
    val ids = transactions.mapNotNull { it.payeeId }.distinct()
    return repository
        .findRecordsByIds(budgetId, PAYEE_RECORD, ids)
        .mapNotNull { payee -> payee.recordName()?.let { payee.recordId to it } }
        .toMap()
}

/** The account watch adds go to: the one last used for a new transaction, else the first open account. */
internal suspend fun watchAccount(
    repository: LocalBudgetRepository,
    budgetId: String,
    preferences: Map<String, String>,
): Pair<String, String>? {
    val open =
        repository
            .findRecords(budgetId, ACCOUNT_RECORD)
            .filterNot { it.recordBody()?.booleanValue(CLOSED_FIELD) == true }
    val account = open.firstOrNull { it.recordId == preferences[LAST_TRANSACTION_ACCOUNT_ID_KEY] } ?: open.firstOrNull()
    account ?: return null
    return account.recordId to
        (account.recordName() ?: account.recordBody()?.stringValue(NAME_FIELD) ?: getString(Res.string.header_account))
}

/** The budget's symbol, separators and decimals, as the phone writes them. */
internal fun watchMoneyFormat(settings: BudgetDisplaySettings?): WatchMoneyFormat {
    val separators = settings.numberSeparators()
    return WatchMoneyFormat(
        symbol = settings?.currencySymbol.orEmpty(),
        symbolAfter = settings?.currencySymbolPosition == AFTER_AMOUNT_SYMBOL_POSITION,
        space = settings?.currencySpaceBetweenAmountAndSymbol == true,
        fractionDigits = settings?.visibleDecimals()?.coerceIn(0, 2) ?: 2,
        group = separators.grouping.toString(),
        decimal = separators.decimal.toString(),
        secondaryGroup = separators.secondaryGroupingSize,
    )
}
