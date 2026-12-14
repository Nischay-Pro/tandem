@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.settings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import app.tandemforactual.data.store.MAX_WATCH_CATEGORIES
import app.tandemforactual.data.store.WatchMonthCategory
import app.tandemforactual.data.store.watchCategoryChoices
import app.tandemforactual.ui.core.format.platformTodayIsoDate
import app.tandemforactual.ui.core.platform.LocalWatchLinking
import app.tandemforactual.ui.core.platform.watchPaired
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.ui.settingsSwitchStatus
import app.tandemforactual.ui.design.cards.SurfaceCard
import app.tandemforactual.ui.design.feedback.InlineMessage
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.design.rows.DividerLine
import app.tandemforactual.ui.design.rows.ListRow
import app.tandemforactual.ui.design.rows.ListRowOptions
import app.tandemforactual.ui.design.rows.RowLeading
import app.tandemforactual.ui.design.rows.SectionCard
import app.tandemforactual.ui.design.templates.CheckBoxRow
import app.tandemforactual.ui.design.templates.PageColumn
import app.tandemforactual.ui.design.templates.ToggleRow
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.session_dot_pair
import app.tandemforactual.ui.generated.resources.watch_after_unlock
import app.tandemforactual.ui.generated.resources.watch_after_unlock_detail
import app.tandemforactual.ui.generated.resources.watch_bill_on_glance
import app.tandemforactual.ui.generated.resources.watch_bill_on_glance_detail
import app.tandemforactual.ui.generated.resources.watch_categories_on_glance
import app.tandemforactual.ui.generated.resources.watch_categories_on_glance_detail
import app.tandemforactual.ui.generated.resources.watch_detail
import app.tandemforactual.ui.generated.resources.watch_link_a_watch
import app.tandemforactual.ui.generated.resources.watch_per_day_first
import app.tandemforactual.ui.generated.resources.watch_per_day_first_detail
import app.tandemforactual.ui.generated.resources.watch_pinned
import app.tandemforactual.ui.generated.resources.watch_pinned_detail
import app.tandemforactual.ui.generated.resources.watch_pinned_empty
import app.tandemforactual.ui.generated.resources.watch_quick_add
import app.tandemforactual.ui.generated.resources.watch_quick_add_detail
import app.tandemforactual.ui.generated.resources.watch_quick_add_short
import app.tandemforactual.ui.generated.resources.watch_status_linked
import app.tandemforactual.ui.generated.resources.watch_status_pinned
import com.composables.icons.lucide.Info
import com.composables.icons.lucide.Lucide
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/**
 * What the paired watch shows and may add, and on a platform that links watches itself, the linked watches. The same
 * page serves every kind of watch; the platform decides when it appears.
 */
@Composable
internal fun WatchScreen(
    state: AppState,
    mobileSession: TandemMobileSession,
) {
    val settings = state.watchSettings
    val linking = LocalWatchLinking.current?.takeIf { it.canLink }
    PageColumn {
        InlineMessage(stringResource(Res.string.watch_detail), InlineMessageKind.INFO)
        linking?.let { LinkedWatchesSection(it, mobileSession.nowEpochMillis()) }
        SurfaceCard {
            ToggleRow(
                stringResource(Res.string.watch_quick_add),
                subtitle = stringResource(Res.string.watch_quick_add_detail),
                checked = settings.quickAddEnabled,
                onChange = { state.watchSettings = state.watchSettings.copy(quickAddEnabled = it) },
            )
            DividerLine()
            ToggleRow(
                stringResource(Res.string.watch_after_unlock),
                subtitle = stringResource(Res.string.watch_after_unlock_detail),
                checked = settings.summaryAfterUnlock,
                onChange = { state.watchSettings = state.watchSettings.copy(summaryAfterUnlock = it) },
            )
            DividerLine()
            ToggleRow(
                stringResource(Res.string.watch_per_day_first),
                subtitle = stringResource(Res.string.watch_per_day_first_detail),
                checked = settings.perDayFirst,
                onChange = { state.watchSettings = state.watchSettings.copy(perDayFirst = it) },
            )
            DividerLine()
            ToggleRow(
                stringResource(Res.string.watch_bill_on_glance),
                subtitle = stringResource(Res.string.watch_bill_on_glance_detail),
                checked = settings.nextBillOnGlance,
                onChange = { state.watchSettings = state.watchSettings.copy(nextBillOnGlance = it) },
            )
            DividerLine()
            ToggleRow(
                stringResource(Res.string.watch_categories_on_glance),
                subtitle = stringResource(Res.string.watch_categories_on_glance_detail),
                checked = settings.categoriesOnGlance,
                onChange = { state.watchSettings = state.watchSettings.copy(categoriesOnGlance = it) },
            )
        }
        PinnedCategories(state, mobileSession)
    }
}

@Composable
private fun PinnedCategories(
    state: AppState,
    mobileSession: TandemMobileSession,
) {
    var choices by remember(state.selectedBudgetId) { mutableStateOf<List<WatchMonthCategory>>(emptyList()) }
    LaunchedEffect(state.selectedBudgetId, mobileSession.lastSyncSummary, mobileSession.databaseGeneration) {
        val repository = mobileSession.repository ?: return@LaunchedEffect
        choices = runCatching { watchCategoryChoices(repository, state.selectedBudgetId, platformTodayIsoDate()) }.getOrDefault(emptyList())
    }
    val pinned = state.watchSettings.pinnedCategoryIds
    SectionCard(stringResource(Res.string.watch_pinned), detail = stringResource(Res.string.watch_pinned_detail)) {
        if (choices.isEmpty()) {
            ListRow(
                stringResource(Res.string.watch_pinned_empty),
                null,
                leading = RowLeading.Icon(Lucide.Info),
                options = ListRowOptions(showChevron = false),
            )
        }
        choices.forEachIndexed { index, category ->
            if (index > 0) DividerLine()
            val checked = category.id in pinned
            CheckBoxRow(
                title = category.name,
                subtitle = category.group,
                checked = checked,
                enabled = checked || pinned.size < MAX_WATCH_CATEGORIES,
                onChange = { state.watchSettings = state.watchSettings.pinning(category.id, it) },
            )
        }
    }
}

@Composable
internal fun watchStatus(state: AppState): String {
    val settings = state.watchSettings
    val quickAdd = settingsSwitchStatus(listOf(Res.string.watch_quick_add_short to settings.quickAddEnabled))
    if (settings.pinnedCategoryIds.isEmpty()) return quickAdd
    val pinned = settings.pinnedCategoryIds.size
    return stringResource(Res.string.session_dot_pair, quickAdd, pluralStringResource(Res.plurals.watch_status_pinned, pinned, pinned))
}

/** Whether Settings offers the Watch page: wherever this device can link a watch, linked or not, or while one is paired. */
@Composable
internal fun watchPageShown(): Boolean = LocalWatchLinking.current?.canLink == true || watchPaired()

/** The Watch row's status: Link a watch until one is linked, then how many are linked beside the watch settings. */
@Composable
internal fun watchRowStatus(state: AppState): String {
    val linking = LocalWatchLinking.current?.takeIf { it.canLink } ?: return watchStatus(state)
    val linked by linking.linkedCount.collectAsState()
    if (linked == 0) return stringResource(Res.string.watch_link_a_watch)
    return stringResource(
        Res.string.session_dot_pair,
        pluralStringResource(Res.plurals.watch_status_linked, linked, linked),
        watchStatus(state),
    )
}
