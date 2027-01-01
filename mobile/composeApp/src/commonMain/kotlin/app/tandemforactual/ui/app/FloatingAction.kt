@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.app
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.Icon
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.tandemforactual.ui.design.buttons.busySemantics
import app.tandemforactual.ui.design.feedback.TandemLoadingIndicator
import app.tandemforactual.ui.design.feedback.reservesNoticeSpace
import app.tandemforactual.ui.design.templates.LocalFloatingActionClearance
import app.tandemforactual.ui.design.theme.TandemIconSize
import app.tandemforactual.ui.design.theme.TandemShapes
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.isTightWidth
import app.tandemforactual.ui.design.theme.tandemLabelEnter
import app.tandemforactual.ui.design.theme.tandemLabelExit
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.design.theme.tandemReduceMotion

private val FloatingActionHeight = 56.dp

/** Space a page leaves under its last item so it can scroll fully above a floating action and its margin. */
internal val FloatingActionClearance = FloatingActionHeight + TandemSpacing.large * 2

/** Whether the strip for floating buttons is held back at all: only while they show, and not over the keyboard. */
internal fun reservesActionStrip(
    tightWidth: Boolean,
    buttonsShown: Boolean,
    keyboardOpen: Boolean,
): Boolean = tightWidth && buttonsShown && !keyboardOpen

/** Whether a page ends above its floating buttons, so they never lie over its words: in large text and narrow windows. */
@Composable
internal fun floatingActionsDocked(buttonsShown: Boolean = true): Boolean =
    reservesActionStrip(isTightWidth(), buttonsShown, WindowInsets.ime.getBottom(LocalDensity.current) > 0)

/** The page's content, held above the floating buttons' strip while they are [docked]. */
internal fun Modifier.aboveDockedActions(docked: Boolean): Modifier = if (docked) padding(bottom = FloatingActionClearance) else this

/**
 * A page with floating buttons: its foot clears them, or ends above their strip while they are docked and shown.
 * With [noButtons] the window never shows them, so the foot keeps no room.
 */
@Composable
internal fun PageAboveFloatingActions(
    buttonsShown: Boolean,
    noButtons: Boolean = false,
    content: @Composable () -> Unit,
) {
    val docked = floatingActionsDocked(buttonsShown)
    val unused = noButtons || (isTightWidth() && !buttonsShown)
    val clearance = if (docked || unused) 0.dp else FloatingActionClearance
    CompositionLocalProvider(LocalFloatingActionClearance provides clearance) {
        Box(Modifier.fillMaxSize().aboveDockedActions(docked)) { content() }
    }
}

@Composable
internal fun FloatingAction(
    compact: Boolean,
    enabled: Boolean,
    label: String,
    contentDescription: String,
    icon: ImageVector,
    loading: Boolean = false,
    outlined: Boolean = false,
    onBlocked: (() -> Unit)? = null,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = tandemPalette
    val isCompact = compact || isTightWidth()
    val shape = RoundedCornerShape(TandemShapes.capsule)
    val morph = spring<Dp>(dampingRatio = 0.9f, stiffness = Spring.StiffnessMediumLow)
    val horizontalPadding by animateDpAsState(
        if (isCompact) TandemSpacing.large else TandemSpacing.extraLarge,
        if (tandemReduceMotion) snap() else morph,
        label = "floating-action-padding",
    )
    val actionColor =
        when {
            !enabled -> palette.muted
            outlined -> palette.accent
            else -> palette.accentContent
        }
    val backgroundColor =
        when {
            !enabled -> palette.raised
            outlined -> palette.surface
            else -> palette.accent
        }
    Row(
        modifier =
            modifier
                .reservesNoticeSpace()
                .height(FloatingActionHeight)
                .defaultMinSize(minWidth = FloatingActionHeight)
                .clip(shape)
                .background(backgroundColor)
                .then(if (outlined) Modifier.border(1.dp, palette.outline, shape) else Modifier)
                .semantics(mergeDescendants = true) { this.contentDescription = contentDescription }
                .busySemantics(loading)
                .floatingActionClickable(enabled, loading, label, onBlocked, onClick)
                .padding(horizontal = horizontalPadding),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (loading) {
            TandemLoadingIndicator(Modifier.size(22.dp), actionColor, 2.dp)
        } else {
            Icon(icon, contentDescription = null, modifier = Modifier.size(TandemIconSize.large), tint = actionColor)
        }
        AnimatedVisibility(
            visible = !isCompact,
            enter = tandemLabelEnter(tandemReduceMotion),
            exit = tandemLabelExit(tandemReduceMotion),
        ) {
            Text(
                label,
                modifier = Modifier.padding(start = TandemSpacing.small),
                color = actionColor,
                fontSize = TandemTypography.body,
                fontWeight = FontWeight.SemiBold,
            )
        }
    }
}

/** True while the page's last item, often its own buttons, shows but sits where the floating button would cover it. */
internal fun LazyListState.footUnderFloatingAction(): Boolean =
    canScrollForward && layoutInfo.visibleItemsInfo.lastOrNull()?.index == layoutInfo.totalItemsCount - 1

/** Taps do nothing while [loading]; a disabled action that has an [onBlocked] still answers a tap, to say why it is off. */
private fun Modifier.floatingActionClickable(
    enabled: Boolean,
    loading: Boolean,
    label: String,
    onBlocked: (() -> Unit)?,
    onClick: () -> Unit,
): Modifier =
    clickable(
        enabled = (enabled || onBlocked != null) && !loading,
        role = Role.Button,
        onClickLabel = label,
        onClick = if (enabled) onClick else onBlocked ?: onClick,
    )
