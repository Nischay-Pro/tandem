package app.tandemforactual.ui.feature.settings

import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.design.rows.RowJump
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.about_crash_reports_delete
import app.tandemforactual.ui.generated.resources.about_crash_reports_share
import app.tandemforactual.ui.generated.resources.appearance_use_device_setting
import app.tandemforactual.ui.generated.resources.automation_apps_title
import app.tandemforactual.ui.generated.resources.automation_setup_shortcuts_title
import app.tandemforactual.ui.generated.resources.automation_setup_tasker_title
import app.tandemforactual.ui.generated.resources.backup_automatic_section
import app.tandemforactual.ui.generated.resources.backup_encrypt
import app.tandemforactual.ui.generated.resources.backup_encryption_section
import app.tandemforactual.ui.generated.resources.backup_network_title
import app.tandemforactual.ui.generated.resources.backup_now
import app.tandemforactual.ui.generated.resources.backup_restore_from_file
import app.tandemforactual.ui.generated.resources.backup_restore_section
import app.tandemforactual.ui.generated.resources.backup_save_to
import app.tandemforactual.ui.generated.resources.backup_schedule_title
import app.tandemforactual.ui.generated.resources.backup_webdav_upload
import app.tandemforactual.ui.generated.resources.budget_read_locked_title
import app.tandemforactual.ui.generated.resources.budget_sync_locked_title
import app.tandemforactual.ui.generated.resources.budget_widget_amounts_title
import app.tandemforactual.ui.generated.resources.export_csv_row
import app.tandemforactual.ui.generated.resources.export_section
import app.tandemforactual.ui.generated.resources.home_layout_reset
import app.tandemforactual.ui.generated.resources.local_data_delete_from_server
import app.tandemforactual.ui.generated.resources.local_data_other_attention
import app.tandemforactual.ui.generated.resources.notification_capture_apps
import app.tandemforactual.ui.generated.resources.notification_capture_title
import app.tandemforactual.ui.generated.resources.notifications_app_icon_badge
import app.tandemforactual.ui.generated.resources.notifications_break_through_focus
import app.tandemforactual.ui.generated.resources.notifications_encrypted_details
import app.tandemforactual.ui.generated.resources.planning_sync_change_folder
import app.tandemforactual.ui.generated.resources.planning_sync_change_webdav
import app.tandemforactual.ui.generated.resources.recovery_key_qr_show
import app.tandemforactual.ui.generated.resources.recovery_key_title
import app.tandemforactual.ui.generated.resources.server_check_connection
import app.tandemforactual.ui.generated.resources.server_checked_at
import app.tandemforactual.ui.generated.resources.server_checked_just_now
import app.tandemforactual.ui.generated.resources.server_checking
import app.tandemforactual.ui.generated.resources.server_network_security
import app.tandemforactual.ui.generated.resources.server_sign_in_again
import app.tandemforactual.ui.generated.resources.server_sign_out_locally
import app.tandemforactual.ui.generated.resources.settings_appearance
import app.tandemforactual.ui.generated.resources.settings_budget_preferences
import app.tandemforactual.ui.generated.resources.settings_export_backup
import app.tandemforactual.ui.generated.resources.settings_language
import app.tandemforactual.ui.generated.resources.settings_month_starts_on
import app.tandemforactual.ui.generated.resources.settings_receipts_age
import app.tandemforactual.ui.generated.resources.settings_receipts_backups
import app.tandemforactual.ui.generated.resources.settings_receipts_colour
import app.tandemforactual.ui.generated.resources.settings_receipts_delete_all
import app.tandemforactual.ui.generated.resources.settings_receipts_limit
import app.tandemforactual.ui.generated.resources.settings_receipts_quality
import app.tandemforactual.ui.generated.resources.settings_receipts_title
import app.tandemforactual.ui.generated.resources.settings_reports_and_insights
import app.tandemforactual.ui.generated.resources.settings_reset_personalization
import app.tandemforactual.ui.generated.resources.settings_sample_data
import app.tandemforactual.ui.generated.resources.settings_section_budget_sync
import app.tandemforactual.ui.generated.resources.settings_section_privacy
import app.tandemforactual.ui.generated.resources.settings_what_counts
import app.tandemforactual.ui.generated.resources.tap_to_pay
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.jetbrains.compose.resources.StringResource

