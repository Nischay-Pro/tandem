@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import app.tandemforactual.api.client.BudgetCatalogItem
import app.tandemforactual.data.store.isDemoBudgetId
import app.tandemforactual.ui.core.automation.LocalAutomationApps
import app.tandemforactual.ui.core.automation.LocalNotificationAccess
import app.tandemforactual.ui.core.format.LocalAppLanguage
import app.tandemforactual.ui.core.platform.LocalWatchLinking
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.InterfaceMode
import app.tandemforactual.ui.core.state.LocalPaneDetailRoute
import app.tandemforactual.ui.core.ui.GettingStartedSheet
import app.tandemforactual.ui.core.ui.devicePermissionsSummary
import app.tandemforactual.ui.core.ui.externalConnectionsStatus
import app.tandemforactual.ui.design.buttons.TandemActionButton
import app.tandemforactual.ui.design.buttons.TandemActionButtonTone
import app.tandemforactual.ui.design.feedback.AnimatedReveal
import app.tandemforactual.ui.design.feedback.InlineMessage
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.design.icons.ConceptIcons
import app.tandemforactual.ui.design.rows.DividerLine
import app.tandemforactual.ui.design.rows.ListRow
import app.tandemforactual.ui.design.rows.ListRowOptions
import app.tandemforactual.ui.design.rows.RowLeading
import app.tandemforactual.ui.design.rows.SectionCard
import app.tandemforactual.ui.design.templates.DashboardCard
import app.tandemforactual.ui.design.templates.PageGrid
import app.tandemforactual.ui.design.templates.ToggleRow
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.automation_title
import app.tandemforactual.ui.generated.resources.fresh_start_title
import app.tandemforactual.ui.generated.resources.home_customize
import app.tandemforactual.ui.generated.resources.migration_title
import app.tandemforactual.ui.generated.resources.mode_advanced
import app.tandemforactual.ui.generated.resources.mode_advanced_short
import app.tandemforactual.ui.generated.resources.session_dot_pair
import app.tandemforactual.ui.generated.resources.settings_about
import app.tandemforactual.ui.generated.resources.settings_about_detail
import app.tandemforactual.ui.generated.resources.settings_appearance
import app.tandemforactual.ui.generated.resources.settings_budget_preferences
import app.tandemforactual.ui.generated.resources.settings_budget_preferences_detail
import app.tandemforactual.ui.generated.resources.settings_budget_rules
import app.tandemforactual.ui.generated.resources.settings_budget_rules_detail
import app.tandemforactual.ui.generated.resources.settings_connected_services
import app.tandemforactual.ui.generated.resources.settings_export_backup
import app.tandemforactual.ui.generated.resources.settings_export_backup_detail
import app.tandemforactual.ui.generated.resources.settings_fresh_start_detail
import app.tandemforactual.ui.generated.resources.settings_getting_started
import app.tandemforactual.ui.generated.resources.settings_getting_started_detail
import app.tandemforactual.ui.generated.resources.settings_import_app_detail
import app.tandemforactual.ui.generated.resources.settings_local_data
import app.tandemforactual.ui.generated.resources.settings_local_data_detail
import app.tandemforactual.ui.generated.resources.settings_manage_payees
import app.tandemforactual.ui.generated.resources.settings_manage_payees_detail
import app.tandemforactual.ui.generated.resources.settings_notifications
import app.tandemforactual.ui.generated.resources.settings_notifications_detail
import app.tandemforactual.ui.generated.resources.settings_permissions
import app.tandemforactual.ui.generated.resources.settings_personalize_detail
import app.tandemforactual.ui.generated.resources.settings_receipts_title
import app.tandemforactual.ui.generated.resources.settings_section_automation_connections
import app.tandemforactual.ui.generated.resources.settings_section_budget_sync
import app.tandemforactual.ui.generated.resources.settings_section_general
import app.tandemforactual.ui.generated.resources.settings_section_privacy
import app.tandemforactual.ui.generated.resources.settings_section_support
import app.tandemforactual.ui.generated.resources.settings_section_your_data
import app.tandemforactual.ui.generated.resources.settings_security
import app.tandemforactual.ui.generated.resources.settings_security_detail
import app.tandemforactual.ui.generated.resources.settings_server_device
import app.tandemforactual.ui.generated.resources.settings_server_device_detail
import app.tandemforactual.ui.generated.resources.settings_sync_preferences
import app.tandemforactual.ui.generated.resources.settings_sync_preferences_detail
import app.tandemforactual.ui.generated.resources.settings_tags
import app.tandemforactual.ui.generated.resources.settings_tags_detail
import app.tandemforactual.ui.generated.resources.setup_try_again
import app.tandemforactual.ui.generated.resources.watch_title
import com.composables.icons.lucide.Bell
import com.composables.icons.lucide.BookOpen
import com.composables.icons.lucide.CloudSync
import com.composables.icons.lucide.Database
import com.composables.icons.lucide.FileDown
import com.composables.icons.lucide.Globe
import com.composables.icons.lucide.Hash
import com.composables.icons.lucide.Info
import com.composables.icons.lucide.ListChecks
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Palette
import com.composables.icons.lucide.Receipt
import com.composables.icons.lucide.ShieldCheck
import com.composables.icons.lucide.SlidersHorizontal
import com.composables.icons.lucide.Smartphone
import com.composables.icons.lucide.Sparkles
import com.composables.icons.lucide.WalletCards
import com.composables.icons.lucide.Watch
import com.composables.icons.lucide.Zap
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun SettingsScreen(
    state: AppState,
    navigation: AppNavigation,
    mobileSession: TandemMobileSession,
    onOpenBudget: (BudgetCatalogItem) -> Unit = {},
) {
    val sample = isDemoBudgetId(state.selectedBudgetId)
    val showFreshStart = !sample && state.selectedBudgetId.isNotBlank()
    var query by rememberSaveable { mutableStateOf("") }
    var freshStartOpen by rememberSaveable(state.selectedBudgetId) { mutableStateOf(false) }
    var migrationOpen by rememberSaveable(state.selectedBudgetId) { mutableStateOf(false) }
    LaunchedEffect(state.migrationSheetRequested, state.freshStartSheetRequested) {
        val openMigration = state.migrationSheetRequested
        val openFreshStart = state.freshStartSheetRequested
        if (!openMigration && !openFreshStart) return@LaunchedEffect
        state.migrationSheetRequested = false
        state.freshStartSheetRequested = false
        if (showFreshStart) {
            query = ""
            if (openMigration) migrationOpen = true else freshStartOpen = true
        }
    }
    val searching = query.isNotBlank()
    PageGrid(
        listOfNotNull(
            DashboardCard("settings-storage-error", fullWidth = true) {
                AnimatedReveal(visible = state.settingsStorageError != null) {
                    Column(verticalArrangement = Arrangement.spacedBy(TandemSpacing.medium)) {
                        InlineMessage(state.settingsStorageError.orEmpty(), InlineMessageKind.ERROR)
                        TandemActionButton(
                            stringResource(Res.string.setup_try_again),
                            TandemActionButtonTone.NEUTRAL,
                            Modifier.fillMaxWidth(),
                        ) { state.settingsStorageRetry += 1 }
                    }
                }
            },
            DashboardCard("settings-search", fullWidth = true) { SettingsSearchField(query) { query = it } },
            DashboardCard("settings-search-results", fullWidth = true) {
                SettingsSearchResultsPanel(query, state, mobileSession, sample, navigation) { query = "" }
            }.takeIf { searching },
        ) +
            if (searching) {
                emptyList()
            } else {
                settingsCards(state, navigation, mobileSession, sample) { isFreshStart ->
                    if (isFreshStart) freshStartOpen = true else migrationOpen = true
                }
            },
    )
    if (showFreshStart) {
        FreshStartSheet(freshStartOpen, state, mobileSession, onDismiss = { freshStartOpen = false }, onCreated = onOpenBudget)
        MigrationWizardSheet(migrationOpen, state, mobileSession, onDismiss = { migrationOpen = false }, onOpenBudget = onOpenBudget)
    }
}

