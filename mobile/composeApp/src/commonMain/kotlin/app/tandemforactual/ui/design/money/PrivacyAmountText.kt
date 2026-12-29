@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.design.money

import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material.LocalTextStyle
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.constrainWidth
import androidx.compose.ui.unit.sp
import app.tandemforactual.ui.core.MILLIS_PER_SECOND
import app.tandemforactual.ui.core.TABULAR_NUMERALS
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.privacy_action_hide_amount
import app.tandemforactual.ui.generated.resources.privacy_action_reveal_amount
import app.tandemforactual.ui.generated.resources.privacy_amount_hidden
import app.tandemforactual.ui.generated.resources.privacy_amount_hidden_state
import app.tandemforactual.ui.generated.resources.privacy_amount_visible_state
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun PrivacyAmountText(
    text: String,
    privacyModeEnabled: Boolean,
    modifier: Modifier = Modifier,
    color: Color = Color.Unspecified,
    fontSize: TextUnit = TandemTypography.body,
    fontWeight: FontWeight? = null,
    textAlign: TextAlign? = null,
    maxLines: Int = 1,
    fractionDigits: Int = 2,
    animateChanges: Boolean = false,
    revealOnOneLine: Boolean = false,
) {
    val resolvedColor = if (color == Color.Unspecified) tandemPalette.text else color
    when {
        privacyModeEnabled -> {
            MaskedAmountText(text, modifier, resolvedColor, fontSize, fontWeight, textAlign, fractionDigits, revealOnOneLine)
        }

        animateChanges -> {
            RollingAmount(text, modifier, rollAlignment(textAlign)) { shown ->
                PlainAmountText(shown, Modifier, resolvedColor, fontSize, fontWeight, textAlign, maxLines, fractionDigits)
            }
        }

        else -> {
            PlainAmountText(text, modifier, resolvedColor, fontSize, fontWeight, textAlign, maxLines, fractionDigits)
        }
    }
}

private fun rollAlignment(textAlign: TextAlign?): Alignment =
    when (textAlign) {
        TextAlign.End, TextAlign.Right -> Alignment.CenterEnd
        TextAlign.Center -> Alignment.Center
        else -> Alignment.CenterStart
    }

/**
 * An amount in full, its fraction digits styled by [amountAnnotatedString]. One line shrinks to fit, and wraps at the
 * smallest size when even that is too wide, so the figure is never cut short.
 */
@Composable
private fun PlainAmountText(
    text: String,
    modifier: Modifier,
    resolvedColor: Color,
    fontSize: TextUnit,
    fontWeight: FontWeight?,
    textAlign: TextAlign?,
    maxLines: Int,
    fractionDigits: Int,
) {
    var wrap by remember(text, fontSize) { mutableStateOf(false) }
    if (maxLines == 1 && fontSize.isSp && !wrap) {
        BasicText(
            amountAnnotatedString(text, fractionDigits),
            modifier,
            style =
                LocalTextStyle.current.merge(
                    TextStyle(
                        color = resolvedColor,
                        fontSize = fontSize,
                        fontWeight = fontWeight,
                        textAlign = textAlign ?: TextAlign.Unspecified,
                        fontFeatureSettings = TABULAR_NUMERALS,
                    ),
                ),
            maxLines = 1,
            onTextLayout = { if (it.hasVisualOverflow) wrap = true },
            autoSize = TextAutoSize.StepBased(minFontSize = fontSize * AMOUNT_MIN_SCALE, maxFontSize = fontSize, stepSize = 0.5.sp),
        )
    } else {
        Text(
            text = amountAnnotatedString(text, fractionDigits),
            modifier = modifier,
            color = resolvedColor,
            fontSize = if (wrap) fontSize * AMOUNT_MIN_SCALE else fontSize,
            fontWeight = fontWeight,
            textAlign = textAlign,
            style = tabularTextStyle,
        )
    }
}

/** A one-line amount shrinks to this share of its size before it wraps instead. */
private const val AMOUNT_MIN_SCALE = 0.7f

/** Tap/hover reveal state of a masked amount. */
private class PrivacyRevealState {
    var tapReveal by mutableStateOf(false)
    var revealRequest by mutableIntStateOf(0)
    var wasHovered by mutableStateOf(false)

    fun revealBriefly() {
        tapReveal = true
        revealRequest += 1
    }
}

@Composable
private fun rememberPrivacyRevealState(isHovered: Boolean): PrivacyRevealState {
    val state = remember { PrivacyRevealState() }
    LaunchedEffect(state.revealRequest) {
        if (state.revealRequest > 0) {
            delay(PRIVACY_AMOUNT_TAP_REVEAL_MILLIS)
            state.tapReveal = false
        }
    }
    LaunchedEffect(isHovered) {
        if (isHovered) {
            state.wasHovered = true
        } else if (state.wasHovered) {
            state.wasHovered = false
            state.tapReveal = false
        }
    }
    return state
}

