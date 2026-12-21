package app.tandemforactual.ui.feature.settings

import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.backup_automatic_section
import app.tandemforactual.ui.generated.resources.backup_encrypt
import app.tandemforactual.ui.generated.resources.backup_encryption_section
import app.tandemforactual.ui.generated.resources.backup_now
import app.tandemforactual.ui.generated.resources.backup_restore_from_file
import app.tandemforactual.ui.generated.resources.backup_restore_section
import app.tandemforactual.ui.generated.resources.export_section
import app.tandemforactual.ui.generated.resources.recovery_key_title
import app.tandemforactual.ui.generated.resources.server_checked_at
import app.tandemforactual.ui.generated.resources.server_checked_just_now
import app.tandemforactual.ui.generated.resources.server_checking
import app.tandemforactual.ui.generated.resources.settings_budget_preferences
import app.tandemforactual.ui.generated.resources.settings_export_backup
import app.tandemforactual.ui.generated.resources.settings_month_starts_on
import app.tandemforactual.ui.generated.resources.settings_receipts_backups
import app.tandemforactual.ui.generated.resources.settings_receipts_title
import app.tandemforactual.ui.generated.resources.settings_reports_and_insights
import app.tandemforactual.ui.generated.resources.settings_reset_personalization
import app.tandemforactual.ui.generated.resources.settings_section_budget_sync
import app.tandemforactual.ui.generated.resources.settings_section_privacy
import app.tandemforactual.ui.generated.resources.settings_what_counts
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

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
        assertEquals(listOf(Res.string.settings_section_privacy, Res.string.recovery_key_title), recoveryKey.map { it.section })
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
    fun aConnectionCheckSaysJustNowForAMinuteThenTheTime() {
        val format = { millis: Long -> "at $millis" }
        assertEquals(uiText(Res.string.server_checking), connectionCheckedLabel(true, 0L, 0L, format))
        assertNull(connectionCheckedLabel(false, null, 0L, format))
        assertEquals(uiText(Res.string.server_checked_just_now), connectionCheckedLabel(false, 1_000L, 60_999L, format))
        assertEquals(uiText(Res.string.server_checked_at, "at 1000"), connectionCheckedLabel(false, 1_000L, 61_000L, format))
    }
}
