package app.tandemforactual.ui.feature.settings

import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.backup_automatic_section
import app.tandemforactual.ui.generated.resources.backup_encrypt
import app.tandemforactual.ui.generated.resources.backup_now
import app.tandemforactual.ui.generated.resources.backup_restore_from_file
import app.tandemforactual.ui.generated.resources.server_checked_at
import app.tandemforactual.ui.generated.resources.server_checked_just_now
import app.tandemforactual.ui.generated.resources.server_checking
import app.tandemforactual.ui.generated.resources.settings_budget_preferences
import app.tandemforactual.ui.generated.resources.settings_export_backup
import app.tandemforactual.ui.generated.resources.settings_receipts_backups
import app.tandemforactual.ui.generated.resources.settings_receipts_title
import app.tandemforactual.ui.generated.resources.settings_section_budget_sync
import app.tandemforactual.ui.generated.resources.settings_section_privacy
import app.tandemforactual.ui.generated.resources.settings_what_counts
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SettingsSearchTest {
    private fun entry(
        title: String,
        section: String,
        keywords: String = "",
    ): ResolvedSettingsEntry {
        val index = settingsIndex(includeWatch = false)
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
    fun titlesThatStartWithTheQueryComeFirst() {
        val results = matchSettings(listOf(entries[2], entries[3]), "s")
        assertEquals(listOf("Sync preferences", "Export and backup"), results.map { it.title })
    }

    @Test
    fun theIndexCoversEverySettingsPageAndHidesWhatTheBudgetCantUse() {
        val all = settingsIndex(includeWatch = true)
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
                ),
            ),
        )
        assertFalse(AppRoute.WATCH in settingsIndex(includeWatch = false).mapNotNull { it.route })
        assertFalse(AppRoute.PLANNING_RECOVERY_KEY in routes)
        val recoveryKey =
            settingsIndex(includeWatch = false, includeRecoveryKey = true).single { it.route == AppRoute.PLANNING_RECOVERY_KEY }
        assertEquals(Res.string.settings_section_privacy, recoveryKey.section)
        val sample = settingsIndex(includeWatch = false, includeBudget = false)
        assertTrue(sample.none { it.section == Res.string.settings_section_budget_sync })
        assertTrue(sample.isNotEmpty())
        assertTrue(AppRoute.RECEIPT_PHOTOS in routes)
        assertFalse(AppRoute.RECEIPT_PHOTOS in sample.mapNotNull { it.route })
        val noBudget = settingsIndex(includeWatch = false, includeReceipts = false).mapNotNull { it.route }
        assertFalse(AppRoute.RECEIPT_PHOTOS in noBudget)
        assertTrue(AppRoute.BUDGET_PREFERENCES in noBudget)
    }

    @Test
    fun settingsInsideAPageAreFoundByTheirOwnNameUnderThatPage() {
        val index = settingsIndex(includeWatch = false)
        assertEquals(
            listOf(
                Res.string.backup_now,
                Res.string.backup_automatic_section,
                Res.string.backup_encrypt,
                Res.string.backup_restore_from_file,
            ),
            index.filter { it.route == AppRoute.EXPORT && it.section == Res.string.settings_export_backup }.map { it.title },
        )
        val whatCounts = index.single { it.title == Res.string.settings_what_counts }
        assertEquals(Res.string.settings_budget_preferences, whatCounts.section)
        assertEquals(AppRoute.BUDGET_PREFERENCES, whatCounts.route)
        val receipts = index.single { it.title == Res.string.settings_receipts_backups }
        assertEquals(Res.string.settings_receipts_title, receipts.section)
        assertEquals(AppRoute.RECEIPT_PHOTOS, receipts.route)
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
