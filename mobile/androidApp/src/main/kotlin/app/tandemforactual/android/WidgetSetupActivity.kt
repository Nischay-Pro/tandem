package app.tandemforactual.android

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.lifecycleScope
import app.tandemforactual.data.database.databaseProblem
import app.tandemforactual.data.store.AppPreferencesStore
import app.tandemforactual.data.store.LocalBudgetRepository
import app.tandemforactual.data.store.WidgetAccount
import app.tandemforactual.data.store.WidgetCategory
import app.tandemforactual.data.store.widgetAccountChoices
import app.tandemforactual.data.store.widgetCategoryChoices
import app.tandemforactual.ui.feature.widgets.WidgetSetupContent
import app.tandemforactual.ui.feature.widgets.WidgetSetupOption
import app.tandemforactual.ui.feature.widgets.WidgetSetupScreen
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Lets someone pick what a newly placed or reconfigured widget shows, from the budget already on this device. */
class WidgetSetupActivity : ComponentActivity() {
    private var widgetId = AppWidgetManager.INVALID_APPWIDGET_ID
    private var preferences by mutableStateOf<Map<String, String>>(emptyMap())
    private var content by mutableStateOf<WidgetSetupContent?>(null)
    private var accounts: List<WidgetAccount> = emptyList()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        applyAppSwitcherPrivacy(true)
        widgetId = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
        setResult(RESULT_CANCELED, resultIntent())
        val provider = AppWidgetManager.getInstance(this).getAppWidgetInfo(widgetId)?.provider
        if (provider?.packageName != packageName) return finish()
        // The app itself says why; there is nothing here to choose from until then.
        if (databaseProblem(getDatabasePath("tandem.db").path) != null) return finish()
        val kind =
            when {
                QuickAddWidget.isQuickAdd(this, widgetId) -> SetupKind.QUICK_ADD
                provider == ComponentName(this, AccountBalancesWidget::class.java) -> SetupKind.ACCOUNTS
                else -> SetupKind.CATEGORIES
            }
        lifecycleScope.launch {
            val loaded = withContext(Dispatchers.IO) { load(kind) }
            preferences = loaded.first
            content = loaded.second
            applyAppSwitcherPrivacy(hidesInAppSwitcher(loaded.first))
        }
        setContent {
            content?.let { setup ->
                WidgetSetupScreen(preferences, setup, onClose = ::finish) { chosen -> save(kind, chosen) }
            }
        }
    }

    private suspend fun load(kind: SetupKind): Pair<Map<String, String>, WidgetSetupContent> {
        val database = TandemProcess.database(applicationContext)
        val saved = runCatching { AppPreferencesStore(database).read() }.getOrDefault(emptyMap())
        val setup =
            TandemWidgets.withWidgetBudget(applicationContext, database, saved) { repository, preferences ->
                content(kind, repository, preferences)
            }
        return saved to setup
    }

    private suspend fun content(
        kind: SetupKind,
        repository: LocalBudgetRepository,
        preferences: Map<String, String>,
    ): WidgetSetupContent =
        when (kind) {
            SetupKind.QUICK_ADD -> {
                accounts = runCatching { widgetAccountChoices(repository, preferences) }.getOrNull().orEmpty()
                quickAddContent(this, accounts, WidgetSettings.account(this, widgetId))
            }

            SetupKind.ACCOUNTS -> {
                val choices = runCatching { widgetAccountChoices(repository, preferences) }.getOrNull()
                accountsContent(this, choices, WidgetSettings.accounts(this, widgetId))
            }

            else -> {
                val categories = runCatching { widgetCategoryChoices(repository, preferences, LocalDate.now().toString()) }.getOrNull()
                categoryContent(this, categories, WidgetSettings.categories(this, widgetId))
            }
        }

    private fun save(
        kind: SetupKind,
        chosen: List<String>,
    ) {
        when (kind) {
            SetupKind.QUICK_ADD -> {
                val account = accounts.firstOrNull { it.id == chosen.firstOrNull() }
                WidgetSettings.setAccount(this, widgetId, account?.id, account?.name)
                QuickAddWidget.update(this, widgetId)
            }

            SetupKind.ACCOUNTS -> {
                WidgetSettings.setAccounts(this, widgetId, chosen)
                TandemWidgets.refresh(this)
            }

            SetupKind.CATEGORIES -> {
                WidgetSettings.setCategories(this, widgetId, chosen)
                TandemWidgets.refresh(this)
            }
        }
        setResult(RESULT_OK, resultIntent())
        finish()
    }

    private fun resultIntent(): Intent = Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId)
}

private const val LAST_USED_ACCOUNT = ""

private enum class SetupKind { QUICK_ADD, ACCOUNTS, CATEGORIES }

internal fun accountsContent(
    context: Context,
    accounts: List<WidgetAccount>?,
    chosen: List<String>,
): WidgetSetupContent {
    val account = context.getString(R.string.widget_setup_account)
    return WidgetSetupContent(
        title = context.getString(R.string.widget_accounts_label),
        intro = context.getString(R.string.widget_setup_accounts_intro),
        options = accounts.orEmpty().map { WidgetSetupOption(it.id, it.name, account) },
        emptyMessage = context.getString(if (accounts == null) R.string.widget_setup_no_budget else R.string.widget_setup_no_accounts),
        multiple = true,
        initial = chosen.toSet(),
        confirmLabel = context.getString(R.string.widget_setup_save),
    )
}

internal fun categoryContent(
    context: Context,
    categories: List<WidgetCategory>?,
    chosen: List<String>,
): WidgetSetupContent {
    val category = context.getString(R.string.widget_setup_category)
    return WidgetSetupContent(
        title = context.getString(R.string.widget_category_title),
        intro = context.getString(R.string.widget_setup_categories_intro),
        options = categories.orEmpty().map { WidgetSetupOption(it.id, it.name, it.groupName.ifBlank { category }) },
        emptyMessage = context.getString(if (categories == null) R.string.widget_setup_no_budget else R.string.widget_setup_no_categories),
        multiple = true,
        initial = chosen.toSet(),
        confirmLabel = context.getString(R.string.widget_setup_save),
    )
}

internal fun quickAddContent(
    context: Context,
    accounts: List<WidgetAccount>,
    chosen: String?,
): WidgetSetupContent {
    val lastUsed =
        WidgetSetupOption(
            LAST_USED_ACCOUNT,
            context.getString(R.string.widget_setup_last_used_account),
            context.getString(R.string.widget_setup_last_used_account_detail),
        )
    val account = context.getString(R.string.widget_setup_account)
    return WidgetSetupContent(
        title = context.getString(R.string.widget_quick_add_label),
        intro = context.getString(R.string.widget_setup_quick_add_intro),
        options = listOf(lastUsed) + accounts.map { WidgetSetupOption(it.id, it.name, account) },
        emptyMessage = "",
        multiple = false,
        initial = setOf(chosen?.takeIf { id -> accounts.any { it.id == id } } ?: LAST_USED_ACCOUNT),
        confirmLabel = context.getString(R.string.widget_setup_save),
    )
}
