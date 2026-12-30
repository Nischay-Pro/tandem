package app.tandemforactual.ui.feature.settings

import app.tandemforactual.ui.core.automation.automationViaShortcuts
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.core.ui.externalConnections
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.about_crash_reports
import app.tandemforactual.ui.generated.resources.about_crash_reports_delete
import app.tandemforactual.ui.generated.resources.about_crash_reports_share
import app.tandemforactual.ui.generated.resources.about_licenses
import app.tandemforactual.ui.generated.resources.about_project_license
import app.tandemforactual.ui.generated.resources.about_supported_server
import app.tandemforactual.ui.generated.resources.appearance_reduce_motion
import app.tandemforactual.ui.generated.resources.appearance_use_device_setting
import app.tandemforactual.ui.generated.resources.automation_apps_title
import app.tandemforactual.ui.generated.resources.automation_exposed
import app.tandemforactual.ui.generated.resources.automation_setup_shortcuts_title
import app.tandemforactual.ui.generated.resources.automation_setup_tasker_title
import app.tandemforactual.ui.generated.resources.automation_title
import app.tandemforactual.ui.generated.resources.backup_network_title
import app.tandemforactual.ui.generated.resources.backup_save_to
import app.tandemforactual.ui.generated.resources.backup_schedule_title
import app.tandemforactual.ui.generated.resources.backup_webdav_upload
import app.tandemforactual.ui.generated.resources.budget_pref_currency
import app.tandemforactual.ui.generated.resources.budget_pref_start_of_week
import app.tandemforactual.ui.generated.resources.budget_read_locked_title
import app.tandemforactual.ui.generated.resources.budget_sync_locked_title
import app.tandemforactual.ui.generated.resources.budget_widget_amounts_title
import app.tandemforactual.ui.generated.resources.connections_all_services
import app.tandemforactual.ui.generated.resources.connections_what_is_shared
import app.tandemforactual.ui.generated.resources.export_csv_row
import app.tandemforactual.ui.generated.resources.home_customize
import app.tandemforactual.ui.generated.resources.home_layout_goals
import app.tandemforactual.ui.generated.resources.home_layout_more_title
import app.tandemforactual.ui.generated.resources.home_layout_reset
import app.tandemforactual.ui.generated.resources.local_data_delete_from_server
import app.tandemforactual.ui.generated.resources.local_data_on_device
import app.tandemforactual.ui.generated.resources.local_data_other_attention
import app.tandemforactual.ui.generated.resources.local_data_remove
import app.tandemforactual.ui.generated.resources.local_data_storage
import app.tandemforactual.ui.generated.resources.menu_sync_center
import app.tandemforactual.ui.generated.resources.notification_capture_apps
import app.tandemforactual.ui.generated.resources.notification_capture_switch
import app.tandemforactual.ui.generated.resources.notification_capture_title
import app.tandemforactual.ui.generated.resources.notifications_app_icon_badge
import app.tandemforactual.ui.generated.resources.notifications_break_through_focus
import app.tandemforactual.ui.generated.resources.notifications_year_review
import app.tandemforactual.ui.generated.resources.planning_sync_backend_title
import app.tandemforactual.ui.generated.resources.planning_sync_change_folder
import app.tandemforactual.ui.generated.resources.planning_sync_change_webdav
import app.tandemforactual.ui.generated.resources.recovery_key_qr_show
import app.tandemforactual.ui.generated.resources.recovery_key_section
import app.tandemforactual.ui.generated.resources.recovery_key_title
import app.tandemforactual.ui.generated.resources.security_encrypted_budget
import app.tandemforactual.ui.generated.resources.server_budgets_device_can_open
import app.tandemforactual.ui.generated.resources.server_check_connection
import app.tandemforactual.ui.generated.resources.server_device_name
import app.tandemforactual.ui.generated.resources.server_local_address
import app.tandemforactual.ui.generated.resources.server_network_security
import app.tandemforactual.ui.generated.resources.server_saved_sign_in
import app.tandemforactual.ui.generated.resources.server_sign_in_again
import app.tandemforactual.ui.generated.resources.server_sign_out
import app.tandemforactual.ui.generated.resources.server_sign_out_and_erase
import app.tandemforactual.ui.generated.resources.server_sign_out_locally
import app.tandemforactual.ui.generated.resources.settings_about
import app.tandemforactual.ui.generated.resources.settings_appearance
import app.tandemforactual.ui.generated.resources.settings_budget_preferences
import app.tandemforactual.ui.generated.resources.settings_connected_services
import app.tandemforactual.ui.generated.resources.settings_export_backup
import app.tandemforactual.ui.generated.resources.settings_local_data
import app.tandemforactual.ui.generated.resources.settings_notifications
import app.tandemforactual.ui.generated.resources.settings_receipts_age
import app.tandemforactual.ui.generated.resources.settings_receipts_backups
import app.tandemforactual.ui.generated.resources.settings_receipts_colour
import app.tandemforactual.ui.generated.resources.settings_receipts_delete_all
import app.tandemforactual.ui.generated.resources.settings_receipts_keep
import app.tandemforactual.ui.generated.resources.settings_receipts_keeping
import app.tandemforactual.ui.generated.resources.settings_receipts_limit
import app.tandemforactual.ui.generated.resources.settings_receipts_quality
import app.tandemforactual.ui.generated.resources.settings_receipts_title
import app.tandemforactual.ui.generated.resources.settings_sample_data
import app.tandemforactual.ui.generated.resources.settings_sample_data_detail
import app.tandemforactual.ui.generated.resources.settings_sample_remove
import app.tandemforactual.ui.generated.resources.settings_security
import app.tandemforactual.ui.generated.resources.settings_server_device
import app.tandemforactual.ui.generated.resources.settings_sync_preferences
import app.tandemforactual.ui.generated.resources.setup_alerts_bills
import app.tandemforactual.ui.generated.resources.setup_server
import app.tandemforactual.ui.generated.resources.setup_server_url
import app.tandemforactual.ui.generated.resources.sync_needs_review
import app.tandemforactual.ui.generated.resources.sync_summary_pending
import app.tandemforactual.ui.generated.resources.tap_to_pay
import app.tandemforactual.ui.generated.resources.tap_to_pay_account
import app.tandemforactual.ui.generated.resources.tap_to_pay_setup
import app.tandemforactual.ui.generated.resources.watch_linked_watches
import app.tandemforactual.ui.generated.resources.watch_title
import com.composables.icons.lucide.Bell
import com.composables.icons.lucide.CloudSync
import com.composables.icons.lucide.Database
import com.composables.icons.lucide.FileDown
import com.composables.icons.lucide.FlaskConical
import com.composables.icons.lucide.Globe
import com.composables.icons.lucide.Info
import com.composables.icons.lucide.KeyRound
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Palette
import com.composables.icons.lucide.Receipt
import com.composables.icons.lucide.ShieldCheck
import com.composables.icons.lucide.Smartphone
import com.composables.icons.lucide.Sparkles
import com.composables.icons.lucide.WalletCards
import com.composables.icons.lucide.Watch
import com.composables.icons.lucide.Zap
import org.jetbrains.compose.resources.StringResource

