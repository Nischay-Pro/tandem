package app.tandemforactual.ui.feature.settings

import androidx.compose.ui.graphics.vector.ImageVector
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.about_crash_reports
import app.tandemforactual.ui.generated.resources.about_project
import app.tandemforactual.ui.generated.resources.about_services
import app.tandemforactual.ui.generated.resources.appearance_background_and_motion
import app.tandemforactual.ui.generated.resources.appearance_budget_layout
import app.tandemforactual.ui.generated.resources.appearance_color_theme
import app.tandemforactual.ui.generated.resources.appearance_color_vision
import app.tandemforactual.ui.generated.resources.appearance_high_contrast
import app.tandemforactual.ui.generated.resources.appearance_more_accents
import app.tandemforactual.ui.generated.resources.appearance_reduce_motion
import app.tandemforactual.ui.generated.resources.appearance_theme
import app.tandemforactual.ui.generated.resources.automation_reads
import app.tandemforactual.ui.generated.resources.automation_review_first
import app.tandemforactual.ui.generated.resources.automation_title
import app.tandemforactual.ui.generated.resources.automation_writes
import app.tandemforactual.ui.generated.resources.backup_automatic_section
import app.tandemforactual.ui.generated.resources.backup_encrypt
import app.tandemforactual.ui.generated.resources.backup_encryption_section
import app.tandemforactual.ui.generated.resources.backup_now
import app.tandemforactual.ui.generated.resources.backup_restore_from_file
import app.tandemforactual.ui.generated.resources.backup_restore_section
import app.tandemforactual.ui.generated.resources.biometric_unlock_budget
import app.tandemforactual.ui.generated.resources.budget_pref_number_format
import app.tandemforactual.ui.generated.resources.budget_pref_planning
import app.tandemforactual.ui.generated.resources.budget_pref_sync_on_open
import app.tandemforactual.ui.generated.resources.budget_pref_sync_over
import app.tandemforactual.ui.generated.resources.budget_pref_when_to_sync
import app.tandemforactual.ui.generated.resources.budget_read_locked_title
import app.tandemforactual.ui.generated.resources.budget_sync_locked_title
import app.tandemforactual.ui.generated.resources.budget_type
import app.tandemforactual.ui.generated.resources.budget_widget_amounts_title
import app.tandemforactual.ui.generated.resources.export_section
import app.tandemforactual.ui.generated.resources.home_customize
import app.tandemforactual.ui.generated.resources.home_layout_more_title
import app.tandemforactual.ui.generated.resources.local_data_on_device
import app.tandemforactual.ui.generated.resources.local_data_storage
import app.tandemforactual.ui.generated.resources.notifications_allow
import app.tandemforactual.ui.generated.resources.notifications_bank_sync
import app.tandemforactual.ui.generated.resources.notifications_card_payments
import app.tandemforactual.ui.generated.resources.notifications_encrypted_details
import app.tandemforactual.ui.generated.resources.notifications_large_transactions
import app.tandemforactual.ui.generated.resources.notifications_money
import app.tandemforactual.ui.generated.resources.notifications_needs_review
import app.tandemforactual.ui.generated.resources.notifications_other_devices
import app.tandemforactual.ui.generated.resources.notifications_overspending
import app.tandemforactual.ui.generated.resources.notifications_price_rise
import app.tandemforactual.ui.generated.resources.notifications_quiet_hours
import app.tandemforactual.ui.generated.resources.notifications_receipt_photos
import app.tandemforactual.ui.generated.resources.notifications_rejected_edits
import app.tandemforactual.ui.generated.resources.notifications_sync_and_safety
import app.tandemforactual.ui.generated.resources.notifications_sync_reminders
import app.tandemforactual.ui.generated.resources.payment_formats_title
import app.tandemforactual.ui.generated.resources.planning_sync_backend_title
import app.tandemforactual.ui.generated.resources.recovery_key_section
import app.tandemforactual.ui.generated.resources.recovery_key_title
import app.tandemforactual.ui.generated.resources.security_app_access
import app.tandemforactual.ui.generated.resources.security_biometric_unlock
import app.tandemforactual.ui.generated.resources.security_hide_amounts
import app.tandemforactual.ui.generated.resources.security_hide_names
import app.tandemforactual.ui.generated.resources.security_lock_editing
import app.tandemforactual.ui.generated.resources.security_lock_editing_detail
import app.tandemforactual.ui.generated.resources.security_privacy
import app.tandemforactual.ui.generated.resources.security_shake_to_hide
import app.tandemforactual.ui.generated.resources.security_two_finger_tap
import app.tandemforactual.ui.generated.resources.server_custom_headers
import app.tandemforactual.ui.generated.resources.server_sign_out
import app.tandemforactual.ui.generated.resources.settings_about
import app.tandemforactual.ui.generated.resources.settings_appearance
import app.tandemforactual.ui.generated.resources.settings_budget_preferences
import app.tandemforactual.ui.generated.resources.settings_export_backup
import app.tandemforactual.ui.generated.resources.settings_local_data
import app.tandemforactual.ui.generated.resources.settings_notifications
import app.tandemforactual.ui.generated.resources.settings_receipts_backups
import app.tandemforactual.ui.generated.resources.settings_receipts_keep
import app.tandemforactual.ui.generated.resources.settings_receipts_keeping
import app.tandemforactual.ui.generated.resources.settings_receipts_title
import app.tandemforactual.ui.generated.resources.settings_search_keywords_lock_editing
import app.tandemforactual.ui.generated.resources.settings_search_keywords_what_counts
import app.tandemforactual.ui.generated.resources.settings_security
import app.tandemforactual.ui.generated.resources.settings_server_device
import app.tandemforactual.ui.generated.resources.settings_sync_preferences
import app.tandemforactual.ui.generated.resources.settings_what_counts
import app.tandemforactual.ui.generated.resources.setup_alerts_bills
import app.tandemforactual.ui.generated.resources.setup_alerts_uncategorized
import app.tandemforactual.ui.generated.resources.setup_server
import app.tandemforactual.ui.generated.resources.sync_conflict_this_device
import app.tandemforactual.ui.generated.resources.watch_after_unlock
import app.tandemforactual.ui.generated.resources.watch_bill_on_glance
import app.tandemforactual.ui.generated.resources.watch_categories_on_glance
import app.tandemforactual.ui.generated.resources.watch_per_day_first
import app.tandemforactual.ui.generated.resources.watch_pinned
import app.tandemforactual.ui.generated.resources.watch_quick_add
import app.tandemforactual.ui.generated.resources.watch_title
import app.tandemforactual.ui.generated.resources.what_counts_contributions
import app.tandemforactual.ui.generated.resources.what_counts_crypto
import app.tandemforactual.ui.generated.resources.what_counts_hidden
import app.tandemforactual.ui.generated.resources.what_counts_investments
import app.tandemforactual.ui.generated.resources.what_counts_loans
import app.tandemforactual.ui.generated.resources.what_counts_net_worth
import app.tandemforactual.ui.generated.resources.what_counts_retirement
import app.tandemforactual.ui.generated.resources.what_counts_spending
import com.composables.icons.lucide.Bell
import com.composables.icons.lucide.CloudSync
import com.composables.icons.lucide.Database
import com.composables.icons.lucide.FileDown
import com.composables.icons.lucide.Info
import com.composables.icons.lucide.KeyRound
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Palette
import com.composables.icons.lucide.Receipt
import com.composables.icons.lucide.Scale
import com.composables.icons.lucide.ShieldCheck
import com.composables.icons.lucide.Smartphone
import com.composables.icons.lucide.Sparkles
import com.composables.icons.lucide.WalletCards
import com.composables.icons.lucide.Watch
import com.composables.icons.lucide.Zap
import org.jetbrains.compose.resources.StringResource

