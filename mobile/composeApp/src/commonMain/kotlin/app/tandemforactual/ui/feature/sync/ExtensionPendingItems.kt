package app.tandemforactual.ui.feature.sync

import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.runtime.Composable
import app.tandemforactual.data.planning.PRIVATE
import app.tandemforactual.data.planning.PendingPlanningChange
import app.tandemforactual.ui.core.NAME_FIELD
import app.tandemforactual.ui.core.PAYEE_NAME_FIELD
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.sync_section_extension
import app.tandemforactual.ui.generated.resources.sync_value_deleted
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Puzzle
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** Tandem extension records waiting for extension sync, each marked as extension data; they open Change history. */
internal fun LazyListScope.pendingExtensionItems(
    changes: List<PendingPlanningChange>,
    navigation: AppNavigation,
) {
    if (changes.isEmpty()) return
    item(key = "pending-extension-section") {
        SyncChangeSection(stringResource(Res.string.sync_section_extension), changes.size.toString()) {
            changes.forEachIndexed { index, change ->
                PendingChangeRow(
                    title = extensionPendingTitle(change),
                    summary = extensionPendingSummary(change),
                    icon = Lucide.Puzzle,
                    showDivider = index > 0,
                    extension = true,
                    onClick = { navigation.open(AppRoute.CHANGE_HISTORY) },
                )
            }
        }
    }
}

/** The record's name, or what kind of record it is when it has none. */
@Composable
private fun extensionPendingTitle(change: PendingPlanningChange): String = recordName(change) ?: kindOf(change)

/** What kind of record it is when the title is its name, then what changed. */
@Composable
private fun extensionPendingSummary(change: PendingPlanningChange): String {
    val changed =
        if (change.record == null) {
            listOf(stringResource(Res.string.sync_value_deleted))
        } else {
            change.fields
                .filter { it != PRIVATE }
                .map { field -> extensionFieldLabel(field)?.let { stringResource(it) } ?: extensionFieldWords(field) }
                .distinct()
        }
    val kind = kindOf(change).takeIf { recordName(change) != null }
    return (listOfNotNull(kind) + changed).joinToString(" · ")
}

@Composable
private fun kindOf(change: PendingPlanningChange): String =
    pluralStringResource(extensionNoun(change.recordType), 1).replaceFirstChar(Char::uppercaseChar)

private fun recordName(change: PendingPlanningChange): String? =
    change.record?.let { record ->
        listOf(NAME_FIELD, PAYEE_NAME_FIELD).firstNotNullOfOrNull { (record[it] as? JsonPrimitive)?.contentOrNull }
    }
