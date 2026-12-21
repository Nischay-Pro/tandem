package app.tandemforactual.ui.feature.settings

import com.lemonappdev.konsist.api.Konsist
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Every row on the Settings page, and every section and switch on the pages it opens, is in the search index. */
class SettingsSearchCoverageTest {
    private val everything =
        SettingsSearchScope(watch = true, budget = true, recoveryKey = true, receipts = true, resetPersonalization = true)

    @Test
    fun everyRowTitleSubtitleAndSectionIsInTheIndex() {
        val indexed = settingsIndex(everything).flatMap { listOf(it.title, it.section) + it.terms }.map { it.key }.toSet()
        val files = Konsist.scopeFromProduction("composeApp").files.filter { "/src/commonMain/" in it.path }
        val shown =
            SETTINGS_PAGE_FILES.flatMap { path -> rowStrings(files.single { it.path.endsWith(path) }.text, SETTINGS_PAGE_ROW) } +
                SUB_PAGE_FILES.flatMap { path -> rowStrings(files.single { it.path.endsWith(path) }.text, SUB_PAGE_ROW) }
        assertTrue(
            "settings_month_starts_on" in shown && "settings_start_on_weekday_detail" in shown && "appearance_high_contrast" in shown,
        )
        assertEquals(emptyList<String>(), shown.distinct().filterNot { it in indexed }, "Settings rows search can't find")
    }

    private fun rowStrings(
        text: String,
        row: Regex,
    ): List<String> = row.findAll(text).flatMap { match -> match.groupValues.drop(1).filter { it.isNotEmpty() } }.toList()

    private companion object {
        const val STRING = """stringResource\(\s*Res\.string\.(\w+)\s*\)"""
        val SETTINGS_PAGE_ROW =
            Regex(
                """\b(?:SectionCard|SettingsPageRow|ListRow|ToggleRow|ChoiceRow)\(\s*(?:title\s*=\s*)?$STRING(?:,\s*(?:subtitle\s*=\s*)?$STRING)?""",
            )
        val SUB_PAGE_ROW = Regex("""\b(?:SectionCard|ToggleRow)\(\s*(?:title\s*=\s*)?$STRING""")
        val SETTINGS_PAGE_FILES =
            listOf("SettingsScreen.kt", "GeneralSettingsRows.kt", "StartPreferencesSection.kt").map { "/ui/feature/settings/$it" }
        val SUB_PAGE_FILES =
            listOf(
                "settings/AppearanceScreen.kt",
                "settings/NotificationsScreen.kt",
                "settings/SecurityScreen.kt",
                "settings/ServerDeviceScreen.kt",
                "settings/CustomHeadersSection.kt",
                "settings/ReceiptPhotosSection.kt",
                "settings/WatchScreen.kt",
                "settings/AutomationScreen.kt",
                "settings/PaymentFormatsSection.kt",
                "settings/PlanningRecoveryKeyScreen.kt",
                "budget/BudgetPreferenceScreen.kt",
                "budget/BudgetTypeSection.kt",
                "budget/WhatCountsSections.kt",
                "budget/PlanningSyncChoices.kt",
                "budget/EncryptedBackgroundSync.kt",
                "export/ExportScreen.kt",
                "export/AutomaticBackupCard.kt",
                "export/BackupEncryption.kt",
                "about/LocalDataScreen.kt",
                "about/AboutScreen.kt",
                "about/ConnectedServices.kt",
                "home/HomeLayoutScreen.kt",
            ).map { "/ui/feature/$it" }
    }
}
