@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.tags

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import app.tandemforactual.data.actual.normalisedText
import app.tandemforactual.data.store.BudgetTag
import app.tandemforactual.data.store.observeNotesWithHash
import app.tandemforactual.data.store.tagUsage
import app.tandemforactual.ui.core.PICKER_SEARCH_THRESHOLD
import app.tandemforactual.ui.core.format.formatInteger
import app.tandemforactual.ui.core.format.named
import app.tandemforactual.ui.core.format.pluralUiText
import app.tandemforactual.ui.core.format.resolve
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.search.ActivitySearchField
import app.tandemforactual.ui.core.search.ActivitySearchFilter
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.budget.discoverBudgetTags
import app.tandemforactual.ui.core.session.budgetActionFeedbackMessage
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.tags.rememberBudgetTags
import app.tandemforactual.ui.core.tags.tagColor
import app.tandemforactual.ui.core.ui.ActivitySearchInput
import app.tandemforactual.ui.core.ui.maskedName
import app.tandemforactual.ui.design.buttons.TandemActionButton
import app.tandemforactual.ui.design.buttons.TandemActionButtonTone
import app.tandemforactual.ui.design.buttons.TandemIconButton
import app.tandemforactual.ui.design.cards.SurfaceCard
import app.tandemforactual.ui.design.feedback.EmptyStateCard
import app.tandemforactual.ui.design.inputs.TagPill
import app.tandemforactual.ui.design.rows.ListRow
import app.tandemforactual.ui.design.rows.ListRowAction
import app.tandemforactual.ui.design.rows.ListRowOptions
import app.tandemforactual.ui.design.rows.RowLeading
import app.tandemforactual.ui.design.rows.SectionCard
import app.tandemforactual.ui.design.rows.SectionCardBody
import app.tandemforactual.ui.design.templates.PageLazyColumn
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.activity_search_tag
import app.tandemforactual.ui.generated.resources.tags_add
import app.tandemforactual.ui.generated.resources.tags_count
import app.tandemforactual.ui.generated.resources.tags_edit_named
import app.tandemforactual.ui.generated.resources.tags_empty_message
import app.tandemforactual.ui.generated.resources.tags_empty_title
import app.tandemforactual.ui.generated.resources.tags_find
import app.tandemforactual.ui.generated.resources.tags_found_detail
import app.tandemforactual.ui.generated.resources.tags_found_save
import app.tandemforactual.ui.generated.resources.tags_found_title
import app.tandemforactual.ui.generated.resources.tags_no_match
import app.tandemforactual.ui.generated.resources.tags_uses
import com.composables.icons.lucide.Hash
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Pencil
import com.composables.icons.lucide.Plus
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

/** Actual's Tags page: saved tags with their colors, how often notes use them, and tags found in notes but not saved. */
@Composable
internal fun TagsScreen(
    state: AppState,
    navigation: AppNavigation,
    mobileSession: TandemMobileSession,
) {
    val budgetId = state.selectedBudgetId
    val tags by rememberBudgetTags(mobileSession, budgetId)
    val usage by produceState(emptyMap<String, Int>(), budgetId, mobileSession.repository) {
        val repository = mobileSession.repository ?: return@produceState
        repository.observeNotesWithHash(budgetId).map(::tagUsage).collect { value = it }
    }
    var query by rememberSaveable(budgetId) { mutableStateOf("") }
    val editor = rememberTagEditorState(state)
    TagEditorRestoreEffect(state, mobileSession, editor, tags)
    val visible =
        remember(tags, query) {
            val needle = normalisedText(query.removePrefix("#"))
            tags.filter { normalisedText(it.name).contains(needle) || normalisedText(it.description.orEmpty()).contains(needle) }
        }
    val unsaved = remember(tags, usage) { usage.keys.filter { name -> tags.none { it.name == name } }.sorted() }
    val canEdit = !state.readOnlyMode
    val scope = rememberCoroutineScope()
    PageLazyColumn {
        if (tags.size > PICKER_SEARCH_THRESHOLD) {
            item(key = "tags-search") { ActivitySearchInput(query, { query = it }, placeholder = stringResource(Res.string.tags_find)) }
        }
        item(key = "tags-summary") {
            TagsSummary(pluralUiText(Res.plurals.tags_count, tags.size, formatInteger(tags.size)).resolve(), canEdit) {
                mobileSession.feedback.clearBudgetActionMessage()
                editor.openNew()
            }
        }
        if (unsaved.isNotEmpty()) {
            item(key = "tags-found") {
                FoundTagsCard(unsaved, canEdit && !mobileSession.isPerformingBudgetAction, mobileSession.isPerformingBudgetAction) {
                    scope.launch {
                        mobileSession.budgetEdits.discoverBudgetTags(
                            budgetId,
                            state.encryptedPassword.takeIf { it.isNotBlank() },
                        )
                    }
                }
            }
        }
        if (editor.target == null) item(key = "tags-feedback") { budgetActionFeedbackMessage(mobileSession) }
        when {
            tags.isEmpty() -> {
                item(key = "tags-empty") {
                    EmptyStateCard(stringResource(Res.string.tags_empty_title), stringResource(Res.string.tags_empty_message))
                }
            }

            visible.isEmpty() -> {
                item(key = "tags-no-match") { EmptyStateCard(stringResource(Res.string.tags_no_match)) }
            }

            else -> {
                tagItems(visible, usage, canEdit, onOpen = { openActivityForTag(state, navigation, it.name) }) {
                    mobileSession.feedback.clearBudgetActionMessage()
                    editor.openExisting(it)
                }
            }
        }
    }
    TagEditorSheet(editor, tags, state, mobileSession)
}

