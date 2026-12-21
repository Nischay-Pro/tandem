package app.tandemforactual.android

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import app.tandemforactual.data.database.TandemDatabase
import app.tandemforactual.data.planning.CountingPlan
import app.tandemforactual.data.planning.MonthStart
import app.tandemforactual.data.planning.monthStartOf
import app.tandemforactual.data.store.AccountBalancesWidgetSummary
import app.tandemforactual.data.store.AppPreferencesStore
import app.tandemforactual.data.store.BudgetWidgetSummary
import app.tandemforactual.data.store.CategoryWidgetSummary
import app.tandemforactual.data.store.LocalBudgetRepository
import app.tandemforactual.data.store.MonthlySpendingWidgetSummary
import app.tandemforactual.data.store.NetWorthWidgetSummary
import app.tandemforactual.data.store.ReadingOnly
import app.tandemforactual.data.store.UpcomingBillsWidgetSummary
import app.tandemforactual.data.store.accountBalancesWidgetSummary
import app.tandemforactual.data.store.budgetWidgetSummary
import app.tandemforactual.data.store.categoryWidgetSummary
import app.tandemforactual.data.store.monthlySpendingWidgetSummary
import app.tandemforactual.data.store.netWorthWidgetSummary
import app.tandemforactual.data.store.sharedBudgetId
import app.tandemforactual.data.store.upcomingBillsWidgetSummary
import app.tandemforactual.ui.core.session.planning.StoredCountingPlans
import java.time.LocalDate
import java.time.ZonedDateTime
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/** Draws every widget that shows budget amounts from the budget on this device; nothing here uses the network. */
internal object TandemWidgets {
    private val dateActions =
        setOf(
            ACTION_MONTH_CHANGED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
        )
    private val budgetProviders = listOf(BudgetWidget::class.java, BudgetCoverWidget::class.java)
    private val categoryProviders = listOf(CategoryWidget::class.java, CategoryCoverWidget::class.java)
    private val netWorthProviders = listOf(NetWorthWidget::class.java)
    private val billsProviders = listOf(UpcomingBillsWidget::class.java)
    private val spendingProviders = listOf(MonthlySpendingWidget::class.java)
    private val accountsProviders = listOf(AccountBalancesWidget::class.java)
    internal val monthlyProviders = budgetProviders + categoryProviders + billsProviders + spendingProviders
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    fun refreshesOnAction(action: String?): Boolean = action in dateActions

    /** The next local midnight a month begins: Actual's calendar month or the next month-start period, whichever comes first. */
    fun nextMonthStart(
        now: ZonedDateTime,
        monthStart: MonthStart,
    ): ZonedDateTime {
        val today = now.toLocalDate()
        val calendar = today.withDayOfMonth(1).plusMonths(1)
        return minOf(calendar, LocalDate.parse(monthStart.nextStartAfter(today.toString()))).atStartOfDay(now.zone)
    }

    /** Redraws every widget, after a sync or when the app leaves the screen. */
    fun refresh(context: Context) {
        val appContext = context.applicationContext
        scope.launch { render(appContext, null) }
    }

    /** Redraws [widgetIds], or every widget when null, while a broadcast stays alive for it. */
    fun update(
        context: Context,
        pending: BroadcastReceiver.PendingResult,
        widgetIds: IntArray?,
    ) {
        val appContext = context.applicationContext
        scope.launch {
            try {
                render(appContext, widgetIds)
            } finally {
                pending.finish()
            }
        }
    }

    /** Stops the month-change alarm once the last widget that changes with the month is removed. */
    fun cancelMonthChangeIfUnused(context: Context) {
        val appContext = context.applicationContext
        val manager = AppWidgetManager.getInstance(appContext)
        if (ids(appContext, manager, monthlyProviders, null).isEmpty()) {
            appContext.getSystemService(AlarmManager::class.java)?.cancel(monthChangeIntent(appContext))
        }
    }