/** The sections and switches on the pages Settings opens, each found under its page and opening it. */
internal fun settingsPageEntries(scope: SettingsSearchScope): List<SettingsEntry> =
    generalPages() +
        budgetPages().takeIf { scope.budget }.orEmpty() +
        privacyAndDataPages() +
        connectionAndSupportPages() +
        optionalPages(scope) +
        settingsRowEntries(scope) +
        encryptionEntries(scope)

/** The background sync switch, which is titled for what an encrypted budget allows, and the rows only one adds. */
private fun encryptionEntries(scope: SettingsSearchScope): List<SettingsEntry> {
    val sync = if (scope.encrypted && scope.platform.shortcuts) Res.string.budget_read_locked_title else Res.string.budget_sync_locked_title
    val syncRows = listOfNotNull(sync, Res.string.budget_widget_amounts_title.takeIf { scope.encrypted }).toTypedArray()
    val alerts = Res.string.notifications_encrypted_details
    return page(AppRoute.SYNC_PREFERENCES, Res.string.settings_sync_preferences, Lucide.CloudSync, *syncRows)
        .takeIf { scope.budget }
        .orEmpty() +
        listOf(
            page(AppRoute.NOTIFICATIONS, Res.string.settings_notifications, Lucide.Bell, alerts),
            page(AppRoute.SECURITY_PRIVACY, Res.string.settings_security, Lucide.ShieldCheck, Res.string.biometric_unlock_budget),
        ).flatten().takeIf { scope.encrypted }.orEmpty()
}