private fun LazyListScope.tagItems(
    tags: List<BudgetTag>,
    usage: Map<String, Int>,
    canEdit: Boolean,
    onOpen: (BudgetTag) -> Unit,
    onEdit: (BudgetTag) -> Unit,
) {
    items(tags, key = { "tag-${it.id}" }) { tag ->
        val uses = usage[tag.name] ?: 0
        val shownName = maskedName("#${tag.name}")
        SurfaceCard(Modifier.animateItem()) {
            ListRow(
                shownName,
                subtitle = tag.description?.let { maskedName(it) },
                trailing = pluralUiText(Res.plurals.tags_uses, uses, formatInteger(uses)).resolve(),
                leading = RowLeading.Icon(Lucide.Hash, tint = tagColor(tag.color)),
                options =
                    ListRowOptions(
                        muted = tag.hidden,
                        trailingAction =
                            ListRowAction(
                                Lucide.Pencil,
                                stringResource(Res.string.tags_edit_named, maskedName(tag.name)),
                                enabled = canEdit,
                            ) { onEdit(tag) },
                    ),
                onClick = { onOpen(tag) },
            )
        }
    }
}

@Composable
private fun TagsSummary(
    summary: String,
    addEnabled: Boolean,
    onAdd: () -> Unit,
) {
    Row(Modifier.fillMaxWidth().padding(horizontal = TandemSpacing.small), verticalAlignment = Alignment.CenterVertically) {
        Text(summary, Modifier.weight(1f), color = tandemPalette.muted, fontSize = TandemTypography.caption)
        TandemIconButton(
            Lucide.Plus,
            stringResource(Res.string.tags_add),
            enabled = addEnabled,
            tint = tandemPalette.accent,
            containerColor = tandemPalette.accentSurface,
            onClick = onAdd,
        )
    }
}

/** Tags written in notes that the Tags page doesn't list yet; saving them lets them take a color. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FoundTagsCard(
    names: List<String>,
    enabled: Boolean,
    saving: Boolean,
    onSave: () -> Unit,
) {
    SectionCard(stringResource(Res.string.tags_found_title), stringResource(Res.string.tags_found_detail)) {
        SectionCardBody {
            FlowRow(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(TandemSpacing.small),
                verticalArrangement = Arrangement.spacedBy(TandemSpacing.small),
            ) {
                names.take(MAX_FOUND_SHOWN).forEach { TagPill(maskedName(it), null) }
            }
            TandemActionButton(
                stringResource(Res.string.tags_found_save),
                TandemActionButtonTone.NEUTRAL,
                modifier = Modifier.fillMaxWidth(),
                enabled = enabled,
                loading = saving,
                onClick = onSave,
            )
        }
    }
}

/** Opens Activity search filtered to transactions whose notes carry [name], as Actual's tag filter does. */
internal fun openActivityForTag(
    state: AppState,
    navigation: AppNavigation,
    name: String,
) {
    state.activitySearchQuery = ""
    state.activitySearchFocusRequest += 1
    state.activitySearchFilters =
        listOf(ActivitySearchFilter(ActivitySearchField.TAG, name, uiText(Res.string.activity_search_tag, named(name))))
    navigation.open(AppRoute.ACTIVITY_SEARCH)
}

private const val MAX_FOUND_SHOWN = 24
