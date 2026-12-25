@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.design.templates

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.Icon
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import app.tandemforactual.ui.design.feedback.HapticEvent
import app.tandemforactual.ui.design.feedback.rememberTandemHaptics
import app.tandemforactual.ui.design.theme.TandemIconSize
import app.tandemforactual.ui.design.theme.TandemShapes
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemPalette

/** With [KEY_LINE_HEIGHT] a label this large still fits the lowest key, a touch target less its padding. */
private val KEY_TEXT_MAX_SIZE = 36.dp
private val KEY_LINE_HEIGHT = 1.2.em

@Composable
internal fun AmountPadKey(
    label: String,
    modifier: Modifier = Modifier,
    style: AmountPadKeyStyle = AmountPadKeyStyle.NUMBER,
    accessibilityLabel: String = label,
    onLongClick: (() -> Unit)? = null,
    onLongClickLabel: String? = null,
    icon: ImageVector? = null,
    onClick: () -> Unit,
) {
    val palette = tandemPalette
    val background =
        when (style) {
            AmountPadKeyStyle.NUMBER -> palette.raised
            AmountPadKeyStyle.DONE -> palette.accent
            else -> palette.accentSurface
        }
    val color =
        when (style) {
            AmountPadKeyStyle.NUMBER -> palette.text
            AmountPadKeyStyle.DONE -> palette.accentContent
            else -> palette.accent
        }
    val interactions = remember { MutableInteractionSource() }
    val haptics = rememberTandemHaptics()
    Box(
        modifier =
            modifier
                .fillMaxSize()
                .semantics(mergeDescendants = true) { contentDescription = accessibilityLabel }
                .combinedClickable(
                    interactionSource = interactions,
                    indication = null,
                    role = Role.Button,
                    onClickLabel = accessibilityLabel,
                    onLongClickLabel = onLongClickLabel,
                    hapticFeedbackEnabled = false,
                    onLongClick =
                        onLongClick?.let { longClick ->
                            {
                                haptics.perform(HapticEvent.LONG_PRESS)
                                longClick()
                            }
                        },
                ) {
                    haptics.perform(HapticEvent.SELECTION)
                    onClick()
                }.padding(TandemSpacing.xxSmall)
                .clip(RoundedCornerShape(TandemShapes.control))
                .background(background)
                .indication(interactions, LocalIndication.current),
        contentAlignment = Alignment.Center,
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(TandemIconSize.large), tint = color)
        } else {
            Text(
                label,
                color = color,
                fontSize = with(LocalDensity.current) { minOf(TandemTypography.keypadNumber.toDp(), KEY_TEXT_MAX_SIZE).toSp() },
                lineHeight = KEY_LINE_HEIGHT,
                fontWeight = FontWeight.Medium,
                textAlign = TextAlign.Center,
            )
        }
    }
}