    private suspend fun render(
        context: Context,
        only: IntArray?,
    ) {
        val manager = AppWidgetManager.getInstance(context)
        val budgetIds = ids(context, manager, budgetProviders, only)
        val categoryIds = ids(context, manager, categoryProviders, only)
        val netWorthIds = ids(context, manager, netWorthProviders, only)
        val billsIds = ids(context, manager, billsProviders, only)
        val spendingIds = ids(context, manager, spendingProviders, only)
        val accountsIds = ids(context, manager, accountsProviders, only)
        if (listOf(budgetIds, categoryIds, netWorthIds, billsIds, spendingIds, accountsIds).all { it.isEmpty() }) return
        val choices = categoryIds.associateWith { WidgetSettings.categories(context, it) }
        val accountChoices = accountsIds.associateWith { WidgetSettings.accounts(context, it) }
        val wanted = WidgetsWanted(budgetIds.isNotEmpty(), netWorthIds.isNotEmpty(), billsIds.isNotEmpty(), spendingIds.isNotEmpty())
        val data = runCatching { readWidgetData(context, wanted, choices, accountChoices) }.getOrNull()
        budgetIds.forEach { manager.updateAppWidget(it, budgetWidgetViews(context, manager, it, data?.budget)) }
        categoryIds.forEach { manager.updateAppWidget(it, categoryWidgetViews(context, manager, it, data?.categories?.get(it))) }
        netWorthIds.forEach { manager.updateAppWidget(it, netWorthWidgetViews(context, manager, it, data?.netWorth)) }
        billsIds.forEach { manager.updateAppWidget(it, upcomingBillsWidgetViews(context, manager, it, data?.bills)) }
        spendingIds.forEach { manager.updateAppWidget(it, monthlySpendingWidgetViews(context, manager, it, data?.spending)) }
        accountsIds.forEach { manager.updateAppWidget(it, accountBalancesWidgetViews(context, manager, it, data?.accounts?.get(it))) }
        scheduleMonthChange(context, data?.monthStart ?: monthStartOf(emptyMap()))
    }

    private class WidgetData(
        val budget: BudgetWidgetSummary?,
        val categories: Map<Int, CategoryWidgetSummary?>,
        val netWorth: NetWorthWidgetSummary?,
        val bills: UpcomingBillsWidgetSummary?,
        val spending: MonthlySpendingWidgetSummary?,
        val accounts: Map<Int, AccountBalancesWidgetSummary?>,
        val monthStart: MonthStart,
    )

    private class WidgetsWanted(
        val budget: Boolean,
        val netWorth: Boolean,
        val bills: Boolean,
        val spending: Boolean,
    )

    private suspend fun readWidgetData(
        context: Context,
        wanted: WidgetsWanted,
        categoryChoices: Map<Int, List<String>>,
        accountChoices: Map<Int, List<String>>,
    ): WidgetData {
        val database = TandemProcess.database(context)
        return withWidgetBudgetDatabase(context, database, AppPreferencesStore(database).read()) { budgetDatabase, preferences ->
            val repository = widgetRepository(budgetDatabase)
            val today = LocalDate.now().toString()
            val plan = if (wanted.netWorth || wanted.spending) widgetCountingPlan(context, budgetDatabase, preferences) else null
            val budget = if (wanted.budget) budgetWidgetSummary(repository, preferences, today) else null
            val categories = categoryChoices.mapValues { (_, ids) -> categoryWidgetSummary(repository, preferences, today, ids) }
            val netWorth = plan?.takeIf { wanted.netWorth }?.let { netWorthWidgetSummary(repository, preferences, today, it) }
            val bills = if (wanted.bills) upcomingBillsWidgetSummary(repository, preferences, today) else null
            val spending = plan?.takeIf { wanted.spending }?.let { monthlySpendingWidgetSummary(repository, preferences, today, it) }
            val accounts = accountChoices.mapValues { (_, ids) -> accountBalancesWidgetSummary(repository, preferences, today, ids) }
            WidgetData(budget, categories, netWorth, bills, spending, accounts, monthStartOf(preferences))
        }
    }

