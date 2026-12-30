package app.tandemforactual.ui.feature.settings

import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.design.icons.ConceptIcons
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.automation_title
import app.tandemforactual.ui.generated.resources.fresh_start_title
import app.tandemforactual.ui.generated.resources.home_customize
import app.tandemforactual.ui.generated.resources.menu_year_review_hint
import app.tandemforactual.ui.generated.resources.migration_title
import app.tandemforactual.ui.generated.resources.mode_advanced
import app.tandemforactual.ui.generated.resources.mode_advanced_short
import app.tandemforactual.ui.generated.resources.recovery_key_title
import app.tandemforactual.ui.generated.resources.route_year_review
import app.tandemforactual.ui.generated.resources.settings_about
import app.tandemforactual.ui.generated.resources.settings_about_detail
import app.tandemforactual.ui.generated.resources.settings_appearance
import app.tandemforactual.ui.generated.resources.settings_balance_after_save
import app.tandemforactual.ui.generated.resources.settings_balance_after_save_detail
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
import app.tandemforactual.ui.generated.resources.settings_keep_category_over_rules
import app.tandemforactual.ui.generated.resources.settings_keep_category_over_rules_detail
import app.tandemforactual.ui.generated.resources.settings_language
import app.tandemforactual.ui.generated.resources.settings_local_data
import app.tandemforactual.ui.generated.resources.settings_local_data_detail
import app.tandemforactual.ui.generated.resources.settings_manage_payees
import app.tandemforactual.ui.generated.resources.settings_manage_payees_detail
import app.tandemforactual.ui.generated.resources.settings_month_starts_on
import app.tandemforactual.ui.generated.resources.settings_new_transactions_go_to
import app.tandemforactual.ui.generated.resources.settings_notifications
import app.tandemforactual.ui.generated.resources.settings_notifications_detail
import app.tandemforactual.ui.generated.resources.settings_open_on
import app.tandemforactual.ui.generated.resources.settings_permissions
import app.tandemforactual.ui.generated.resources.settings_personalize_detail
import app.tandemforactual.ui.generated.resources.settings_receipts_title
import app.tandemforactual.ui.generated.resources.settings_reports_and_insights
import app.tandemforactual.ui.generated.resources.settings_reports_and_insights_detail
import app.tandemforactual.ui.generated.resources.settings_reset_personalization
import app.tandemforactual.ui.generated.resources.settings_reset_personalization_detail
import app.tandemforactual.ui.generated.resources.settings_search_keywords_about
import app.tandemforactual.ui.generated.resources.settings_search_keywords_appearance
import app.tandemforactual.ui.generated.resources.settings_search_keywords_automation
import app.tandemforactual.ui.generated.resources.settings_search_keywords_budget
import app.tandemforactual.ui.generated.resources.settings_search_keywords_connected
import app.tandemforactual.ui.generated.resources.settings_search_keywords_export
import app.tandemforactual.ui.generated.resources.settings_search_keywords_local_data
import app.tandemforactual.ui.generated.resources.settings_search_keywords_month_start
import app.tandemforactual.ui.generated.resources.settings_search_keywords_permissions
import app.tandemforactual.ui.generated.resources.settings_search_keywords_receipts
import app.tandemforactual.ui.generated.resources.settings_search_keywords_recovery_key
import app.tandemforactual.ui.generated.resources.settings_search_keywords_security
import app.tandemforactual.ui.generated.resources.settings_search_keywords_server
import app.tandemforactual.ui.generated.resources.settings_search_keywords_start
import app.tandemforactual.ui.generated.resources.settings_search_keywords_sync
import app.tandemforactual.ui.generated.resources.settings_section_automation_connections
import app.tandemforactual.ui.generated.resources.settings_section_budget_sync
import app.tandemforactual.ui.generated.resources.settings_section_general
import app.tandemforactual.ui.generated.resources.settings_section_privacy
import app.tandemforactual.ui.generated.resources.settings_section_support
import app.tandemforactual.ui.generated.resources.settings_section_your_data
import app.tandemforactual.ui.generated.resources.settings_security
import app.tandemforactual.ui.generated.resources.settings_security_detail
import app.tandemforactual.ui.generated.resources.settings_server_device
import app.tandemforactual.ui.generated.resources.settings_start_and_new_transactions
import app.tandemforactual.ui.generated.resources.settings_start_on_weekday
import app.tandemforactual.ui.generated.resources.settings_start_on_weekday_detail
import app.tandemforactual.ui.generated.resources.settings_sync_preferences
import app.tandemforactual.ui.generated.resources.settings_sync_preferences_detail
import app.tandemforactual.ui.generated.resources.settings_tags
import app.tandemforactual.ui.generated.resources.settings_tags_detail
import app.tandemforactual.ui.generated.resources.watch_title
import com.composables.icons.lucide.Bell
import com.composables.icons.lucide.BookOpen
import com.composables.icons.lucide.BriefcaseBusiness
import com.composables.icons.lucide.CalendarDays
import com.composables.icons.lucide.CloudSync
import com.composables.icons.lucide.Database
import com.composables.icons.lucide.FileDown
import com.composables.icons.lucide.Gift
import com.composables.icons.lucide.Globe
import com.composables.icons.lucide.Hash
import com.composables.icons.lucide.House
import com.composables.icons.lucide.Info
import com.composables.icons.lucide.KeyRound
import com.composables.icons.lucide.Languages
import com.composables.icons.lucide.ListChecks
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Palette
import com.composables.icons.lucide.Receipt
import com.composables.icons.lucide.RotateCcw
import com.composables.icons.lucide.ShieldCheck
import com.composables.icons.lucide.SlidersHorizontal
import com.composables.icons.lucide.Smartphone
import com.composables.icons.lucide.Sparkles
import com.composables.icons.lucide.WalletCards
import com.composables.icons.lucide.Watch
import com.composables.icons.lucide.Zap

