@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.budget.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.semantics.Role
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.LiveCategoryGroupSummary
import app.tandemforactual.ui.core.state.LiveCategorySummary
import app.tandemforactual.ui.core.state.automaticCategoryIcon
import app.tandemforactual.ui.core.state.categoryIconChoice
import app.tandemforactual.ui.core.state.categoryIconFor
import app.tandemforactual.ui.core.state.setCategoryIconChoice
import app.tandemforactual.ui.core.ui.IconPickerSheet
import app.tandemforactual.ui.core.ui.SelectedIcon
import app.tandemforactual.ui.core.ui.categoryIconLibrary
import app.tandemforactual.ui.core.ui.categoryLeading
import app.tandemforactual.ui.core.ui.colorFor
import app.tandemforactual.ui.core.ui.groupIconChoice
import app.tandemforactual.ui.core.ui.groupIconFor
import app.tandemforactual.ui.core.ui.groupIconKey
import app.tandemforactual.ui.core.ui.iconChoiceText
import app.tandemforactual.ui.core.ui.maskedName
import app.tandemforactual.ui.core.ui.setGroupIconChoice
import app.tandemforactual.ui.core.ui.thesvgIconResourceForChoice
import app.tandemforactual.ui.design.buttons.MIN_TOUCH_TARGET
import app.tandemforactual.ui.design.rows.ListRow
import app.tandemforactual.ui.design.rows.RowLeading
import app.tandemforactual.ui.design.theme.TandemLayout
import app.tandemforactual.ui.design.theme.TandemShapes
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.budget_icon
import app.tandemforactual.ui.generated.resources.budget_icon_automatic
import app.tandemforactual.ui.generated.resources.icon_picker_change_group
import com.composables.icons.lucide.Lucide
import org.jetbrains.compose.resources.stringResource

/** A category group's symbol on a soft wash of its colour; with [editable], tapping it picks another. */
@Composable
internal fun GroupIconTile(
    state: AppState,
    group: LiveCategoryGroupSummary,
    modifier: Modifier = Modifier,
    editable: Boolean = false,
) {
    val palette = tandemPalette
    val color = palette.colorFor(groupIconKey(group.id))
    var choosing by rememberSaveable(group.id) { mutableStateOf(false) }
    val shape = RoundedCornerShape(TandemShapes.medium)
    val choice = state.groupIconChoice(group.id)
    val surface = color.copy(alpha = GROUP_WASH).compositeOver(palette.raised)
    Box(
        modifier
            .size(if (editable) MIN_TOUCH_TARGET else TandemLayout.listRowLeadingSize)
            .clip(shape)
            .background(surface)
            .then(
                if (editable) {
                    Modifier.clickable(
                        role = Role.Button,
                        onClickLabel = stringResource(Res.string.icon_picker_change_group, maskedName(group.name)),
                    ) { choosing = true }
                } else {
                    Modifier
                },
            ),
        contentAlignment = Alignment.Center,
    ) {
        SelectedIcon(
            choice,
            state.groupIconFor(group.id, group.name),
            Modifier.size(TandemLayout.listRowIconSize),
            color,
            surface,
        )
    }
    if (editable) {
        IconPickerSheet(
            visible = choosing,
            itemName = group.name,
            choices = categoryIconLibrary,
            selectedKey = choice,
            automaticIcon = state.groupIconFor("", group.name),
            tint = color,
            onPick = { state.setGroupIconChoice(group.id, it) },
            onDismiss = { choosing = false },
        )
    }
}

/** A category's symbol on a soft wash of its colour; with [editable], tapping it picks another. */
@Composable
internal fun CategoryIconTile(
    state: AppState,
    category: LiveCategorySummary,
    modifier: Modifier = Modifier,
    editable: Boolean = false,
) {
    val palette = tandemPalette
    val color = palette.colorFor(category.id)
    var choosing by rememberSaveable(category.id) { mutableStateOf(false) }
    val shape = RoundedCornerShape(TandemShapes.medium)
    val choice = state.categoryIconChoice(category.id)?.takeUnless { it == "Automatic" }
    val surface = color.copy(alpha = GROUP_WASH).compositeOver(palette.raised)
    Box(
        modifier
            .size(if (editable) MIN_TOUCH_TARGET else TandemLayout.listRowLeadingSize)
            .clip(shape)
            .background(surface)
            .then(
                if (editable) {
                    Modifier.clickable(
                        role = Role.Button,
                        onClickLabel = stringResource(Res.string.icon_picker_change_group, maskedName(category.name)),
                    ) { choosing = true }
                } else {
                    Modifier
                },
            ),
        contentAlignment = Alignment.Center,
    ) {
        SelectedIcon(
            choice,
            state.categoryIconFor(category.id, category.name),
            Modifier.size(TandemLayout.listRowIconSize),
            color,
            surface,
        )
    }
    if (editable) CategoryIconSheet(state, category, choosing) { choosing = false }
}

/** The category's Icon row; with [editable], it opens the icon picker. */
@Composable
internal fun CategoryIconPickerRow(
    state: AppState,
    category: LiveCategorySummary,
    editable: Boolean,
) {
    var choosing by rememberSaveable(category.id) { mutableStateOf(false) }
    ListRow(
        stringResource(Res.string.budget_icon),
        state.categoryIconChoice(category.id)?.let { iconChoiceText(it) } ?: stringResource(Res.string.budget_icon_automatic),
        leading = state.categoryLeading(category.id, category.name),
        onClick = if (editable) ({ choosing = true }) else null,
    )
    if (editable) CategoryIconSheet(state, category, choosing) { choosing = false }
}

@Composable
private fun CategoryIconSheet(
    state: AppState,
    category: LiveCategorySummary,
    visible: Boolean,
    onDismiss: () -> Unit,
) {
    IconPickerSheet(
        visible = visible,
        itemName = category.name,
        choices = categoryIconLibrary,
        selectedKey = state.categoryIconChoice(category.id)?.takeUnless { it == "Automatic" },
        automaticIcon = state.automaticCategoryIcon(category.id, category.name),
        tint = tandemPalette.colorFor(category.id),
        onPick = { state.setCategoryIconChoice(category.id, it ?: "Automatic") },
        onDismiss = onDismiss,
    )
}

/** Icon picker row inside the Edit category group sheet, matching [CategoryIconPicker]. */
@Composable
internal fun GroupIconPickerRow(
    state: AppState,
    group: LiveCategoryGroupSummary,
) {
    var choosing by rememberSaveable(group.id) { mutableStateOf(false) }
    val choice = state.groupIconChoice(group.id)
    val automatic = state.groupIconFor("", group.name)
    val color = tandemPalette.colorFor(groupIconKey(group.id))
    val thesvgIcon = thesvgIconResourceForChoice(choice)
    ListRow(
        stringResource(Res.string.budget_icon),
        choice?.let { iconChoiceText(it) } ?: stringResource(Res.string.budget_icon_automatic),
        leading =
            thesvgIcon?.let { RowLeading.Merchant(it, automatic) }
                ?: RowLeading.Icon(state.groupIconFor(group.id, group.name), tint = color),
        onClick = if (state.readOnlyMode) null else ({ choosing = true }),
    )
    IconPickerSheet(
        visible = choosing,
        itemName = group.name,
        choices = categoryIconLibrary,
        selectedKey = choice,
        automaticIcon = automatic,
        tint = color,
        onPick = { state.setGroupIconChoice(group.id, it) },
        onDismiss = { choosing = false },
    )
}

private const val GROUP_WASH = 0.16f
