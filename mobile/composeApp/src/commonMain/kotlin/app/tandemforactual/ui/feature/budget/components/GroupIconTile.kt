@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.budget.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.Icon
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
import app.tandemforactual.ui.core.ui.IconPickerSheet
import app.tandemforactual.ui.core.ui.categoryIconLibrary
import app.tandemforactual.ui.core.ui.colorFor
import app.tandemforactual.ui.core.ui.groupIconChoice
import app.tandemforactual.ui.core.ui.groupIconFor
import app.tandemforactual.ui.core.ui.groupIconKey
import app.tandemforactual.ui.core.ui.setGroupIconChoice
import app.tandemforactual.ui.design.buttons.MIN_TOUCH_TARGET
import app.tandemforactual.ui.design.theme.TandemLayout
import app.tandemforactual.ui.design.theme.TandemShapes
import app.tandemforactual.ui.design.theme.tandemPalette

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
    Box(
        modifier
            .size(if (editable) MIN_TOUCH_TARGET else TandemLayout.listRowLeadingSize)
            .clip(shape)
            .background(color.copy(alpha = GROUP_WASH).compositeOver(palette.raised))
            .then(
                if (editable) {
                    Modifier.clickable(role = Role.Button, onClickLabel = "Change the icon for ${group.name}") { choosing = true }
                } else {
                    Modifier
                },
            ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(state.groupIconFor(group.id, group.name), contentDescription = null, Modifier.size(TandemLayout.listRowIconSize), tint = color)
    }
    if (editable) {
        IconPickerSheet(
            visible = choosing,
            title = "Icon for ${group.name}",
            choices = categoryIconLibrary,
            selectedKey = state.groupIconChoice(group.id),
            automaticIcon = state.groupIconFor("", group.name),
            tint = color,
            onPick = { state.setGroupIconChoice(group.id, it) },
            onDismiss = { choosing = false },
        )
    }
}

private const val GROUP_WASH = 0.16f
