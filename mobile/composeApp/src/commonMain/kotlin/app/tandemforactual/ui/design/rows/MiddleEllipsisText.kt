@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.design.rows

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.material.LocalTextStyle
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.TextUnit
import app.tandemforactual.ui.design.buttons.MIN_TOUCH_TARGET
import app.tandemforactual.ui.design.feedback.HapticEvent
import app.tandemforactual.ui.design.feedback.rememberTandemHaptics
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.design.theme.tandemReduceMotion
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.full_value_copy
import app.tandemforactual.ui.generated.resources.full_value_shorten
import app.tandemforactual.ui.generated.resources.full_value_show
import org.jetbrains.compose.resources.stringResource

/**
 * A server address, web address or file name on one line, cut in the middle (`budget-ex…2026.zip`) when it doesn't
 * fit. Tapping shows it in full, a long press copies it, and screen readers always hear all of it.
 */
@Suppress("DEPRECATION")
@Composable
internal fun MiddleEllipsisText(
    value: String,
    modifier: Modifier = Modifier,
    color: Color = tandemPalette.text,
    fontSize: TextUnit = TandemTypography.compactBody,
) {
    val style = LocalTextStyle.current.merge(TextStyle(color = color, fontSize = fontSize))
    val measurer = rememberTextMeasurer()
    val clipboard = LocalClipboardManager.current
    val haptics = rememberTandemHaptics()
    var expanded by rememberSaveable(value) { mutableStateOf(false) }
    val motion = if (tandemReduceMotion) Modifier else Modifier.animateContentSize(tween(220))
    BoxWithConstraints(modifier.then(motion)) {
        val room = constraints.maxWidth
        val short =
            remember(value, style, room) {
                if (room == Constraints.Infinity) {
                    value
                } else {
                    middleEllipsized(value, room) { measurer.measure(it, style, maxLines = 1).size.width }
                }
            }
        if (short == value) {
            Text(value, style = style)
        } else {
            Box(
                Modifier
                    .defaultMinSize(minHeight = MIN_TOUCH_TARGET)
                    .combinedClickable(
                        role = Role.Button,
                        onClickLabel = stringResource(if (expanded) Res.string.full_value_shorten else Res.string.full_value_show),
                        onLongClickLabel = stringResource(Res.string.full_value_copy),
                        hapticFeedbackEnabled = false,
                        onLongClick = {
                            haptics.perform(HapticEvent.LONG_PRESS)
                            clipboard.setText(AnnotatedString(value))
                        },
                        onClick = { expanded = !expanded },
                    ).semantics { contentDescription = value },
                contentAlignment = Alignment.CenterStart,
            ) {
                Text(if (expanded) value else short, Modifier.shortenedOnPurpose(), style = style)
            }
        }
    }
}

/** The most of [value] that fits [room] as its start, an ellipsis and its end, measured by [width]. */
internal fun middleEllipsized(
    value: String,
    room: Int,
    width: (String) -> Int,
): String {
    if (width(value) <= room) return value
    var low = 0
    var high = value.length - 1
    while (low < high) {
        val keep = (low + high + 1) / 2
        if (width(middleCut(value, keep)) <= room) low = keep else high = keep - 1
    }
    return middleCut(value, low)
}

private fun middleCut(
    value: String,
    keep: Int,
): String = value.take(keep - keep / 2) + ELLIPSIS + value.takeLast(keep / 2)

private const val ELLIPSIS = "…"