class SettingsSearchTest {
    private fun scope(
        watch: Boolean = false,
        budget: Boolean = true,
        recoveryKey: Boolean = false,
        receipts: Boolean = true,
        reset: Boolean = false,
    ) = SettingsSearchScope(watch, budget, recoveryKey, receipts, reset)

    private fun entry(
        title: String,
        section: String,
        keywords: String = "",
    ): ResolvedSettingsEntry {
        val index = settingsIndex(scope())
        return ResolvedSettingsEntry(index.first(), title, section, keywords)
    }

    private val entries =
        listOf(
            entry("Appearance", "General", "theme dark light"),
            entry("Privacy and security", "Privacy and security", "biometric fingerprint face lock"),
            entry("Export and backup", "Your data", "backup restore csv passphrase"),
            entry("Sync preferences", "Budget and sync", "background sync wi-fi"),
        )

    @Test
    fun everyWordHasToMatchTitleSectionOrKeywords() {
        assertEquals(listOf("Privacy and security"), matchSettings(entries, "fingerprint").map { it.title })
        assertEquals(listOf("Privacy and security"), matchSettings(entries, "  Face   LOCK ").map { it.title })
        assertEquals(listOf("Appearance"), matchSettings(entries, "general dark").map { it.title })
        assertTrue(matchSettings(entries, "fingerprint csv").isEmpty())
        assertTrue(matchSettings(entries, "   ").isEmpty())
    }

    @Test
    fun titlesThatStartWithTheQueryComeFirstThenTitlesThatHoldIt() {
        val results = matchSettings(listOf(entries[2], entries[3]), "s")
        assertEquals(listOf("Sync preferences", "Export and backup"), results.map { it.title })
        val month =
            listOf(
                entry("Spending trends", "Reports", "month start"),
                entry("Start on a weekday", "Reports and insights", "month"),
                entry("Month starts on", "Reports and insights"),
            )
        assertEquals(listOf("Start on a weekday", "Month starts on", "Spending trends"), matchSettings(month, "start").map { it.title })
    }

    @Test
    fun theIndexCoversEverySettingsPageAndHidesWhatTheBudgetCantUse() {
        val all = settingsIndex(scope(watch = true))
        val routes = all.mapNotNull { it.route }.toSet()
        assertTrue(
            routes.containsAll(
                setOf(
                    AppRoute.APPEARANCE,
                    AppRoute.NOTIFICATIONS,
                    AppRoute.SERVER_DEVICE,
                    AppRoute.SECURITY_PRIVACY,
                    AppRoute.EXPORT,
                    AppRoute.AUTOMATION,
                    AppRoute.WATCH,
                    AppRoute.ABOUT,
                    AppRoute.RECEIPT_PHOTOS,
                ),
            ),
        )
        assertFalse(AppRoute.WATCH in settingsIndex(scope()).mapNotNull { it.route })
        assertFalse(AppRoute.PLANNING_RECOVERY_KEY in routes)
        val recoveryKey = settingsIndex(scope(recoveryKey = true)).filter { it.route == AppRoute.PLANNING_RECOVERY_KEY }
        assertEquals(
            listOf(Res.string.settings_section_privacy, Res.string.recovery_key_title, Res.string.recovery_key_title),
            recoveryKey.map { it.section },
        )
        val sample = settingsIndex(scope(budget = false, receipts = false))
        assertTrue(sample.none { it.section == Res.string.settings_section_budget_sync })
        assertTrue(sample.none { it.route in setOf(AppRoute.SERVER_DEVICE, AppRoute.BUDGET_PREFERENCES, AppRoute.RECEIPT_PHOTOS) })
        assertTrue(sample.isNotEmpty())
        val noReceipts = settingsIndex(scope(receipts = false)).mapNotNull { it.route }
        assertFalse(AppRoute.RECEIPT_PHOTOS in noReceipts)
        assertTrue(AppRoute.BUDGET_PREFERENCES in noReceipts)
        val reset = Res.string.settings_reset_personalization
        assertTrue(settingsIndex(scope()).none { it.title == reset })
        assertEquals(1, settingsIndex(scope(reset = true)).count { it.title == reset })
    }