/** The plain rows on the pages Settings opens, the sections only some devices add, and the sample budget’s card. */
internal fun settingsRowEntries(scope: SettingsSearchScope): List<SettingsEntry> =
    budgetRows().takeIf { scope.budget }.orEmpty() +
        dataAndSupportRows() +
        connectedServiceRows() +
        platformRows(scope.platform, scope.yearReview) +
        listOfNotNull(
            page(AppRoute.RECEIPT_PHOTOS, Res.string.settings_receipts_title, Lucide.Receipt, *RECEIPT_ROWS).takeIf { scope.receipts },
            page(AppRoute.WATCH, Res.string.watch_title, Lucide.Watch, Res.string.watch_linked_watches)
                .takeIf { scope.watch && scope.platform.watchLinking },
            page(AppRoute.PLANNING_RECOVERY_KEY, Res.string.recovery_key_title, Lucide.KeyRound, Res.string.recovery_key_qr_show)
                .takeIf { scope.recoveryKey },
            listOf(
                SettingsEntry(
                    Res.string.settings_sample_data,
                    Res.string.settings_sample_data,
                    Lucide.FlaskConical,
                    null,
                    Res.string.settings_sample_data_detail,
                    Res.string.settings_sample_remove,
                ),
            ).takeUnless { scope.budget },
        ).flatten()

