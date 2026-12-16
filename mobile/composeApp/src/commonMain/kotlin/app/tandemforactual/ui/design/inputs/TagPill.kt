@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.design.inputs

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import app.tandemforactual.ui.design.buttons.MIN_TOUCH_TARGET
import app.tandemforactual.ui.design.buttons.TouchTarget
import app.tandemforactual.ui.design.buttons.TouchTargetAction
import app.tandemforactual.ui.design.theme.TandemMotion
import app.tandemforactual.ui.design.theme.TandemShapes
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemMotionSpec
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.design.theme.tandemReduceMotion

/** A `#tag` on a wash of its [color], with a dot of the colour itself; without one it takes the accent. Hidden tags fade. */
@Composable
internal fun TagPill(
    name: String,
    color: Color?,
    modifier: Modifier = Modifier,
    hidden: Boolean = false,
    onClick: (() -> Unit)? = null,
) {
    val palette = tandemPalette
    val swatch = color ?: palette.accent
    val wash by animateColorAsState(
        swatch.copy(alpha = TAG_WASH).compositeOver(palette.raised),
        tandemMotionSpec(tandemReduceMotion, TandemMotion.COLOR_MILLIS),
        label = "tag-pill",
    )
    val pill: @Composable (Modifier) -> Unit = { pressFeedback ->
        Row(
            (if (onClick == null) modifier else Modifier)
                .alpha(if (hidden) HIDDEN_ALPHA else 1f)
                .clip(RoundedCornerShape(TandemShapes.pill))
                .background(wash)
                .then(pressFeedback)
                .heightIn(min = 28.dp)
                .padding(horizontal = TandemSpacing.medium, vertical = TandemSpacing.extraSmall),
            horizontalArrangement = Arrangement.spacedBy(TandemSpacing.small),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(TandemSpacing.small).clip(CircleShape).background(swatch))
            Text(
                "#$name",
                color = palette.text,
                fontSize = TandemTypography.compactBody,
                fontWeight = FontWeight.Medium,
            )
        }
    }
    if (onClick == null) {
        pill(Modifier)
    } else {
        TouchTarget(TouchTargetAction(onClick = onClick), modifier = modifier) { pressFeedback ->
            pill(pressFeedback)
        }
    }
}

/** A `#tag` drawn inside a note's text, in [TagPill]'s colours; it fills the placeholder [noteTagChipSize] gives it. */
@Composable
internal fun NoteTagChip(
    name: String,
    color: Color?,
    hidden: Boolean,
    style: TextStyle,
) {
    val palette = tandemPalette
    val swatch = color ?: palette.accent
    Row(
        Modifier
            .fillMaxSize()
            .clearAndSetSemantics {}
            .alpha(if (hidden) HIDDEN_ALPHA else 1f)
            .clip(RoundedCornerShape(TandemShapes.pill))
            .background(swatch.copy(alpha = TAG_WASH).compositeOver(palette.raised))
            .padding(horizontal = NOTE_TAG_PADDING),
        horizontalArrangement = Arrangement.spacedBy(NOTE_TAG_GAP),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(NOTE_TAG_DOT).clip(CircleShape).background(swatch))
        Text("#$name", color = palette.text, style = style, maxLines = 1, softWrap = false)
    }
}

/** The size of a [NoteTagChip] whose label measures [label]. */
internal fun Density.noteTagChipSize(label: IntSize): DpSize =
    DpSize(
        label.width.toDp() + NOTE_TAG_PADDING * 2 + NOTE_TAG_DOT + NOTE_TAG_GAP,
        label.height.toDp() + TandemSpacing.xxSmall * 2,
    )

/** A round swatch to pick [color] with; the chosen one carries a ring. */
@Composable
internal fun ColorSwatch(
    color: Color,
    selected: Boolean,
    description: String,
    onClick: () -> Unit,
) {
    val palette = tandemPalette
    val ring by animateColorAsState(
        if (selected) palette.text else Color.Transparent,
        tandemMotionSpec(tandemReduceMotion, TandemMotion.COLOR_MILLIS),
        label = "swatch-ring",
    )
    Box(
        Modifier
            .size(MIN_TOUCH_TARGET)
            .clip(CircleShape)
            .background(ring)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .semantics { contentDescription = description }
            .padding(TandemSpacing.xxSmall)
            .clip(CircleShape)
            .background(palette.surface)
            .padding(TandemSpacing.xxSmall)
            .clip(CircleShape)
            .background(color),
    )
}

private const val TAG_WASH = 0.18f
private val NOTE_TAG_PADDING = TandemSpacing.small
private val NOTE_TAG_GAP = TandemSpacing.extraSmall
private val NOTE_TAG_DOT = TandemSpacing.small - TandemSpacing.xxSmall
private const val HIDDEN_ALPHA = 0.5f