/** Every row on the Settings page and on the pages it opens that [scope] shows. */
internal fun settingsIndex(scope: SettingsSearchScope): List<SettingsEntry> =
    generalEntries(scope.resetPersonalization) +
        startEntries() +
        budgetEntries().takeIf { scope.budget }.orEmpty() +
        privacyAndDataEntries(scope.recoveryKey, scope.receipts) +
        connectionAndSupportEntries(scope.watch) +
        settingsPageEntries(scope)

private fun generalEntries(includeReset: Boolean): List<SettingsEntry> {
    val general = Res.string.settings_section_general
    return listOfNotNull(
        SettingsEntry(
            Res.string.settings_appearance,
            general,
            Lucide.Palette,
            AppRoute.APPEARANCE,
            Res.string.settings_search_keywords_appearance,
        ),
        SettingsEntry(Res.string.settings_language, general, Lucide.Languages, kind = SettingsResultKind.SHEET),
        SettingsEntry(
            Res.string.settings_notifications,
            general,
            Lucide.Bell,
            AppRoute.NOTIFICATIONS,
            Res.string.settings_notifications_detail,
        ),
        SettingsEntry(
            Res.string.settings_permissions,
            general,
            Lucide.ShieldCheck,
            AppRoute.APP_PERMISSIONS,
            Res.string.settings_search_keywords_permissions,
        ),
        SettingsEntry(Res.string.home_customize, general, Lucide.Sparkles, AppRoute.HOME_LAYOUT, Res.string.settings_personalize_detail),
        SettingsEntry(Res.string.mode_advanced, general, Lucide.SlidersHorizontal, null, Res.string.mode_advanced_short),
        SettingsEntry(Res.string.route_year_review, general, Lucide.Gift, null, Res.string.menu_year_review_hint),
        SettingsEntry(
            Res.string.settings_balance_after_save,
            general,
            Lucide.WalletCards,
            null,
            Res.string.settings_balance_after_save_detail,
        ),
        SettingsEntry(
            Res.string.settings_keep_category_over_rules,
            general,
            Lucide.ListChecks,
            null,
            Res.string.settings_keep_category_over_rules_detail,
        ),
        SettingsEntry(
            Res.string.settings_reset_personalization,
            general,
            Lucide.RotateCcw,
            null,
            Res.string.settings_reset_personalization_detail,
        ).takeIf { includeReset },
    )
}

private fun startEntries(): List<SettingsEntry> {
    val start = Res.string.settings_start_and_new_transactions
    val reports = Res.string.settings_reports_and_insights
    val reportsTerms = arrayOf(Res.string.settings_reports_and_insights_detail, Res.string.settings_search_keywords_month_start)
    return listOf(
        SettingsEntry(Res.string.settings_open_on, start, Lucide.House, null, Res.string.settings_search_keywords_start),
        SettingsEntry(
            Res.string.settings_new_transactions_go_to,
            start,
            ConceptIcons.account,
            null,
            Res.string.settings_search_keywords_start,
        ),
        SettingsEntry(Res.string.settings_month_starts_on, reports, Lucide.CalendarDays, null, *reportsTerms),
        SettingsEntry(
            Res.string.settings_start_on_weekday,
            reports,
            Lucide.BriefcaseBusiness,
            null,
            Res.string.settings_start_on_weekday_detail,
            *reportsTerms,
        ),
    )
}

