@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.settings

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import app.tandemforactual.ui.core.automation.automationViaShortcuts
import app.tandemforactual.ui.core.platform.appIconBadgeSupported
import app.tandemforactual.ui.core.platform.timeSensitiveAlertsSupported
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
import app.tandemforactual.ui.generated.resources.settings_search_label
import app.tandemforactual.ui.generated.resources.settings_search_no_results
import app.tandemforactual.ui.generated.resources.settings_search_placeholder
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Search
import com.composables.icons.lucide.SearchX
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/** One place in Settings that search can find; with no [route] it lives on the Settings page itself. */
internal class SettingsEntry(
    val title: StringResource,
    val section: StringResource,
    val icon: ImageVector,
    val route: AppRoute? = null,
    vararg terms: StringResource,
) {
    /** The row’s subtitle and related words, found but not shown. */
    val terms: List<StringResource> = terms.toList()
}

/** A [SettingsEntry] with its words in the device language, ready to match. */
internal class ResolvedSettingsEntry(
    val entry: SettingsEntry,
    val title: String,
    val section: String,
    val keywords: String,
)

/** Which settings the current budget and device show, so search only finds those. */
internal class SettingsSearchScope(
    val watch: Boolean,
    val budget: Boolean,
    val recoveryKey: Boolean,
    val receipts: Boolean,
    val resetPersonalization: Boolean,
    val platform: SettingsSearchPlatform = SettingsSearchPlatform(),
)

/** The sections only some devices add to the pages Settings opens. */
internal class SettingsSearchPlatform(
    val appIconBadge: Boolean = appIconBadgeSupported,
    val focusAlerts: Boolean = timeSensitiveAlertsSupported,
    val shortcuts: Boolean = automationViaShortcuts,
    val automationApps: Boolean = false,
    val notificationCapture: Boolean = false,
)

/** The entries whose title, section or keywords hold every word of [query]: titles that start with it, then titles that hold it. */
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
        }.sortedBy { matchRank(normalizeSearch(it.title), words) }
}

private fun matchRank(
    title: String,
    words: List<String>,
): Int =
    when {
        title.startsWith(words.first()) -> 0
        words.all { it in title } -> 1
        else -> 2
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
    scope: SettingsSearchScope,
    navigation: AppNavigation,
    onClear: () -> Unit,
) {
    val resolved =
        settingsIndex(scope).map { entry ->
            ResolvedSettingsEntry(
                entry,
                stringResource(entry.title),
                stringResource(entry.section),
                entry.terms.map { stringResource(it) }.joinToString(" "),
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