private fun settingsCards(
    state: AppState,
    navigation: AppNavigation,
    mobileSession: TandemMobileSession,
    sample: Boolean,
    onOpenDataSheet: (Boolean) -> Unit,
): List<DashboardCard> =
    listOfNotNull(
        DashboardCard("settings-sample", fullWidth = true) { SampleBudgetCard(state, navigation, mobileSession) }
            .takeIf { sample },
        DashboardCard("settings-general") { GeneralSection(state, navigation, mobileSession) },
        DashboardCard("settings-start") { StartPreferencesSection(state, mobileSession) },
        DashboardCard("settings-month-start") { MonthStartSection(state) },
        DashboardCard("settings-budget") { BudgetSyncSection(state, navigation) }.takeUnless { sample },
        DashboardCard("settings-privacy") { PrivacySection(state, navigation, mobileSession) },
        DashboardCard("settings-data") {
            YourDataSection(
                state,
                navigation,
                mobileSession,
                showReceipts = receiptPhotosAvailable(state.selectedBudgetId),
                showFreshStart = !sample && state.selectedBudgetId.isNotBlank(),
                onOpenDataSheet = onOpenDataSheet,
            )
        },
        DashboardCard("settings-automation") { AutomationConnectionsSection(state, navigation) },
        DashboardCard("settings-support") { SupportSection(navigation) },
    )

