@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.review

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.Icon
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.tandemforactual.ui.core.state.TransactionItem
import app.tandemforactual.ui.core.ui.AccountIconTile
import app.tandemforactual.ui.core.ui.LocalMaskNames
import app.tandemforactual.ui.core.ui.maskedName
import app.tandemforactual.ui.design.buttons.MIN_TOUCH_TARGET
import app.tandemforactual.ui.design.icons.ConceptIcons
import app.tandemforactual.ui.design.icons.logoTileColor
import app.tandemforactual.ui.design.icons.rememberMerchantArtwork
import app.tandemforactual.ui.design.money.amountAnnotatedString
import app.tandemforactual.ui.design.money.amountColor
import app.tandemforactual.ui.design.money.tabularTextStyle
import app.tandemforactual.ui.design.theme.TandemIconSize
import app.tandemforactual.ui.design.theme.TandemMotion
import app.tandemforactual.ui.design.theme.TandemShapes
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemMotionSpec
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.design.theme.tandemReduceMotion
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.review_category_needed
import app.tandemforactual.ui.generated.resources.review_other
import app.tandemforactual.ui.generated.resources.review_skip_for_now
import com.composables.icons.lucide.CalendarDays
import com.composables.icons.lucide.Check
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.X
import kotlin.math.abs
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

/** How far a card must travel, as a share of its width, before letting go decides it. */
private const val MAX_SWIPE_TILT_DEGREES = 8f

private const val SWIPE_EXIT_WIDTHS = 1.4f

private const val SWIPE_THRESHOLD = 0.32f

/**
 * The transaction under review as a card: drag it right to categorize, left to skip. It tilts as it moves and names what
 * letting go will do; [onSkip] and [onAccept] also serve the buttons and screen readers.
 */
@Composable
internal fun ReviewCard(
    item: TransactionItem,
    amount: String,
    acceptLabel: String,
    footer: @Composable () -> Unit,
    onSkip: () -> Unit,
    onAccept: () -> Unit,
    modifier: Modifier = Modifier,
    acceptEnabled: Boolean = true,
) {
    val offset = remember(item.recordId) { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val reduceMotion = tandemReduceMotion
    val skipLabel = stringResource(Res.string.review_skip_for_now)
    val skip by rememberUpdatedState(onSkip)
    val accept by rememberUpdatedState(onAccept)
    val canAccept by rememberUpdatedState(acceptEnabled)
    val shownId by rememberUpdatedState(item.recordId)
    BoxWithConstraints(modifier) {
        val width = with(LocalDensity.current) { maxWidth.toPx() }
        val progress = swipeProgress(offset.value, width)
        Box(
            Modifier
                .fillMaxWidth()
                .graphicsLayer {
                    translationX = offset.value
                    rotationZ = if (reduceMotion) 0f else progress * MAX_SWIPE_TILT_DEGREES
                }.pointerInput(item.recordId, reduceMotion) {
                    val settle: AnimationSpec<Float> = if (reduceMotion) snap() else spring()
                    detectHorizontalDragGestures(
                        onDragEnd = {
                            val cardWidth = size.width.toFloat()
                            val toRight = offset.value > 0
                            val decided = abs(swipeProgress(offset.value, cardWidth)) >= 1f && (!toRight || canAccept)
                            scope.launch {
                                if (decided) {
                                    offset.animateTo(
                                        if (toRight) cardWidth * SWIPE_EXIT_WIDTHS else -cardWidth * SWIPE_EXIT_WIDTHS,
                                        tandemMotionSpec(reduceMotion, TandemMotion.CONTROL_MILLIS),
                                    )
                                    // A sync may have put another card here while this one flew off.
                                    if (shownId == item.recordId) (if (toRight) accept else skip)()
                                    offset.snapTo(0f)
                                } else {
                                    offset.animateTo(0f, settle)
                                }
                            }
                        },
                        onDragCancel = { scope.launch { offset.animateTo(0f, settle) } },
                    ) { change, delta ->
                        change.consume()
                        val next = if (canAccept) offset.value + delta else (offset.value + delta).coerceAtMost(0f)
                        scope.launch { offset.snapTo(next) }
                    }
                }.semantics(mergeDescendants = true) {
                    customActions =
                        listOfNotNull(
                            CustomAccessibilityAction(skipLabel) { skip().let { true } },
                            CustomAccessibilityAction(
                                acceptLabel,
                            ) { if (canAccept) accept().let { true } else false }.takeIf { acceptEnabled },
                        )
                },
        ) {
            ReviewCardFace(item, amount, footer)
            SwipeHint(progress, acceptLabel, Modifier.matchParentSize().clearAndSetSemantics {})
        }
    }
}

/** How far toward deciding a drag of [offset] is on a card [width] wide, from -1 (skip) to 1 (accept). */
internal fun swipeProgress(
    offset: Float,
    width: Float,
): Float = if (width > 0f && offset.isFinite()) (offset / (width * SWIPE_THRESHOLD)).coerceIn(-1f, 1f) else 0f

@Composable
private fun ReviewCardFace(
    item: TransactionItem,
    amount: String,
    footer: @Composable () -> Unit,
) {
    val palette = tandemPalette
    val shape = RoundedCornerShape(TandemShapes.capsule)
    Column(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(palette.raised)
            .border(1.dp, palette.border, shape)
            .padding(TandemSpacing.large),
        verticalArrangement = Arrangement.spacedBy(TandemSpacing.small),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(TandemSpacing.small)) {
            AccountIconTile(item.account)
            Text(
                maskedName(item.account),
                color = palette.muted,
                fontSize = TandemTypography.compactBody,
            )
        }
        Detail(Lucide.CalendarDays, item.dateLabel)
        Text(
            amountAnnotatedString(amount),
            color = amountColor(item.amountMinorUnits > 0),
            fontSize = TandemTypography.heroTitle,
            fontWeight = FontWeight.Bold,
            style = tabularTextStyle,
        )
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(TandemSpacing.small)) {
            rememberMerchantArtwork(item.merchantIcon.takeUnless { LocalMaskNames.current })?.let { logo ->
                Image(
                    logo,
                    contentDescription = null,
                    modifier =
                        Modifier
                            .size(28.dp)
                            .clip(RoundedCornerShape(TandemShapes.small))
                            .background(logoTileColor(logo, palette.raised))
                            .padding(TandemSpacing.xxSmall),
                )
            }
            Text(
                maskedName(item.payee),
                color = palette.text,
                fontSize = TandemTypography.cardTitle,
                fontWeight = FontWeight.SemiBold,
            )
        }
        if (item.notes.isNotBlank()) {
            Text(
                maskedName(item.notes),
                color = palette.muted,
                fontSize = TandemTypography.compactBody,
            )
        }
        footer()
    }
}