    @Test
    fun rowsOnlySomeDevicesShowAreFoundOnlyOnThoseDevices() {
        val titles = { platform: SettingsSearchPlatform ->
            settingsIndex(SettingsSearchScope(false, true, false, true, false, platform.shortcuts, platform)).map { it.title }
        }
        val none = titles(SettingsSearchPlatform(false, false, false, false, false))
        val all = titles(SettingsSearchPlatform(true, true, true, true, true, true))
        val platformOnly =
            listOf(
                Res.string.notifications_app_icon_badge,
                Res.string.notifications_break_through_focus,
                Res.string.tap_to_pay,
                Res.string.budget_read_locked_title,
                Res.string.automation_apps_title,
                Res.string.notification_capture_title,
            )
        assertTrue(platformOnly.none { it in none })
        assertTrue(platformOnly.all { it in all })
        assertTrue(Res.string.automation_setup_tasker_title in none && Res.string.automation_setup_shortcuts_title in all)
        assertFalse(Res.string.notifications_app_icon_badge in settingsIndex(scope()).map { it.title })
        assertTrue(Res.string.settings_sample_data in settingsIndex(scope(budget = false)).map { it.title })
        assertFalse(Res.string.settings_sample_data in settingsIndex(scope()).map { it.title })
    }

    @Test
    fun settingsInsideAPageAreFoundByTheirOwnNameUnderThatPage() {
        val index = settingsIndex(scope())
        assertEquals(
            listOf(
                Res.string.backup_now,
                Res.string.backup_restore_section,
                Res.string.backup_restore_from_file,
                Res.string.export_section,
                Res.string.backup_automatic_section,
                Res.string.backup_encryption_section,
                Res.string.backup_encrypt,
                Res.string.export_csv_row,
                Res.string.backup_schedule_title,
                Res.string.backup_save_to,
                Res.string.backup_webdav_upload,
                Res.string.backup_network_title,
            ),
            index.filter { it.route == AppRoute.EXPORT && it.section == Res.string.settings_export_backup }.map { it.title },
        )
        val whatCounts = index.single { it.title == Res.string.settings_what_counts }
        assertEquals(Res.string.settings_budget_preferences, whatCounts.section)
        assertEquals(AppRoute.BUDGET_PREFERENCES, whatCounts.route)
        val receipts = index.single { it.title == Res.string.settings_receipts_backups }
        assertEquals(Res.string.settings_receipts_title, receipts.section)
        assertEquals(AppRoute.RECEIPT_PHOTOS, receipts.route)
        val monthStart = index.single { it.title == Res.string.settings_month_starts_on }
        assertEquals(Res.string.settings_reports_and_insights, monthStart.section)
        assertNull(monthStart.route)
    }

    @Test
    fun eachKindOfResultTakesTheUserToItsSetting() {
        val index = settingsIndex(scope())
        val opened = mutableListOf<AppRoute>()
        var cleared = 0
        val navigation =
            AppNavigation(
                open = { opened += it },
                reset = {},
                replaceTop = {},
                newTransaction = {},
                selectTab = {},
                back = {},
                backToList = {},
            )
        val jump = RowJump()
        val open = { title: StringResource, shown: String ->
            openSettingsResult(ResolvedSettingsEntry(index.first { it.title == title }, shown, "", ""), navigation, jump) { cleared += 1 }
        }

        open(Res.string.settings_appearance, "Appearance")
        assertEquals(listOf(AppRoute.APPEARANCE), opened)
        assertNull(jump.pending)
        assertEquals(0, cleared)

        open(Res.string.settings_language, "Language")
        assertEquals(1, cleared)
        assertEquals("Language", jump.pending?.title)
        assertEquals(true, jump.pending?.opens)

        open(Res.string.settings_month_starts_on, "Month starts on")
        assertEquals(2, cleared)
        assertEquals("Month starts on", jump.pending?.title)
        assertEquals(false, jump.pending?.opens)

        open(Res.string.backup_now, "Back up now")
        assertEquals(listOf(AppRoute.APPEARANCE, AppRoute.EXPORT), opened)
        assertEquals(2, cleared)
        assertEquals("Back up now", jump.pending?.title)
        assertEquals(false, jump.pending?.opens)

        assertNull(jump.pending?.fallback)

        val saveTo = index.first { it.title == Res.string.backup_save_to }
        openSettingsResult(ResolvedSettingsEntry(saveTo, "Save to", "", "", "Schedule"), navigation, jump) { cleared += 1 }
        assertEquals(AppRoute.EXPORT, opened.last())
        assertEquals("Save to", jump.pending?.title)
        assertEquals("Schedule", jump.pending?.fallback)

        openSettingsResult(ResolvedSettingsEntry(index.first(), "Appearance", "", ""), navigation, jump = null) { cleared += 1 }
        assertEquals(AppRoute.APPEARANCE, opened.last())
    }

