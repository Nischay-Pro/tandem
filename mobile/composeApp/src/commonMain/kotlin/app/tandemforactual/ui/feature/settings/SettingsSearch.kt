@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.settings

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.design.cards.SurfaceCard
import app.tandemforactual.ui.design.feedback.EmptyState
import app.tandemforactual.ui.design.rows.DividerLine
import app.tandemforactual.ui.design.rows.ListRow
import app.tandemforactual.ui.design.rows.RowLeading
import app.tandemforactual.ui.design.templates.TextFieldCard
import app.tandemforactual.ui.design.templates.TextFieldOptions
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.automation_title
import app.tandemforactual.ui.generated.resources.backup_automatic_section
import app.tandemforactual.ui.generated.resources.backup_encrypt
import app.tandemforactual.ui.generated.resources.backup_now
import app.tandemforactual.ui.generated.resources.backup_restore_from_file
import app.tandemforactual.ui.generated.resources.home_customize
import app.tandemforactual.ui.generated.resources.mode_advanced
import app.tandemforactual.ui.generated.resources.recovery_key_title
import app.tandemforactual.ui.generated.resources.settings_about
import app.tandemforactual.ui.generated.resources.settings_appearance
import app.tandemforactual.ui.generated.resources.settings_balance_after_save
import app.tandemforactual.ui.generated.resources.settings_budget_preferences
import app.tandemforactual.ui.generated.resources.settings_budget_rules
import app.tandemforactual.ui.generated.resources.settings_connected_services
import app.tandemforactual.ui.generated.resources.settings_export_backup
import app.tandemforactual.ui.generated.resources.settings_getting_started
import app.tandemforactual.ui.generated.resources.settings_keep_category_over_rules
import app.tandemforactual.ui.generated.resources.settings_language
import app.tandemforactual.ui.generated.resources.settings_local_data
import app.tandemforactual.ui.generated.resources.settings_manage_payees
import app.tandemforactual.ui.generated.resources.settings_notifications
import app.tandemforactual.ui.generated.resources.settings_permissions
import app.tandemforactual.ui.generated.resources.settings_receipts_backups
import app.tandemforactual.ui.generated.resources.settings_receipts_title
import app.tandemforactual.ui.generated.resources.settings_search_keywords_about
import app.tandemforactual.ui.generated.resources.settings_search_keywords_appearance
import app.tandemforactual.ui.generated.resources.settings_search_keywords_automation
import app.tandemforactual.ui.generated.resources.settings_search_keywords_budget
import app.tandemforactual.ui.generated.resources.settings_search_keywords_connected
import app.tandemforactual.ui.generated.resources.settings_search_keywords_export
import app.tandemforactual.ui.generated.resources.settings_search_keywords_local_data
import app.tandemforactual.ui.generated.resources.settings_search_keywords_permissions
import app.tandemforactual.ui.generated.resources.settings_search_keywords_receipts
import app.tandemforactual.ui.generated.resources.settings_search_keywords_recovery_key
import app.tandemforactual.ui.generated.resources.settings_search_keywords_security
import app.tandemforactual.ui.generated.resources.settings_search_keywords_server
import app.tandemforactual.ui.generated.resources.settings_search_keywords_start
import app.tandemforactual.ui.generated.resources.settings_search_keywords_sync
import app.tandemforactual.ui.generated.resources.settings_search_keywords_what_counts
import app.tandemforactual.ui.generated.resources.settings_search_label
import app.tandemforactual.ui.generated.resources.settings_search_no_results
import app.tandemforactual.ui.generated.resources.settings_search_placeholder
import app.tandemforactual.ui.generated.resources.settings_search_start
import app.tandemforactual.ui.generated.resources.settings_section_automation_connections
import app.tandemforactual.ui.generated.resources.settings_section_budget_sync
import app.tandemforactual.ui.generated.resources.settings_section_general
import app.tandemforactual.ui.generated.resources.settings_section_privacy
import app.tandemforactual.ui.generated.resources.settings_section_support
import app.tandemforactual.ui.generated.resources.settings_section_your_data
import app.tandemforactual.ui.generated.resources.settings_security
import app.tandemforactual.ui.generated.resources.settings_server_device
import app.tandemforactual.ui.generated.resources.settings_sync_preferences
import app.tandemforactual.ui.generated.resources.settings_tags
import app.tandemforactual.ui.generated.resources.settings_what_counts
import app.tandemforactual.ui.generated.resources.watch_title
import com.composables.icons.lucide.ArchiveRestore
import com.composables.icons.lucide.Bell
import com.composables.icons.lucide.BookOpen
import com.composables.icons.lucide.CalendarClock
import com.composables.icons.lucide.CloudSync
import com.composables.icons.lucide.Database
import com.composables.icons.lucide.DatabaseBackup
import com.composables.icons.lucide.FileDown
import com.composables.icons.lucide.Globe
import com.composables.icons.lucide.Hash
import com.composables.icons.lucide.Info
import com.composables.icons.lucide.KeyRound
import com.composables.icons.lucide.Languages
import com.composables.icons.lucide.ListChecks
import com.composables.icons.lucide.LockKeyhole
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Palette
import com.composables.icons.lucide.Receipt
import com.composables.icons.lucide.Scale
import com.composables.icons.lucide.Search
import com.composables.icons.lucide.SearchX
import com.composables.icons.lucide.ShieldCheck
import com.composables.icons.lucide.SlidersHorizontal
import com.composables.icons.lucide.Smartphone
import com.composables.icons.lucide.Sparkles
import com.composables.icons.lucide.Store
import com.composables.icons.lucide.WalletCards
import com.composables.icons.lucide.Watch
import com.composables.icons.lucide.Zap
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/** One place in Settings that search can find; with no [route] it lives on the Settings page itself. */
internal class SettingsEntry(
    val title: StringResource,
    val section: StringResource,
    val icon: ImageVector,
    val route: AppRoute? = null,
    val keywords: StringResource? = null,
)

