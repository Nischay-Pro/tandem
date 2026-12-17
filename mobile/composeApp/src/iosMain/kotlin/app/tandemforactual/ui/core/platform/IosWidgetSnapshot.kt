package app.tandemforactual.ui.core.platform

import app.tandemforactual.data.database.TandemDatabase
import app.tandemforactual.data.store.AppPreferencesStore
import app.tandemforactual.data.store.LocalBudgetRepository
import app.tandemforactual.data.store.ReadingOnly
import app.tandemforactual.data.store.WidgetSnapshotText
import app.tandemforactual.data.store.sharedBudgetId
import app.tandemforactual.data.store.widgetSnapshotJson
import app.tandemforactual.ui.core.ENCRYPTED_WIDGET_AMOUNTS_KEY
import app.tandemforactual.ui.core.SELECTED_BUDGET_ENCRYPTED_KEY
import app.tandemforactual.ui.core.format.formatBudgetCurrency
import app.tandemforactual.ui.core.format.platformTodayIsoDate
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.accounts_net_worth_missing_rates
import app.tandemforactual.ui.generated.resources.menu_budget_fallback
import app.tandemforactual.ui.generated.resources.widget_category_over
import app.tandemforactual.ui.generated.resources.widget_saved_this_month
import app.tandemforactual.ui.generated.resources.widget_spent_less
import app.tandemforactual.ui.generated.resources.widget_spent_more
import app.tandemforactual.ui.generated.resources.widget_spent_this_month
import kotlin.time.Clock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.getString

/** Swift saves this summary to the App Group for Tandem's widgets after a sync and when the app leaves the screen. */
fun readIosWidgetSnapshot(completion: (String?) -> Unit) {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    scope.launch {
        val json =
            runCatching {
                val database = iosTandemDatabase
                val preferences = AppPreferencesStore(database).read()
                val vault = readableVault(preferences)
                try {
                    val budgetDatabase = vault ?: database
                    widgetSnapshotJson(
                        LocalBudgetRepository(budgetDatabase, writeLock = ReadingOnly) { Clock.System.now().toEpochMilliseconds() },
                        if (vault == null) preferences else preferences - SELECTED_BUDGET_ENCRYPTED_KEY,
                        platformTodayIsoDate(),
                        iosCountingPlan(budgetDatabase, sharedBudgetId(preferences).orEmpty(), preferences),
                        widgetSnapshotText(),
                        ::formatBudgetCurrency,
                    )
                } finally {
                    vault?.close()
                }
            }.getOrNull()
        runCatching { completion(json) }
        scope.cancel()
    }
}

private suspend fun widgetSnapshotText() =
    WidgetSnapshotText(
        budget = getString(Res.string.menu_budget_fallback),
        savedThisMonth = getString(Res.string.widget_saved_this_month),
        spentThisMonth = getString(Res.string.widget_spent_this_month),
        moreThanLastMonth = { getString(Res.string.widget_spent_more, it) },
        lessThanLastMonth = { getString(Res.string.widget_spent_less, it) },
        over = { getString(Res.string.widget_category_over, it) },
        missingRates = { getString(Res.string.accounts_net_worth_missing_rates, it) },
    )

/** An encrypted budget's vault, opened only when the person turned on widget amounts and its password is kept; otherwise Locked. */
private suspend fun readableVault(preferences: Map<String, String>): TandemDatabase? {
    if (preferences[SELECTED_BUDGET_ENCRYPTED_KEY]?.toBooleanStrictOrNull() != true ||
        preferences[ENCRYPTED_WIDGET_AMOUNTS_KEY]?.toBooleanStrictOrNull() != true
    ) {
        return null
    }
    val budgetId = sharedBudgetId(preferences) ?: return null
    return iosReadablePassword(budgetId)?.let { IosEncryptedBudgetVault().open(budgetId, it) }
}