private fun generalPages(): List<SettingsEntry> =
    listOf(
        page(
            AppRoute.APPEARANCE,
            Res.string.settings_appearance,
            Lucide.Palette,
            Res.string.appearance_color_theme,
            Res.string.appearance_more_accents,
            Res.string.appearance_budget_layout,
            Res.string.appearance_theme,
            Res.string.appearance_high_contrast,
            Res.string.appearance_color_vision,
            Res.string.appearance_background_and_motion,
            Res.string.appearance_reduce_motion,
        ),
        page(
            AppRoute.NOTIFICATIONS,
            Res.string.settings_notifications,
            Lucide.Bell,
            Res.string.notifications_sync_and_safety,
            Res.string.notifications_sync_reminders,
            Res.string.notifications_needs_review,
            Res.string.notifications_rejected_edits,
            Res.string.notifications_other_devices,
            Res.string.notifications_bank_sync,
            Res.string.notifications_allow,
            Res.string.notifications_money,
            Res.string.notifications_overspending,
            Res.string.notifications_price_rise,
            Res.string.setup_alerts_uncategorized,
            Res.string.notifications_large_transactions,
            Res.string.setup_alerts_bills,
            Res.string.notifications_card_payments,
            Res.string.notifications_receipt_photos,
            Res.string.notifications_quiet_hours,
        ),
        page(
            AppRoute.HOME_LAYOUT,
            Res.string.home_customize,
            Lucide.Sparkles,
            Res.string.home_layout_more_title,
        ),
    ).flatten()

private fun budgetPages(): List<SettingsEntry> =
    listOf(
        page(
            AppRoute.BUDGET_PREFERENCES,
            Res.string.settings_budget_preferences,
            Lucide.WalletCards,
            Res.string.budget_pref_number_format,
            Res.string.budget_type,
            Res.string.budget_pref_planning,
        ),
        page(
            AppRoute.BUDGET_PREFERENCES,
            Res.string.settings_what_counts,
            Lucide.Scale,
            Res.string.what_counts_net_worth,
            Res.string.what_counts_retirement,
            Res.string.what_counts_crypto,
            Res.string.what_counts_investments,
            Res.string.what_counts_loans,
            Res.string.what_counts_spending,
            Res.string.what_counts_contributions,
            Res.string.what_counts_hidden,
        ),
        page(
            AppRoute.SYNC_PREFERENCES,
            Res.string.settings_sync_preferences,
            Lucide.CloudSync,
            Res.string.budget_pref_when_to_sync,
            Res.string.budget_pref_sync_on_open,
            Res.string.budget_pref_sync_over,
            Res.string.planning_sync_backend_title,
        ),
        page(
            AppRoute.SERVER_DEVICE,
            Res.string.settings_server_device,
            Lucide.Smartphone,
            Res.string.setup_server,
            Res.string.server_custom_headers,
            Res.string.sync_conflict_this_device,
            Res.string.server_sign_out,
        ),
    ).flatten() +
        SettingsEntry(
            Res.string.settings_what_counts,
            Res.string.settings_budget_preferences,
            Lucide.Scale,
            AppRoute.BUDGET_PREFERENCES,
            Res.string.settings_search_keywords_what_counts,
            kind = SettingsResultKind.ROW,
        )