private fun budgetEntries(): List<SettingsEntry> {
    val budget = Res.string.settings_section_budget_sync
    return listOf(
        SettingsEntry(
            Res.string.settings_budget_preferences,
            budget,
            Lucide.WalletCards,
            AppRoute.BUDGET_PREFERENCES,
            Res.string.settings_search_keywords_budget,
            Res.string.settings_budget_preferences_detail,
        ),
        SettingsEntry(
            Res.string.settings_manage_payees,
            budget,
            ConceptIcons.payee,
            AppRoute.MANAGE_PAYEES,
            Res.string.settings_manage_payees_detail,
        ),
        SettingsEntry(Res.string.settings_tags, budget, Lucide.Hash, AppRoute.TAGS, Res.string.settings_tags_detail),
        SettingsEntry(
            Res.string.settings_budget_rules,
            budget,
            Lucide.ListChecks,
            AppRoute.BUDGET_RULES,
            Res.string.settings_budget_rules_detail,
        ),
        SettingsEntry(
            Res.string.settings_sync_preferences,
            budget,
            Lucide.CloudSync,
            AppRoute.SYNC_PREFERENCES,
            Res.string.settings_search_keywords_sync,
            Res.string.settings_sync_preferences_detail,
        ),
        SettingsEntry(
            Res.string.settings_server_device,
            budget,
            Lucide.Smartphone,
            AppRoute.SERVER_DEVICE,
            Res.string.settings_search_keywords_server,
        ),
    )
}

private fun privacyAndDataEntries(
    includeRecoveryKey: Boolean,
    includeReceipts: Boolean,
): List<SettingsEntry> {
    val privacy = Res.string.settings_section_privacy
    val data = Res.string.settings_section_your_data
    return listOfNotNull(
        SettingsEntry(
            Res.string.settings_security,
            privacy,
            Lucide.ShieldCheck,
            AppRoute.SECURITY_PRIVACY,
            Res.string.settings_search_keywords_security,
            Res.string.settings_security_detail,
        ),
        SettingsEntry(
            Res.string.recovery_key_title,
            privacy,
            Lucide.KeyRound,
            AppRoute.PLANNING_RECOVERY_KEY,
            Res.string.settings_search_keywords_recovery_key,
        ).takeIf { includeRecoveryKey },
        SettingsEntry(
            Res.string.settings_export_backup,
            data,
            Lucide.FileDown,
            AppRoute.EXPORT,
            Res.string.settings_search_keywords_export,
            Res.string.settings_export_backup_detail,
        ),
        SettingsEntry(
            Res.string.migration_title,
            data,
            Lucide.FileDown,
            null,
            Res.string.settings_import_app_detail,
            kind = SettingsResultKind.SHEET,
        ),
        SettingsEntry(
            Res.string.fresh_start_title,
            data,
            Lucide.Sparkles,
            null,
            Res.string.settings_fresh_start_detail,
            kind = SettingsResultKind.SHEET,
        ),
        SettingsEntry(
            Res.string.settings_local_data,
            data,
            Lucide.Database,
            AppRoute.LOCAL_DATA,
            Res.string.settings_search_keywords_local_data,
            Res.string.settings_local_data_detail,
        ),
        SettingsEntry(
            Res.string.settings_receipts_title,
            data,
            Lucide.Receipt,
            AppRoute.RECEIPT_PHOTOS,
            Res.string.settings_search_keywords_receipts,
        ).takeIf { includeReceipts },
    )
}

private fun connectionAndSupportEntries(includeWatch: Boolean): List<SettingsEntry> {
    val connections = Res.string.settings_section_automation_connections
    val support = Res.string.settings_section_support
    return listOfNotNull(
        SettingsEntry(
            Res.string.automation_title,
            connections,
            Lucide.Zap,
            AppRoute.AUTOMATION,
            Res.string.settings_search_keywords_automation,
        ),
        SettingsEntry(
            Res.string.settings_connected_services,
            connections,
            Lucide.Globe,
            AppRoute.CONNECTED_SERVICES,
            Res.string.settings_search_keywords_connected,
        ),
        SettingsEntry(Res.string.watch_title, connections, Lucide.Watch, AppRoute.WATCH).takeIf { includeWatch },
        SettingsEntry(
            Res.string.settings_getting_started,
            support,
            Lucide.BookOpen,
            null,
            Res.string.settings_getting_started_detail,
            kind = SettingsResultKind.SHEET,
        ),
        SettingsEntry(
            Res.string.settings_about,
            support,
            Lucide.Info,
            AppRoute.ABOUT,
            Res.string.settings_search_keywords_about,
            Res.string.settings_about_detail,
        ),
    )
}