@Composable
private fun Detail(
    icon: ImageVector,
    text: String,
) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(TandemSpacing.small)) {
        Icon(icon, null, Modifier.size(TandemIconSize.small), tint = tandemPalette.muted)
        Text(text, color = tandemPalette.muted, fontSize = TandemTypography.compactBody)
    }
}

/**
 * Names what letting go does, fading in with the drag: green with a tick to accept on the right, red with a cross to skip on
 * the left. Its circle fills once letting go would decide.
 */
@Composable
private fun SwipeHint(
    progress: Float,
    acceptLabel: String,
    modifier: Modifier,
) {
    if (progress == 0f) return
    val palette = tandemPalette
    val accept = progress > 0
    val tint = if (accept) palette.approve else palette.decline
    val markContent = if (accept) palette.approveContent else palette.declineContent
    val decided = abs(progress) >= 1f
    val colorSpec = tandemMotionSpec<Color>(tandemReduceMotion, TandemMotion.COLOR_MILLIS)
    val circle by animateColorAsState(
        if (decided) tint else palette.background.copy(alpha = 0.9f),
        colorSpec,
        label = "review-swipe-circle",
    )
    val mark by animateColorAsState(if (decided) markContent else tint, colorSpec, label = "review-swipe-mark")
    val shape = RoundedCornerShape(TandemShapes.capsule)
    Box(
        modifier
            .clip(shape)
            .background(tint.copy(alpha = 0.42f * abs(progress)))
            .border(2.dp, tint.copy(alpha = abs(progress)), shape)
            .padding(TandemSpacing.large),
        contentAlignment = if (accept) Alignment.TopStart else Alignment.TopEnd,
    ) {
        Column(
            Modifier.graphicsLayer { alpha = abs(progress) },
            horizontalAlignment = if (accept) Alignment.Start else Alignment.End,
            verticalArrangement = Arrangement.spacedBy(TandemSpacing.small),
        ) {
            Box(
                Modifier.size(52.dp).clip(RoundedCornerShape(TandemShapes.pill)).background(circle),
                contentAlignment = Alignment.Center,
            ) {
                Icon(if (accept) Lucide.Check else Lucide.X, null, Modifier.size(26.dp), tint = mark)
            }
            Text(
                if (accept) acceptLabel else stringResource(Res.string.review_skip_for_now),
                color = palette.text,
                fontSize = TandemTypography.sectionTitle,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}

/** The card's footer: the suggested category to accept, or a note that one is needed, plus a way to pick another. */
@Composable
internal fun ReviewCardFooter(
    suggestion: String?,
    enabled: Boolean = true,
    onPick: () -> Unit,
) {
    val palette = tandemPalette
    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(TandemSpacing.small),
    ) {
        ReviewChip(
            suggestion ?: stringResource(Res.string.review_category_needed),
            if (suggestion == null) palette.warning else palette.accent,
            ConceptIcons.category,
            onPick,
            modifier = Modifier.weight(1f, fill = false),
            enabled = enabled,
        )
        if (suggestion != null) ReviewChip(stringResource(Res.string.review_other), palette.muted, null, onPick, enabled = enabled)
    }
}

@Composable
private fun ReviewChip(
    label: String,
    color: Color,
    icon: ImageVector?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val shape = RoundedCornerShape(TandemShapes.pill)
    Row(
        modifier
            .heightIn(min = MIN_TOUCH_TARGET)
            .clip(shape)
            .background(color.copy(alpha = 0.16f))
            .border(1.dp, color.copy(alpha = 0.5f), shape)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = TandemSpacing.medium, vertical = TandemSpacing.small),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(TandemSpacing.small),
    ) {
        if (icon != null) Icon(icon, null, Modifier.size(TandemIconSize.small), tint = color)
        Text(
            label,
            color = tandemPalette.text,
            fontSize = TandemTypography.label,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