/** Amount shown as a mask until hovered or tapped. */
@Composable
private fun MaskedAmountText(
    text: String,
    modifier: Modifier,
    resolvedColor: Color,
    fontSize: TextUnit,
    fontWeight: FontWeight?,
    textAlign: TextAlign?,
    fractionDigits: Int,
    revealOnOneLine: Boolean,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isHovered by interactionSource.collectIsHoveredAsState()
    val reveal = rememberPrivacyRevealState(isHovered)
    val hidden = !isHovered && !reveal.tapReveal
    val actionLabel =
        stringResource(
            if (hidden) Res.string.privacy_action_reveal_amount else Res.string.privacy_action_hide_amount,
        )
    val hiddenDescription = stringResource(Res.string.privacy_amount_hidden)
    val hiddenStateDescription = stringResource(Res.string.privacy_amount_hidden_state)
    val visibleStateDescription = stringResource(Res.string.privacy_amount_visible_state)
    // One node for mask and amount, so that focus and hover stay on it through a reveal.
    val oneLine = revealOnOneLine && fontSize.isSp
    val maskRoom = remember { MaskRoom() }
    // The mask's room comes after hover and click in the chain, so that they are hit on it.
    val tappable =
        modifier
            .hoverable(interactionSource)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClickLabel = actionLabel,
                onClick = {
                    if (hidden) {
                        reveal.revealBriefly()
                    } else {
                        reveal.tapReveal = false
                    }
                },
            ).clearAndSetSemantics {
                role = Role.Button
                contentDescription = if (hidden) hiddenDescription else text
                stateDescription = if (hidden) hiddenStateDescription else visibleStateDescription
                onClick(actionLabel) {
                    if (hidden) {
                        reveal.revealBriefly()
                    } else {
                        reveal.tapReveal = false
                    }
                    true
                }
            }.then(if (oneLine) Modifier.noSmallerThanMask(maskRoom, hidden) else Modifier)
    val shown = if (hidden) AnnotatedString(PRIVACY_AMOUNT_MASK) else amountAnnotatedString(text, fractionDigits)
    if (oneLine) {
        OneLineAmountText(shown, tappable, resolvedColor, fontSize, fontWeight, textAlign)
    } else {
        Text(
            text = shown,
            modifier = tappable,
            color = resolvedColor,
            fontSize = fontSize,
            fontWeight = fontWeight,
            textAlign = textAlign,
            style = tabularTextStyle,
        )
    }
}

/** An amount or its mask, whole on one line, shrinking as far as it must. */
@Composable
internal fun OneLineAmountText(
    text: AnnotatedString,
    modifier: Modifier,
    color: Color,
    fontSize: TextUnit,
    fontWeight: FontWeight?,
    textAlign: TextAlign?,
    onTextLayout: ((TextLayoutResult) -> Unit)? = null,
) {
    BasicText(
        text,
        modifier,
        style =
            LocalTextStyle.current.merge(
                TextStyle(
                    color = color,
                    fontSize = fontSize,
                    fontWeight = fontWeight,
                    textAlign = textAlign ?: TextAlign.Unspecified,
                    fontFeatureSettings = TABULAR_NUMERALS,
                ),
            ),
        onTextLayout = onTextLayout,
        maxLines = 1,
        softWrap = false,
        autoSize = TextAutoSize.StepBased(minOf(REVEALED_SMALLEST, fontSize.value).sp, fontSize, 0.5.sp),
    )
}

/** The room the mask took last. */
private class MaskRoom {
    var width = 0
    var height = 0
}

/** Keeps a revealed amount's node at least as large as its mask, so that a pointer on the mask stays on the amount. */
private fun Modifier.noSmallerThanMask(
    room: MaskRoom,
    hidden: Boolean,
): Modifier =
    layout { measurable, constraints ->
        val placeable = measurable.measure(constraints)
        if (hidden) {
            room.width = placeable.width
            room.height = placeable.height
        }
        val width = constraints.constrainWidth(maxOf(placeable.width, room.width))
        val height = constraints.constrainHeight(maxOf(placeable.height, room.height))
        layout(width, height) { placeable.placeRelative(0, 0) }
    }

private const val REVEALED_SMALLEST = 6f
private const val PRIVACY_AMOUNT_TAP_REVEAL_MILLIS = 3 * MILLIS_PER_SECOND
private const val PRIVACY_AMOUNT_MASK = "••••••"