private fun privacyAndDataPages(): List<SettingsEntry> =
    listOf(
        page(
            AppRoute.SECURITY_PRIVACY,
            Res.string.settings_security,
            Lucide.ShieldCheck,
            Res.string.security_privacy,
            Res.string.security_hide_amounts,
            Res.string.security_hide_names,
            Res.string.security_two_finger_tap,
            Res.string.security_shake_to_hide,
            Res.string.security_app_access,
            Res.string.security_biometric_unlock,
        ),
        page(
            AppRoute.EXPORT,
            Res.string.settings_export_backup,
            Lucide.FileDown,
            Res.string.backup_now,
            Res.string.backup_restore_section,
            Res.string.backup_restore_from_file,
            Res.string.export_section,
            Res.string.backup_automatic_section,
            Res.string.backup_encryption_section,
            Res.string.backup_encrypt,
        ),
        page(
            AppRoute.LOCAL_DATA,
            Res.string.settings_local_data,
            Lucide.Database,
            Res.string.local_data_storage,
            Res.string.local_data_on_device,
        ),
    ).flatten() +
        SettingsEntry(
            Res.string.security_lock_editing,
            Res.string.settings_security,
            Lucide.ShieldCheck,
            AppRoute.SECURITY_PRIVACY,
            Res.string.security_lock_editing_detail,
            Res.string.settings_search_keywords_lock_editing,
            kind = SettingsResultKind.ROW,
        )

private fun connectionAndSupportPages(): List<SettingsEntry> =
    listOf(
        page(
            AppRoute.AUTOMATION,
            Res.string.automation_title,
            Lucide.Zap,
            Res.string.automation_writes,
            Res.string.automation_review_first,
            Res.string.automation_reads,
            Res.string.payment_formats_title,
        ),
        page(
            AppRoute.ABOUT,
            Res.string.settings_about,
            Lucide.Info,
            Res.string.about_project,
            Res.string.about_services,
            Res.string.about_crash_reports,
        ),
    ).flatten()

private fun optionalPages(scope: SettingsSearchScope): List<SettingsEntry> =
    listOfNotNull(
        page(
            AppRoute.RECEIPT_PHOTOS,
            Res.string.settings_receipts_title,
            Lucide.Receipt,
            Res.string.settings_receipts_keeping,
            Res.string.settings_receipts_keep,
            Res.string.settings_receipts_backups,
        ).takeIf { scope.receipts },
        page(
            AppRoute.WATCH,
            Res.string.watch_title,
            Lucide.Watch,
            Res.string.watch_quick_add,
            Res.string.watch_after_unlock,
            Res.string.watch_per_day_first,
            Res.string.watch_bill_on_glance,
            Res.string.watch_categories_on_glance,
            Res.string.watch_pinned,
        ).takeIf { scope.watch },
        page(
            AppRoute.PLANNING_RECOVERY_KEY,
            Res.string.recovery_key_title,
            Lucide.KeyRound,
            Res.string.recovery_key_section,
        ).takeIf { scope.recoveryKey },
    ).flatten()

/** Each of [rows] found under the page [title], opening [route] at that row. */
internal fun page(
    route: AppRoute,
    title: StringResource,
    icon: ImageVector,
    vararg rows: StringResource,
): List<SettingsEntry> = rows.map { SettingsEntry(it, title, icon, route, kind = SettingsResultKind.ROW) }
