@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.app

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.Icon
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import app.tandemforactual.ui.core.format.resolve
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.design.buttons.MIN_TOUCH_TARGET
import app.tandemforactual.ui.design.cards.SurfaceCard
import app.tandemforactual.ui.design.feedback.EmptyState
import app.tandemforactual.ui.design.rows.CollapsibleSectionCard
import app.tandemforactual.ui.design.rows.DividerLine
import app.tandemforactual.ui.design.rows.ListRow
import app.tandemforactual.ui.design.rows.ListRowOptions
import app.tandemforactual.ui.design.rows.RowLeading
import app.tandemforactual.ui.design.rows.SectionCard
import app.tandemforactual.ui.design.rows.SectionCardBody
import app.tandemforactual.ui.design.templates.TextFieldCard
import app.tandemforactual.ui.design.templates.TextFieldOptions
import app.tandemforactual.ui.design.theme.TandemIconSize
import app.tandemforactual.ui.design.theme.TandemShapes
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTextStyles
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.badge_beta
import app.tandemforactual.ui.generated.resources.menu_all_features
import app.tandemforactual.ui.generated.resources.menu_done
import app.tandemforactual.ui.generated.resources.menu_edit
import app.tandemforactual.ui.generated.resources.menu_find_feature
import app.tandemforactual.ui.generated.resources.menu_find_feature_placeholder
import app.tandemforactual.ui.generated.resources.menu_pin
import app.tandemforactual.ui.generated.resources.menu_pinned
import app.tandemforactual.ui.generated.resources.menu_pinned_empty
import app.tandemforactual.ui.generated.resources.menu_search_none
import com.composables.icons.lucide.ExternalLink
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Pin
import com.composables.icons.lucide.Search
import com.composables.icons.lucide.SearchX
import org.jetbrains.compose.resources.stringResource

/** Search across every feature, the person's pinned ones, and the rest folded under "All features". */
@Composable
internal fun MenuFeatures(
    state: AppState,
    items: List<AppMenuItem>,
) {
    var query by rememberSaveable { mutableStateOf("") }
    var editing by rememberSaveable { mutableStateOf(false) }
    val pins = decodeMenuPins(state.menuPins)
    val togglePin: (AppMenuItem) -> Unit = { state.menuPins = toggleMenuPin(state.menuPins, it.id) }
    TextFieldCard(
        stringResource(Res.string.menu_find_feature),
        query,
        { query = it },
        TextFieldOptions(placeholder = stringResource(Res.string.menu_find_feature_placeholder), leadingIcon = Lucide.Search),
    )
    if (query.isNotBlank()) {
        val texts =
            items.associateWith { item ->
                listOfNotNull(item.label, item.hint, item.searchWords).map { it.resolve() }.joinToString(" ")
            }
        MenuSearchResults(searchMenu(items, query) { texts.getValue(it) }, query, pins, togglePin.takeIf { editing })
        return
    }
    val sections = menuSections(items, state.menuPins)
    SectionCard(
        stringResource(Res.string.menu_pinned),
        actionContent = {
            MenuEditButton(stringResource(if (editing) Res.string.menu_done else Res.string.menu_edit)) { editing = !editing }
        },
    ) {
        if (sections.pinned.isEmpty()) {
            SectionCardBody { MenuNote(stringResource(Res.string.menu_pinned_empty)) }
        }
        MenuRows(sections.pinned, pins, togglePin.takeIf { editing })
    }
    AdvancedModeRow(state)
    AllFeatures(sections.others, editing, pins, togglePin)
}

@Composable
private fun MenuSearchResults(
    results: List<AppMenuItem>,
    query: String,
    pins: List<String>,
    togglePin: ((AppMenuItem) -> Unit)?,
) {
    SurfaceCard {
        if (results.isEmpty()) {
            EmptyState(
                stringResource(Res.string.menu_search_none, query.trim()),
                modifier = Modifier.fillMaxWidth().padding(TandemSpacing.large),
                icon = Lucide.SearchX,
                centered = true,
            )
        }
        MenuRows(results, pins, togglePin)
    }
}

@Composable
private fun AllFeatures(
    others: List<AppMenuItem>,
    editing: Boolean,
    pins: List<String>,
    togglePin: (AppMenuItem) -> Unit,
) {
    if (others.isEmpty()) return
    var expanded by rememberSaveable { mutableStateOf(false) }
    CollapsibleSectionCard(
        stringResource(Res.string.menu_all_features),
        action = "${others.size}",
        actionColor = tandemPalette.muted,
        expanded = expanded || editing,
        onToggleExpanded = { if (!editing) expanded = !expanded },
    ) {
        MenuRows(others, pins, togglePin.takeIf { editing })
    }
}

@Composable
private fun MenuRows(
    items: List<AppMenuItem>,
    pins: List<String>,
    onPin: ((AppMenuItem) -> Unit)?,
) {
    items.forEachIndexed { index, item ->
        if (index > 0) DividerLine()
        MenuRow(item, item.id in pins, onPin)
    }
}

@Composable
private fun MenuEditButton(
    label: String,
    onClick: () -> Unit,
) {
    Box(
        Modifier
            .heightIn(min = MIN_TOUCH_TARGET)
            .clip(RoundedCornerShape(TandemShapes.control))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = TandemSpacing.small),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, color = tandemPalette.accent, style = TandemTextStyles.label)
    }
}

@Composable
private fun MenuNote(text: String) {
    Text(text, color = tandemPalette.muted, style = TandemTextStyles.compactBody)
}

/** One feature row; with [onPin] it also shows a pin the person can turn on or off. */
@Composable
internal fun MenuRow(
    item: AppMenuItem,
    pinned: Boolean = false,
    onPin: ((AppMenuItem) -> Unit)? = null,
) {
    val palette = tandemPalette
    val hint = item.hint?.resolve()
    val alertHint: (@Composable () -> Unit)? =
        if (hint != null && item.hintIsAlert) {
            { Text(hint, color = palette.negative, style = TandemTextStyles.caption) }
        } else {
            null
        }
    val trailing: (@Composable () -> Unit)? =
        if (item.external || onPin != null) {
            { MenuRowTrailing(item, pinned, onPin) }
        } else {
            null
        }
    ListRow(
        item.label.resolve(),
        subtitle = hint,
        leading = RowLeading.Icon(item.icon),
        options = ListRowOptions(dense = true, titleBadge = stringResource(Res.string.badge_beta).takeIf { item.beta }),
        onClick = item.onClick,
        subtitleContent = alertHint,
        trailingContent = trailing,
    )
}

@Composable
private fun MenuRowTrailing(
    item: AppMenuItem,
    pinned: Boolean,
    onPin: ((AppMenuItem) -> Unit)?,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        if (item.external) {
            Icon(Lucide.ExternalLink, null, Modifier.size(TandemIconSize.medium), tint = tandemPalette.muted)
        }
        if (onPin != null) PinToggle(item.label.resolve(), pinned) { onPin(item) }
    }
}

@Composable
private fun PinToggle(
    label: String,
    pinned: Boolean,
    onToggle: () -> Unit,
) {
    val palette = tandemPalette
    val description = stringResource(Res.string.menu_pin, label)
    Box(
        Modifier
            .padding(start = TandemSpacing.small)
            .size(MIN_TOUCH_TARGET)
            .clip(CircleShape)
            .background(if (pinned) palette.accentSurface else Color.Transparent)
            .toggleable(value = pinned, role = Role.Checkbox) { onToggle() }
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        Icon(Lucide.Pin, null, Modifier.size(TandemIconSize.medium), tint = if (pinned) palette.accent else palette.muted)
    }
}