/**
 * What a result jumps to while its row is hidden: the switch or picker the row shows under only while it is on, or the
 * section it joins once there is something for it to act on.
 */
internal fun revealingRow(title: StringResource): StringResource? = sectionOfRow[title] ?: switchOfRow(title)

private val sectionOfRow: Map<StringResource, StringResource> =
    mapOf(
        Res.string.server_check_connection to Res.string.setup_server,
        Res.string.server_network_security to Res.string.setup_server,
        Res.string.server_sign_in_again to Res.string.server_sign_out,
        Res.string.server_sign_out_locally to Res.string.server_sign_out,
        Res.string.local_data_delete_from_server to Res.string.local_data_storage,
        Res.string.local_data_other_attention to Res.string.local_data_on_device,
        Res.string.planning_sync_change_webdav to Res.string.planning_sync_backend_title,
        Res.string.planning_sync_change_folder to Res.string.planning_sync_backend_title,
        Res.string.home_layout_reset to Res.string.home_layout_more_title,
        Res.string.about_crash_reports_share to Res.string.about_crash_reports,
        Res.string.about_crash_reports_delete to Res.string.about_crash_reports,
        Res.string.recovery_key_qr_show to Res.string.recovery_key_section,
        Res.string.tap_to_pay_account to Res.string.tap_to_pay,
        Res.string.settings_receipts_delete_all to Res.string.settings_receipts_keeping,
    )

private fun switchOfRow(title: StringResource): StringResource? =
    when (title) {
        in RECEIPT_CHOICES -> Res.string.settings_receipts_keep
        Res.string.notification_capture_apps -> Res.string.notification_capture_switch
        Res.string.backup_save_to, Res.string.backup_webdav_upload, Res.string.backup_network_title -> Res.string.backup_schedule_title
        Res.string.notifications_break_through_focus -> Res.string.setup_alerts_bills
        Res.string.appearance_use_device_setting -> Res.string.appearance_reduce_motion
        Res.string.budget_widget_amounts_title -> lockedAccessTitle()
        else -> null
    }

private fun lockedAccessTitle(): StringResource =
    if (automationViaShortcuts) Res.string.budget_read_locked_title else Res.string.budget_sync_locked_title

private val RECEIPT_CHOICES =
    setOf(
        Res.string.settings_receipts_quality,
        Res.string.settings_receipts_colour,
        Res.string.settings_receipts_age,
        Res.string.settings_receipts_limit,
        Res.string.settings_receipts_backups,
    )

private val RECEIPT_ROWS =
    arrayOf(
        Res.string.settings_receipts_quality,
        Res.string.settings_receipts_colour,
        Res.string.settings_receipts_age,
        Res.string.settings_receipts_limit,
        Res.string.settings_receipts_delete_all,
    )

private fun budgetRows(): List<SettingsEntry> =
    listOf(
        page(
            AppRoute.SERVER_DEVICE,
            Res.string.settings_server_device,
            Lucide.Smartphone,
            Res.string.setup_server_url,
            Res.string.server_local_address,
            Res.string.server_network_security,
            Res.string.server_check_connection,
            Res.string.server_device_name,
            Res.string.server_budgets_device_can_open,
            Res.string.server_saved_sign_in,
            Res.string.server_sign_in_again,
            Res.string.server_sign_out_locally,
            Res.string.server_sign_out_and_erase,
        ),
        page(
            AppRoute.BUDGET_PREFERENCES,
            Res.string.settings_budget_preferences,
            Lucide.WalletCards,
            Res.string.budget_pref_currency,
            Res.string.budget_pref_start_of_week,
        ),
        page(
            AppRoute.SYNC_PREFERENCES,
            Res.string.settings_sync_preferences,
            Lucide.CloudSync,
            Res.string.menu_sync_center,
            Res.string.planning_sync_change_webdav,
            Res.string.planning_sync_change_folder,
        ),
    ).flatten()