    @Test
    fun aRowShownOnlyWhileASwitchIsOnJumpsToThatSwitchOnTheSamePage() {
        val index =
            settingsIndex(
                SettingsSearchScope(true, true, true, true, true, true, SettingsSearchPlatform(true, true, false, true, true, true)),
            )
        val revealed = index.filter { revealingRow(it.title) != null }
        assertEquals(
            setOf(
                Res.string.backup_save_to,
                Res.string.backup_webdav_upload,
                Res.string.backup_network_title,
                Res.string.notifications_break_through_focus,
                Res.string.appearance_use_device_setting,
                Res.string.budget_widget_amounts_title,
                Res.string.server_check_connection,
                Res.string.server_network_security,
                Res.string.server_sign_in_again,
                Res.string.server_sign_out_locally,
                Res.string.local_data_delete_from_server,
                Res.string.local_data_other_attention,
                Res.string.planning_sync_change_webdav,
                Res.string.planning_sync_change_folder,
                Res.string.home_layout_reset,
                Res.string.about_crash_reports_share,
                Res.string.about_crash_reports_delete,
                Res.string.recovery_key_qr_show,
                Res.string.notification_capture_apps,
                Res.string.settings_receipts_quality,
                Res.string.settings_receipts_colour,
                Res.string.settings_receipts_age,
                Res.string.settings_receipts_limit,
                Res.string.settings_receipts_backups,
                Res.string.settings_receipts_delete_all,
            ),
            revealed.map { it.title }.toSet(),
        )
        revealed.forEach { row ->
            val switch = revealingRow(row.title)
            assertTrue(index.any { it.title == switch && it.route == row.route }, "${row.title.key} reveals from ${switch?.key}")
        }
        assertNull(revealingRow(Res.string.backup_now))
    }

    @Test
    fun rowsOnlyAnEncryptedBudgetShowsAreFoundOnlyWithOneOpen() {
        val titles = { encrypted: Boolean ->
            settingsIndex(SettingsSearchScope(false, true, false, true, false, encrypted)).map { it.title }
        }
        val rows = listOf(Res.string.budget_widget_amounts_title, Res.string.notifications_encrypted_details)
        assertTrue(rows.none { it in titles(false) })
        assertTrue(rows.all { it in titles(true) })
        assertEquals(listOf(1, 1), listOf(false, true).map { on -> titles(on).count { it == Res.string.budget_sync_locked_title } })
    }

    @Test
    fun searchIgnoresAccents() {
        val found = matchSettings(listOf(entry("Sécurité", "Réglages")), "securite reglages")
        assertEquals(listOf("Sécurité"), found.map { it.title })
    }

    @Test
    fun aConnectionCheckSaysJustNowForAMinuteThenTheTime() {
        val format = { millis: Long -> "at $millis" }
        assertEquals(uiText(Res.string.server_checking), connectionCheckedLabel(true, 0L, 0L, format))
        assertNull(connectionCheckedLabel(false, null, 0L, format))
        assertEquals(uiText(Res.string.server_checked_just_now), connectionCheckedLabel(false, 1_000L, 60_999L, format))
        assertEquals(uiText(Res.string.server_checked_at, "at 1000"), connectionCheckedLabel(false, 1_000L, 61_000L, format))
    }
}
