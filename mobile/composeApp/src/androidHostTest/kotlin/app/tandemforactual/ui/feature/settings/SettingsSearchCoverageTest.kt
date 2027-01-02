package app.tandemforactual.ui.feature.settings

import app.tandemforactual.ui.core.ui.externalConnections
import com.lemonappdev.konsist.api.Konsist
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Every row on the Settings page, and every section and switch on the pages it opens, is in the search index. */
class SettingsSearchCoverageTest {
    private val everything =
        SettingsSearchScope(
            watch = true,
            budget = true,
            recoveryKey = true,
            receipts = true,
            resetPersonalization = true,
            encrypted = true,
            platform = SettingsSearchPlatform(true, true, true, true, true, true),
        )

    private val entries =
        settingsIndex(everything) + listOf(true, false).flatMap { settingsIndex(SettingsSearchScope(false, it, false, false, false)) }

    private val indexed =
        entries
            .flatMap { listOf(it.title, it.section) + it.terms }
            .map { it.key }
            .toSet()

    @Test
    fun everyRowTitleSubtitleAndSectionIsInTheIndex() {
        val files = Konsist.scopeFromProduction("composeApp").files.filter { "/src/commonMain/" in it.path }
        val settingsFiles = files.filter { "/ui/feature/settings/" in it.path && SHEET_FILES.none { sheet -> it.path.endsWith(sheet) } }
        val shown =
            SETTINGS_PAGE_FILES.flatMap { path -> rowStrings(files.single { it.path.endsWith(path) }.text, SETTINGS_PAGE_ROW) } +
                (settingsFiles + (SUB_PAGE_FILES + BACKGROUND_SYNC_FILES).map { path -> files.single { it.path.endsWith(path) } })
                    .flatMap { rowStrings(it.text, SUB_PAGE_ROW) }
        assertTrue(
            listOf(
                "settings_month_starts_on",
                "settings_start_on_weekday_detail",
                "appearance_high_contrast",
                "settings_receipts_quality",
                "server_sign_in_again",
                "about_licenses",
            ).all { it in shown },
        )
        assertTrue(settingsFiles.size > SETTINGS_PAGE_FILES.size)
        val missing = shown.distinct().filterNot { it in indexed || it in MESSAGE_ROWS }
        assertEquals(emptyList<String>(), missing, "Settings rows search can't find")
    }

    @Test
    fun everyRowOnAndroidAndIosOnlyScreensIsInTheIndex() {
        val platformFiles =
            Konsist.scopeFromProduction("composeApp").files.filter { file ->
                PLATFORM_SOURCES.any { it in file.path } && "/ui/feature/" in file.path
            }
        assertTrue(platformFiles.any { it.path.endsWith("/AutomationSetupScreen.kt") })
        val missing = platformFiles.flatMap { rowStrings(it.text, SUB_PAGE_ROW) }.distinct().filterNot { it in indexed }
        assertEquals(emptyList<String>(), missing, "Android or iOS settings rows search can't find")
    }

    @Test
    fun everyResultHasADestination() {
        val files = Konsist.scopeFromProduction("composeApp").files.filter { "/src/commonMain/" in it.path }
        val settingsRows =
            (SETTINGS_PAGE_FILES + SAMPLE_CARD_FILE).flatMap { path ->
                rowStrings(files.single { it.path.endsWith(path) }.text, SETTINGS_PAGE_ROW)
            }
        assertTrue(entries.filter { it.kind == SettingsResultKind.PAGE }.all { it.route != null })
        assertTrue(entries.filter { it.kind == SettingsResultKind.SHEET }.all { it.route == null })
        assertTrue(entries.any { it.kind == SettingsResultKind.ROW && it.route != null })
        val noRow = entries.filter { it.route == null }.map { it.title.key }.filterNot { it in settingsRows }
        assertEquals(emptyList<String>(), noRow, "Settings search results with no row on the Settings page")
        val jumpTargets =
            Konsist
                .scopeFromProduction("composeApp")
                .files
                .filter { file -> MAIN_SOURCES.any { it in file.path } }
                .flatMap { rowStrings(it.text, JUMP_TARGET) }
                .toSet() + externalConnections.map { it.title.key } + INDIRECT_TITLES
        val unreachable =
            entries
                .filter { it.kind == SettingsResultKind.ROW && it.route != null }
                .map { it.title.key }
                .filterNot { it in jumpTargets }
        assertEquals(emptyList<String>(), unreachable, "Settings search results whose page has no row to jump to")
    }