/** A [SettingsEntry] with its words in the device language, ready to match. */
internal class ResolvedSettingsEntry(
    val entry: SettingsEntry,
    val title: String,
    val section: String,
    val keywords: String,
)

internal fun settingsIndex(
    includeWatch: Boolean,
    includeBudget: Boolean = true,
    includeRecoveryKey: Boolean = false,
    includeReceipts: Boolean = includeBudget,
): List<SettingsEntry> =
    generalEntries() +
        receiptPhotoEntries().takeIf { includeReceipts }.orEmpty() +
        budgetEntries().takeIf { includeBudget }.orEmpty() +
        privacyAndDataEntries(includeRecoveryKey) +
        connectionAndSupportEntries(includeWatch)

private fun generalEntries(): List<SettingsEntry> {
    val general = Res.string.settings_section_general
    return listOf(
        SettingsEntry(
            Res.string.settings_appearance,
            general,
            Lucide.Palette,
            AppRoute.APPEARANCE,
            Res.string.settings_search_keywords_appearance,
        ),
        SettingsEntry(Res.string.settings_language, general, Lucide.Languages),
        SettingsEntry(Res.string.settings_notifications, general, Lucide.Bell, AppRoute.NOTIFICATIONS),
        SettingsEntry(
            Res.string.settings_permissions,
            general,
            Lucide.ShieldCheck,
            AppRoute.APP_PERMISSIONS,
            Res.string.settings_search_keywords_permissions,
        ),
        SettingsEntry(Res.string.home_customize, general, Lucide.Sparkles, AppRoute.HOME_LAYOUT),
        SettingsEntry(Res.string.mode_advanced, general, Lucide.SlidersHorizontal),
        SettingsEntry(Res.string.settings_balance_after_save, general, Lucide.WalletCards),
        SettingsEntry(Res.string.settings_keep_category_over_rules, general, Lucide.ListChecks),
        SettingsEntry(Res.string.settings_search_start, general, Lucide.Sparkles, keywords = Res.string.settings_search_keywords_start),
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
        ),
        SettingsEntry(
            Res.string.settings_what_counts,
            Res.string.settings_budget_preferences,
            Lucide.Scale,
            AppRoute.BUDGET_PREFERENCES,
            Res.string.settings_search_keywords_what_counts,
        ),
        SettingsEntry(Res.string.settings_manage_payees, budget, Lucide.Store, AppRoute.MANAGE_PAYEES),
        SettingsEntry(Res.string.settings_tags, budget, Lucide.Hash, AppRoute.TAGS),
        SettingsEntry(Res.string.settings_budget_rules, budget, Lucide.ListChecks, AppRoute.BUDGET_RULES),
        SettingsEntry(
            Res.string.settings_sync_preferences,
            budget,
            Lucide.CloudSync,
            AppRoute.SYNC_PREFERENCES,
            Res.string.settings_search_keywords_sync,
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

private fun privacyAndDataEntries(includeRecoveryKey: Boolean): List<SettingsEntry> {
    val data = Res.string.settings_section_your_data
    val export = Res.string.settings_export_backup
    return listOfNotNull(
        SettingsEntry(
            Res.string.settings_security,
            Res.string.settings_section_privacy,
            Lucide.ShieldCheck,
            AppRoute.SECURITY_PRIVACY,
            Res.string.settings_search_keywords_security,
        ),
        SettingsEntry(
            Res.string.recovery_key_title,
            Res.string.settings_section_privacy,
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
        ),
        SettingsEntry(Res.string.backup_now, export, Lucide.DatabaseBackup, AppRoute.EXPORT),
        SettingsEntry(Res.string.backup_automatic_section, export, Lucide.CalendarClock, AppRoute.EXPORT),
        SettingsEntry(Res.string.backup_encrypt, export, Lucide.LockKeyhole, AppRoute.EXPORT),
        SettingsEntry(Res.string.backup_restore_from_file, export, Lucide.ArchiveRestore, AppRoute.EXPORT),
        SettingsEntry(
            Res.string.settings_local_data,
            data,
            Lucide.Database,
            AppRoute.LOCAL_DATA,
            Res.string.settings_search_keywords_local_data,
        ),
    )
}

private fun receiptPhotoEntries(): List<SettingsEntry> =
    listOf(
        SettingsEntry(
            Res.string.settings_receipts_title,
            Res.string.settings_section_your_data,
            Lucide.Receipt,
            AppRoute.RECEIPT_PHOTOS,
            Res.string.settings_search_keywords_receipts,
        ),
        SettingsEntry(Res.string.settings_receipts_backups, Res.string.settings_receipts_title, Lucide.Receipt, AppRoute.RECEIPT_PHOTOS),
    )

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
        SettingsEntry(Res.string.settings_getting_started, support, Lucide.BookOpen),
        SettingsEntry(Res.string.settings_about, support, Lucide.Info, AppRoute.ABOUT, Res.string.settings_search_keywords_about),
    )
}