/** A row that opens a settings page, marked while that page shows in the pane beside the list. */
@Composable
private fun SettingsPageRow(
    title: String,
    status: String,
    icon: ImageVector,
    route: AppRoute,
    navigation: AppNavigation,
) {
    ListRow(
        title,
        status,
        leading = RowLeading.Icon(icon),
        options = ListRowOptions(selected = LocalPaneDetailRoute.current == route),
        onClick = { navigation.open(route) },
    )
}

@Composable
private fun GeneralSection(
    state: AppState,
    navigation: AppNavigation,
    mobileSession: TandemMobileSession,
) {
    SectionCard(stringResource(Res.string.settings_section_general)) {
        SettingsPageRow(
            stringResource(Res.string.settings_appearance),
            stringResource(Res.string.session_dot_pair, stringResource(state.theme.labelRes), stringResource(state.accent.labelRes)),
            Lucide.Palette,
            AppRoute.APPEARANCE,
            navigation,
        )
        LocalAppLanguage.current?.let { LanguageRow(it) }
        DividerLine()
        SettingsPageRow(
            stringResource(Res.string.settings_notifications),
            stringResource(Res.string.settings_notifications_detail),
            Lucide.Bell,
            AppRoute.NOTIFICATIONS,
            navigation,
        )
        DividerLine()
        SettingsPageRow(
            stringResource(Res.string.settings_permissions),
            devicePermissionsSummary(state),
            Lucide.ShieldCheck,
            AppRoute.APP_PERMISSIONS,
            navigation,
        )
        DividerLine()
        SettingsPageRow(
            stringResource(Res.string.home_customize),
            stringResource(Res.string.settings_personalize_detail),
            Lucide.Sparkles,
            AppRoute.HOME_LAYOUT,
            navigation,
        )
        DividerLine()
        ToggleRow(
            stringResource(Res.string.mode_advanced),
            stringResource(Res.string.mode_advanced_short),
            (state.modeSwitchTarget ?: state.interfaceMode) == InterfaceMode.ADVANCED,
            leadingIcon = Lucide.SlidersHorizontal,
        ) { state.switchInterfaceMode(if (it) InterfaceMode.ADVANCED else InterfaceMode.MINIMAL) }
        EntryToggles(state)
        YearReviewToggle(state, mobileSession)
        if (state.experience != null) {
            DividerLine()
            ResetPersonalizationRow(state)
        }
    }
}

/** Budget preferences, payees, rules, sync and the server. */
@Composable
private fun BudgetSyncSection(
    state: AppState,
    navigation: AppNavigation,
) {
    SectionCard(stringResource(Res.string.settings_section_budget_sync)) {
        SettingsPageRow(
            stringResource(Res.string.settings_budget_preferences),
            stringResource(Res.string.settings_budget_preferences_detail),
            Lucide.WalletCards,
            AppRoute.BUDGET_PREFERENCES,
            navigation,
        )
        DividerLine()
        SettingsPageRow(
            stringResource(Res.string.settings_manage_payees),
            stringResource(Res.string.settings_manage_payees_detail),
            ConceptIcons.payee,
            AppRoute.MANAGE_PAYEES,
            navigation,
        )
        DividerLine()
        SettingsPageRow(
            stringResource(Res.string.settings_tags),
            stringResource(Res.string.settings_tags_detail),
            Lucide.Hash,
            AppRoute.TAGS,
            navigation,
        )
        DividerLine()
        SettingsPageRow(
            stringResource(Res.string.settings_budget_rules),
            stringResource(Res.string.settings_budget_rules_detail),
            Lucide.ListChecks,
            AppRoute.BUDGET_RULES,
            navigation,
        )
        DividerLine()
        SettingsPageRow(
            stringResource(Res.string.settings_sync_preferences),
            stringResource(Res.string.settings_sync_preferences_detail),
            Lucide.CloudSync,
            AppRoute.SYNC_PREFERENCES,
            navigation,
        )
        DividerLine()
        SettingsPageRow(
            stringResource(Res.string.settings_server_device),
            serverHost(state.serverUrl) ?: stringResource(Res.string.settings_server_device_detail),
            Lucide.Smartphone,
            AppRoute.SERVER_DEVICE,
            navigation,
        )
    }
}

internal fun serverHost(url: String): String? =
    url
        .substringAfter("://")
        .substringBefore('/')
        .takeIf { it.isNotBlank() }

/** Security and the planning recovery key. */
@Composable
private fun PrivacySection(
    state: AppState,
    navigation: AppNavigation,
    mobileSession: TandemMobileSession,
) {
    SectionCard(stringResource(Res.string.settings_section_privacy)) {
        SettingsPageRow(
            stringResource(Res.string.settings_security),
            stringResource(Res.string.settings_security_detail),
            Lucide.ShieldCheck,
            AppRoute.SECURITY_PRIVACY,
            navigation,
        )
        if (usesPlanningRecoveryKey(state, mobileSession)) {
            DividerLine()
            PlanningRecoveryKeySettingsRow(state, navigation, mobileSession)
        }
    }
}