    @Test
    fun everyConnectedServiceSwitchIsInTheIndex() {
        assertTrue(externalConnections.all { it.title.key in indexed && it.subtitle.key in indexed })
    }

    private fun rowStrings(
        text: String,
        row: Regex,
    ): List<String> = row.findAll(text).flatMap { match -> match.groupValues.drop(1).filter { it.isNotEmpty() } }.toList()

    private companion object {
        const val STRING = """stringResource\(\s*Res\.string\.(\w+)\s*\)"""
        val SETTINGS_PAGE_ROW =
            Regex(
                """\b(?:SectionCard|SettingsPageRow|ListRow|ToggleRow|Choice(?:Setting)?Row)\(\s*(?:title\s*=\s*)?$STRING(?:,\s*(?:subtitle\s*=\s*)?$STRING)?""",
            )
        val SUB_PAGE_ROW =
            Regex(
                """\b(?:SectionCard|ToggleRow|CheckBoxRow|ListRow)\(\s*(?:title\s*=\s*)?$STRING|\bChoice(?:Setting)?Row\(\s*$STRING(?![^{]*\bselected\s*=)""",
            )
        val SETTINGS_PAGE_FILES =
            listOf("SettingsScreen.kt", "GeneralSettingsRows.kt", "StartPreferencesSection.kt").map { "/ui/feature/settings/$it" }
        val BACKGROUND_SYNC_FILES = listOf("BackgroundSyncToggle.kt", "EncryptedBackgroundSync.kt").map { "/ui/core/ui/$it" }
        val PLATFORM_SOURCES = listOf("/src/androidMain/", "/src/iosMain/")
        val MAIN_SOURCES = PLATFORM_SOURCES + "/src/commonMain/"
        val JUMP_TARGET =
            Regex(
                """\b(?:SectionCard|ToggleRow|CheckBoxRow|ListRow|Choice(?:Setting)?Row|SettingsPageRow)\(\s*(?:title\s*=\s*)?$STRING|\browJumpTarget\(\s*$STRING""",
            )
        val INDIRECT_TITLES =
            setOf(
                "budget_read_locked_title",
                "server_sign_out_and_erase",
                "server_sign_out_locally",
                "automation_setup_shortcuts_title",
                "automation_setup_tasker_title",
            )
        val SHEET_FILES = listOf("/FreshStartSheet.kt", "/MigrationWizardSheet.kt", "/MigrationWizardSteps.kt", "/PaymentFormatSheet.kt")
        const val SAMPLE_CARD_FILE = "/ui/feature/settings/SampleBudgetCard.kt"
        val MESSAGE_ROWS =
            setOf(
                "watch_pinned_empty",
                "backup_made_when_open",
                "about_crash_reports_none",
                "backup_restore_running",
                // Shown only while receipt photos wait to be kept or removed.
                "settings_receipts_due_title",
                "settings_receipts_due_keep",
                "settings_receipts_due_remove",
            )
        val SUB_PAGE_FILES =
            listOf(
                "budget/BudgetPreferenceScreen.kt",
                "budget/BudgetTypeSection.kt",
                "budget/WhatCountsSections.kt",
                "budget/PlanningSyncChoices.kt",
                "export/ExportScreen.kt",
                "export/AutomaticBackupCard.kt",
                "export/BackupEncryption.kt",
                "about/LocalDataScreen.kt",
                "about/DeleteFromServerCard.kt",
                "about/AboutScreen.kt",
                "about/ConnectedServices.kt",
                "home/HomeLayoutScreen.kt",
            ).map { "/ui/feature/$it" }
    }
}