/** The entries whose title, section or keywords hold every word of [query], titles that start with it first. */
internal fun matchSettings(
    entries: List<ResolvedSettingsEntry>,
    query: String,
): List<ResolvedSettingsEntry> {
    val words = normalizeSearch(query).split(' ').filter { it.isNotEmpty() }
    if (words.isEmpty()) return emptyList()
    return entries
        .filter { entry ->
            val text = normalizeSearch("${entry.title} ${entry.section} ${entry.keywords}")
            words.all { it in text }
        }.sortedBy { !normalizeSearch(it.title).startsWith(words.first()) }
}

private fun normalizeSearch(text: String): String =
    text
        .lowercase()
        .replace('’', '\'')
        .replace(Regex("[\\s,]+"), " ")
        .trim()

@Composable
internal fun SettingsSearchField(
    query: String,
    onQueryChange: (String) -> Unit,
) {
    TextFieldCard(
        stringResource(Res.string.settings_search_label),
        query,
        onQueryChange,
        TextFieldOptions(
            placeholder = stringResource(Res.string.settings_search_placeholder),
            leadingIcon = Lucide.Search,
            onClear = { onQueryChange("") },
        ),
    )
}

/** What matches [query], each opening its page, or clearing the search when it lives on the Settings page. */
@Composable
internal fun SettingsSearchResults(
    query: String,
    includeWatch: Boolean,
    includeBudget: Boolean,
    includeRecoveryKey: Boolean,
    includeReceipts: Boolean,
    navigation: AppNavigation,
    onClear: () -> Unit,
) {
    val resolved =
        settingsIndex(includeWatch, includeBudget, includeRecoveryKey, includeReceipts).map { entry ->
            ResolvedSettingsEntry(
                entry,
                stringResource(entry.title),
                stringResource(entry.section),
                entry.keywords?.let { stringResource(it) }.orEmpty(),
            )
        }
    val results = matchSettings(resolved, query)
    SurfaceCard {
        if (results.isEmpty()) {
            EmptyState(
                stringResource(Res.string.settings_search_no_results, query.trim()),
                modifier = Modifier.fillMaxWidth().padding(TandemSpacing.large),
                icon = Lucide.SearchX,
                centered = true,
            )
        }
        results.forEachIndexed { index, result ->
            if (index > 0) DividerLine()
            ListRow(
                result.title,
                result.section,
                leading = RowLeading.Icon(result.entry.icon),
                onClick = { result.entry.route?.let { navigation.open(it) } ?: onClear() },
            )
        }
    }
}