/** Backups, exports, the copy kept on this device and, for your own budgets, receipt photos. */
@Composable
private fun YourDataSection(
    state: AppState,
    navigation: AppNavigation,
    mobileSession: TandemMobileSession,
    showReceipts: Boolean,
    showFreshStart: Boolean,
    onOpenDataSheet: (Boolean) -> Unit,
) {
    SectionCard(stringResource(Res.string.settings_section_your_data)) {
        SettingsPageRow(
            stringResource(Res.string.settings_export_backup),
            stringResource(Res.string.settings_export_backup_detail),
            Lucide.FileDown,
            AppRoute.EXPORT,
            navigation,
        )
        if (showFreshStart) {
            DividerLine()
            ListRow(
                stringResource(Res.string.migration_title),
                stringResource(Res.string.settings_import_app_detail),
                leading = RowLeading.Icon(Lucide.FileDown),
                onClick = { onOpenDataSheet(false) },
            )
            DividerLine()
            ListRow(
                stringResource(Res.string.fresh_start_title),
                stringResource(Res.string.settings_fresh_start_detail),
                leading = RowLeading.Icon(Lucide.Sparkles),
                onClick = { onOpenDataSheet(true) },
            )
        }
        DividerLine()
        SettingsPageRow(
            stringResource(Res.string.settings_local_data),
            stringResource(Res.string.settings_local_data_detail),
            Lucide.Database,
            AppRoute.LOCAL_DATA,
            navigation,
        )
        if (showReceipts) {
            DividerLine()
            SettingsPageRow(
                stringResource(Res.string.settings_receipts_title),
                receiptPhotosSummary(state, mobileSession),
                Lucide.Receipt,
                AppRoute.RECEIPT_PHOTOS,
                navigation,
            )
        }
    }
}

@Composable
private fun SettingsSearchResultsPanel(
    query: String,
    state: AppState,
    mobileSession: TandemMobileSession,
    sample: Boolean,
    navigation: AppNavigation,
    onClear: () -> Unit,
) {
    SettingsSearchResults(
        query,
        SettingsSearchScope(
            watch = watchPageShown(),
            budget = !sample,
            recoveryKey = usesPlanningRecoveryKey(state, mobileSession),
            receipts = receiptPhotosAvailable(state.selectedBudgetId),
            resetPersonalization = state.experience != null,
            encrypted = state.selectedBudgetEncrypted,
            yearReview = !mobileSession.planning.yearReviewOff(state.selectedBudgetId),
            platform =
                SettingsSearchPlatform(
                    automationApps = LocalAutomationApps.current != null,
                    notificationCapture = LocalNotificationAccess.current != null,
                    watchLinking = LocalWatchLinking.current?.canLink == true,
                ),
        ),
        navigation,
        onClear,
    )
}

/** Automation apps and the opt-in services Tandem can contact, each with what is on. */
@Composable
private fun AutomationConnectionsSection(
    state: AppState,
    navigation: AppNavigation,
) {
    SectionCard(stringResource(Res.string.settings_section_automation_connections)) {
        SettingsPageRow(
            stringResource(Res.string.automation_title),
            automationStatus(state),
            Lucide.Zap,
            AppRoute.AUTOMATION,
            navigation,
        )
        DividerLine()
        SettingsPageRow(
            stringResource(Res.string.settings_connected_services),
            externalConnectionsStatus(state),
            Lucide.Globe,
            AppRoute.CONNECTED_SERVICES,
            navigation,
        )
        if (watchPageShown()) {
            DividerLine()
            SettingsPageRow(stringResource(Res.string.watch_title), watchRowStatus(state), Lucide.Watch, AppRoute.WATCH, navigation)
        }
    }
}

/** Getting started again and about Tandem. */
@Composable
private fun SupportSection(navigation: AppNavigation) {
    var showingTips by remember { mutableStateOf(false) }
    GettingStartedSheet(showingTips) { showingTips = false }
    SectionCard(stringResource(Res.string.settings_section_support)) {
        ListRow(
            stringResource(Res.string.settings_getting_started),
            stringResource(Res.string.settings_getting_started_detail),
            leading = RowLeading.Icon(Lucide.BookOpen),
            onClick = { showingTips = true },
        )
        DividerLine()
        SettingsPageRow(
            stringResource(Res.string.settings_about),
            stringResource(Res.string.settings_about_detail),
            Lucide.Info,
            AppRoute.ABOUT,
            navigation,
        )
    }
}
