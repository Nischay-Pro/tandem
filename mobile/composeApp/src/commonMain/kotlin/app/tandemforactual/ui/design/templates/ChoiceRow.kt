@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.design.templates

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import app.tandemforactual.ui.design.feedback.HapticEvent
import app.tandemforactual.ui.design.feedback.rememberTandemHaptics
import app.tandemforactual.ui.design.inputs.TandemRadio
import app.tandemforactual.ui.design.inputs.pointerHighlight
import app.tandemforactual.ui.design.rows.LocalRowsFillCard
import app.tandemforactual.ui.design.theme.TandemMotion
import app.tandemforactual.ui.design.theme.TandemShapes
import app.tandemforactual.ui.design.theme.tandemMotionSpec
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.design.theme.tandemReduceMotion

/**
 * A radio choice. Among a card's rows it spans the card and the card's corners clip its selected wash; anywhere else
 * the wash is rounded. It never draws a tile of its own.
 */
@Composable
internal fun ChoiceRow(
    title: String,
    subtitle: String? = null,
    selected: Boolean,
    trailing: (@Composable () -> Unit)? = null,
    contentDescription: String = listOfNotNull(title, subtitle).joinToString(", "),
    subtitleIsAmount: Boolean = false,
    onClick: () -> Unit,
) {
    val palette = tandemPalette
    val reduceMotion = tandemReduceMotion
    val shape = if (LocalRowsFillCard.current) RectangleShape else RoundedCornerShape(TandemShapes.medium)
    val wash by
        animateColorAsState(
            targetValue = if (selected) palette.accentSurface else Color.Transparent,
            animationSpec = tandemMotionSpec(reduceMotion, TandemMotion.COLOR_MILLIS),
            label = "choice-row-wash",
        )
    val haptics = rememberTandemHaptics()
    SettingRowLayout(
        title = title,
        subtitle = subtitle,
        enabled = true,
        subtitleIsAmount = subtitleIsAmount,
        interactionModifier =
            Modifier
                .clip(shape)
                .background(wash)
                .semantics { this.contentDescription = contentDescription }
                .pointerHighlight(palette.text, shape, reduceMotion)
                .selectable(selected = selected, role = Role.RadioButton) {
                    haptics.perform(HapticEvent.SELECTION)
                    onClick()
                },
        onActivate = onClick,
    ) {
        trailing?.invoke()
        TandemRadio(selected)
    }
}