private fun dataAndSupportRows(): List<SettingsEntry> =
    listOf(
        page(AppRoute.APPEARANCE, Res.string.settings_appearance, Lucide.Palette, Res.string.appearance_use_device_setting),
        page(AppRoute.SECURITY_PRIVACY, Res.string.settings_security, Lucide.ShieldCheck, Res.string.security_encrypted_budget),
        page(AppRoute.HOME_LAYOUT, Res.string.home_customize, Lucide.Sparkles, Res.string.home_layout_goals, Res.string.home_layout_reset),
        page(
            AppRoute.EXPORT,
            Res.string.settings_export_backup,
            Lucide.FileDown,
            Res.string.export_csv_row,
            Res.string.backup_schedule_title,
            Res.string.backup_save_to,
            Res.string.backup_webdav_upload,
            Res.string.backup_network_title,
        ),
        page(
            AppRoute.LOCAL_DATA,
            Res.string.settings_local_data,
            Lucide.Database,
            Res.string.local_data_remove,
            Res.string.sync_summary_pending,
            Res.string.sync_needs_review,
            Res.string.local_data_other_attention,
            Res.string.local_data_delete_from_server,
        ),
        page(
            AppRoute.ABOUT,
            Res.string.settings_about,
            Lucide.Info,
            Res.string.about_supported_server,
            Res.string.about_project_license,
            Res.string.about_licenses,
            Res.string.about_crash_reports_share,
            Res.string.about_crash_reports_delete,
        ),
        page(AppRoute.AUTOMATION, Res.string.automation_title, Lucide.Zap, Res.string.automation_exposed),
    ).flatten()

private fun connectedServiceRows(): List<SettingsEntry> {
    val section = Res.string.settings_connected_services
    return externalConnections.map { connection ->
        SettingsEntry(
            connection.title,
            section,
            Lucide.Globe,
            AppRoute.CONNECTED_SERVICES,
            connection.subtitle,
            kind = SettingsResultKind.ROW,
        )
    } +
        page(
            AppRoute.CONNECTED_SERVICES,
            section,
            Lucide.Globe,
            Res.string.connections_what_is_shared,
            Res.string.connections_all_services,
        )
}

private fun platformRows(
    platform: SettingsSearchPlatform,
    yearReview: Boolean,
): List<SettingsEntry> {
    val automation = Res.string.automation_title
    return listOfNotNull(
        page(AppRoute.NOTIFICATIONS, Res.string.settings_notifications, Lucide.Bell, Res.string.notifications_app_icon_badge)
            .takeIf { platform.appIconBadge },
        page(AppRoute.NOTIFICATIONS, Res.string.settings_notifications, Lucide.Bell, Res.string.notifications_year_review)
            .takeIf { yearReview },
        page(AppRoute.NOTIFICATIONS, Res.string.settings_notifications, Lucide.Bell, Res.string.notifications_break_through_focus)
            .takeIf { platform.focusAlerts },
        page(
            AppRoute.AUTOMATION,
            automation,
            Lucide.Zap,
            if (platform.shortcuts) Res.string.automation_setup_shortcuts_title else Res.string.automation_setup_tasker_title,
        ),
        page(AppRoute.AUTOMATION, automation, Lucide.Zap, Res.string.tap_to_pay, Res.string.tap_to_pay_setup, Res.string.tap_to_pay_account)
            .takeIf { platform.shortcuts },
        page(AppRoute.AUTOMATION, automation, Lucide.Zap, Res.string.automation_apps_title).takeIf { platform.automationApps },
        page(
            AppRoute.AUTOMATION,
            automation,
            Lucide.Zap,
            Res.string.notification_capture_title,
            Res.string.notification_capture_switch,
            Res.string.notification_capture_apps,
        ).takeIf { platform.notificationCapture },
    ).flatten()
}