    /** Reads the budget widgets show, opening an opted-in encrypted budget and closing it again afterwards. */
    suspend fun <T> withWidgetBudget(
        context: Context,
        database: TandemDatabase,
        stored: Map<String, String>,
        read: suspend (LocalBudgetRepository, Map<String, String>) -> T,
    ): T =
        withWidgetBudgetDatabase(
            context,
            database,
            stored,
        ) { budgetDatabase, preferences -> read(widgetRepository(budgetDatabase), preferences) }

    internal fun widgetPreferences(
        stored: Map<String, String>,
        vaultOpen: Boolean,
    ): Map<String, String> = if (vaultOpen) stored - "selectedBudgetEncrypted" else stored

    /** The encrypted budget and kept password widgets may open, only once widget amounts are on; otherwise widgets say Locked. */
    internal fun widgetVaultKey(
        preferences: Map<String, String>,
        keptPassword: (budgetId: String) -> String?,
    ): Pair<String, String>? {
        val allowed = preferences["selectedBudgetEncrypted"] == "true" && preferences["encryptedWidgetAmounts"] == "true"
        val budgetId = if (allowed) sharedBudgetId(preferences) else null
        return budgetId?.let { id -> keptPassword(id)?.let { id to it } }
    }

    private fun scheduleMonthChange(
        context: Context,
        monthStart: MonthStart,
    ) {
        val alarms = context.getSystemService(AlarmManager::class.java) ?: return
        val at = nextMonthStart(ZonedDateTime.now(), monthStart).toInstant().toEpochMilli()
        alarms.set(AlarmManager.RTC, at, monthChangeIntent(context))
    }
}

/** The same as [TandemWidgets.withWidgetBudget], handing over the budget's own database, which also holds its planning records. */
private suspend fun <T> withWidgetBudgetDatabase(
    context: Context,
    database: TandemDatabase,
    stored: Map<String, String>,
    read: suspend (TandemDatabase, Map<String, String>) -> T,
): T {
    val vault = readableVault(context, stored)
    try {
        return read(vault ?: database, TandemWidgets.widgetPreferences(stored, vaultOpen = vault != null))
    } finally {
        vault?.close()
    }
}

private fun widgetRepository(database: TandemDatabase) =
    LocalBudgetRepository(database, writeLock = ReadingOnly) {
        System.currentTimeMillis()
    }

/** How the budget counts its totals, so widgets show the same net worth and spending as the app. */
private suspend fun widgetCountingPlan(
    context: Context,
    budgetDatabase: TandemDatabase,
    preferences: Map<String, String>,
): CountingPlan =
    StoredCountingPlans.read(
        budgetDatabase,
        AndroidDeviceCredentialStore(context, PLANNING_KEY_STORE),
        sharedBudgetId(preferences).orEmpty(),
        preferences,
    )

private const val ACTION_MONTH_CHANGED = "app.tandemforactual.android.WIDGET_MONTH_CHANGED"

private suspend fun readableVault(
    context: Context,
    preferences: Map<String, String>,
): TandemDatabase? {
    val (budgetId, password) = TandemWidgets.widgetVaultKey(preferences) { backgroundBudgetPassword(context, it) } ?: return null
    return runCatching { AndroidEncryptedBudgetVault(context).open(budgetId, password) }.getOrNull()
}

private fun ids(
    context: Context,
    manager: AppWidgetManager,
    providers: List<Class<*>>,
    only: IntArray?,
): List<Int> =
    providers
        .flatMap { manager.getAppWidgetIds(ComponentName(context, it)).asList() }
        .filter { only == null || it in only }

private fun monthChangeIntent(context: Context): PendingIntent =
    PendingIntent.getBroadcast(
        context,
        0,
        Intent(context, BudgetWidget::class.java).setAction(ACTION_MONTH_CHANGED),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )
