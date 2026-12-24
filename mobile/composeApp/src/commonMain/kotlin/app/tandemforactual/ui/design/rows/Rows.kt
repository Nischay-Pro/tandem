@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.design.rows

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.Icon
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.tandemforactual.ui.design.buttons.MIN_TOUCH_TARGET
import app.tandemforactual.ui.design.cards.SurfaceCard
import app.tandemforactual.ui.design.feedback.AnimatedStatusText
import app.tandemforactual.ui.design.feedback.ProgressRingStyle
import app.tandemforactual.ui.design.theme.TandemIconSize
import app.tandemforactual.ui.design.theme.TandemLayout
import app.tandemforactual.ui.design.theme.TandemMotion
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTextStyles
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemMotionSpec
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.design.theme.tandemReduceMotion
import app.tandemforactual.ui.design.theme.tandemRevealEnter
import app.tandemforactual.ui.design.theme.tandemRevealExit
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.section_collapse
import app.tandemforactual.ui.generated.resources.section_expand
import com.composables.icons.lucide.ChevronDown
import com.composables.icons.lucide.Lucide
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.stringResource

internal data class ListRowOptions(
    val trailingColor: Color? = null,
    /** What a screen reader says for an amount in the trailing text, such as "Spending, -12.00". */
    val trailingDescription: String? = null,
    val titleColor: Color? = null,
    val dense: Boolean = false,
    val muted: Boolean = false,
    val animateChanges: Boolean = false,
    val trailingAction: ListRowAction? = null,
    val showChevron: Boolean = true,
    val badge: RowBadge? = null,
    /** What stands in the chevron's place when tapping does more than open, such as a download. */
    val openIcon: ImageVector? = null,
    /** Shows progress in the chevron's place while what was tapped gets ready. */
    val opening: Boolean = false,
    /** Whether this row is the one chosen of its list, shown as a radio button; null when tapping it opens something. */
    val choice: Boolean? = null,
    val selected: Boolean = false,
    val titleBadge: String? = null,
    /** The title or subtitle is an amount on its own, drawn with figures of equal width. */
    val titleIsAmount: Boolean = false,
    val subtitleIsAmount: Boolean = false,
    val leadingRing: RowLeadingRing? = null,
    /** The title has amounts within its words, whose cents are drawn small like every other amount. */
    val titleHasAmounts: Boolean = false,
    val problem: RowProblem? = null,
    /** A row you pick or edit by its name, so the name and its logo stay visible while names are hidden. */
    val readable: Boolean = false,
)

/** A progress ring around the row's icon, which turns round to sit inside it. */
internal data class RowLeadingRing(
    val fraction: Float,
    val color: Color,
    val description: String,
    val style: ProgressRingStyle,
)

/** A small status mark on the corner of the row's icon; a [dot] is plain and smaller, for a state the row's words give. */
internal data class RowBadge(
    val icon: ImageVector?,
    val color: Color,
    val description: String,
    val dot: Boolean = false,
)

internal data class ListRowAction(
    val icon: ImageVector,
    val contentDescription: String,
    val enabled: Boolean = true,
    val onClick: () -> Unit,
)

private const val BADGE_GLYPH_FRACTION = 0.7f
private const val EXCLAMATION_STROKE_FRACTION = 0.18f
private const val EXCLAMATION_BAR_TOP = 0.12f
private const val EXCLAMATION_BAR_BOTTOM = 0.58f
private const val EXCLAMATION_DOT_TO_STROKE = 0.6f
private const val EXCLAMATION_DOT_CENTER = 0.86f

@Composable
internal fun BoxScope.RowBadgeMark(badge: RowBadge) {
    val palette = tandemPalette
    Box(
        Modifier
            .align(Alignment.BottomEnd)
            .offset(TandemSpacing.extraSmall, TandemSpacing.extraSmall)
            .size(if (badge.dot) TandemLayout.rowDotSize else TandemLayout.rowBadgeSize)
            .clip(CircleShape)
            .background(palette.surface)
            .padding(TandemSpacing.xxSmall)
            .clip(CircleShape)
            .background(badge.color)
            .then(if (badge.dot) Modifier else Modifier.semantics { contentDescription = badge.description }),
        contentAlignment = Alignment.Center,
    ) {
        when {
            badge.dot -> Unit
            badge.icon == null -> ExclamationMark(palette.surface)
            else -> Icon(badge.icon, contentDescription = null, Modifier.fillMaxSize(BADGE_GLYPH_FRACTION), tint = palette.surface)
        }
    }
}

/** An exclamation mark drawn to the badge's size, so larger text can't push it out of the badge. */
@Composable
private fun ExclamationMark(color: Color) {
    Canvas(Modifier.fillMaxSize(BADGE_GLYPH_FRACTION)) {
        val stroke = size.minDimension * EXCLAMATION_STROKE_FRACTION
        val x = size.width / 2
        drawLine(
            color,
            Offset(x, size.height * EXCLAMATION_BAR_TOP),
            Offset(x, size.height * EXCLAMATION_BAR_BOTTOM),
            stroke,
            StrokeCap.Round,
        )
        drawCircle(color, stroke * EXCLAMATION_DOT_TO_STROKE, Offset(x, size.height * EXCLAMATION_DOT_CENTER))
    }
}

@Composable
internal fun DividerLine() {
    Box(
        Modifier
            .fillMaxWidth()
            .height(
                1.dp,
            ).background(if (tandemPalette.highContrast) tandemPalette.border else tandemPalette.border.copy(alpha = 0.8f)),
    )
}

/** The inset hairline under each row of a flat lazy list, such as Activity. */
@Composable
internal fun ListRowDivider() {
    Box(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = TandemSpacing.large)
            .height(1.dp)
            .background(if (tandemPalette.highContrast) tandemPalette.border else tandemPalette.border.copy(alpha = 0.35f)),
    )
}

/** A heading above a run of rows in a flat lazy list, such as a date in Activity. */
@Composable
internal fun ListSectionHeader(text: String) {
    Text(
        text,
        modifier = Modifier.padding(start = TandemSpacing.large, top = TandemSpacing.medium).semantics { heading() },
        color = tandemPalette.muted,
        fontSize = TandemTypography.micro,
    )
}

internal sealed interface RowLeading {
    data object None : RowLeading

    /** Whether this leading is the logo or icon of [title], a payee, category or account name that may be masked. */
    fun names(title: String): Boolean =
        when (this) {
            is Payee -> name == title
            is Account -> name == title
            is Category -> name == title
            else -> false
        }

    /** A symbol on the row's tile; with [tint], the symbol takes that colour on a soft wash of it. */
    data class Icon(
        val imageVector: ImageVector?,
        val tint: Color? = null,
        val showsSelection: Boolean = false,
        /** Says something the row's words don't, so it stays at the font sizes that hide decorative icons. */
        val meaningful: Boolean = false,
    ) : RowLeading

    data class Merchant(
        val resource: DrawableResource?,
        val fallback: ImageVector? = null,
    ) : RowLeading

    data class Letter(
        val value: String,
    ) : RowLeading

    /** The flag of a two-letter country code, EU for the European Union, hidden from screen readers; [fallback] when [code] has none. */
    data class Flag(
        val code: String?,
        val fallback: ImageVector,
    ) : RowLeading

    /** The payee's logo when one is known, otherwise [fallback]. */
    data class Payee(
        val name: String?,
        val fallback: ImageVector? = null,
    ) : RowLeading

    /** The category's icon as the Budget screen shows it: the user's pick, brand marks included, in the category's colour. */
    data class Category(
        val id: String,
        val name: String,
    ) : RowLeading

    /** The account's photo or picked icon, else its bank or brokerage logo when one is known, otherwise [fallback]. */
    data class Account(
        val name: String?,
        val fallback: ImageVector? = null,
    ) : RowLeading
}

@Composable
internal fun SectionCard(
    title: String,
    detail: String? = null,
    action: String? = null,
    onClick: (() -> Unit)? = null,
    animateDetail: Boolean = false,
    titleIsAddress: Boolean = false,
    actionContent: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    SectionCardLayout(title, detail, action, null, onClick, animateDetail, titleIsAddress, null, actionContent, content)
}

/** Fields, messages and buttons inside a [SectionCard], inset like its title; rows go straight in the card instead. */
@Composable
internal fun SectionCardBody(content: @Composable ColumnScope.() -> Unit) {
    CompositionLocalProvider(*rowsAmongFields) {
        Column(
            Modifier.fillMaxWidth().padding(TandemSpacing.large),
            verticalArrangement = Arrangement.spacedBy(TandemSpacing.medium),
            content = content,
        )
    }
}

/** True for rows placed straight in a card, which span it edge to edge and are clipped by its corners. */
internal val LocalRowsFillCard = staticCompositionLocalOf { false }

private data class SectionCollapse(
    val expanded: Boolean,
    val onToggle: () -> Unit,
)

@Composable
internal fun CollapsibleSectionCard(
    title: String,
    detail: String? = null,
    action: String? = null,
    actionColor: Color? = null,
    expanded: Boolean,
    onToggleExpanded: () -> Unit,
    onClick: (() -> Unit)? = null,
    animateDetail: Boolean = false,
    actionContent: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    SectionCardLayout(
        title,
        detail,
        action,
        actionColor,
        onClick,
        animateDetail,
        false,
        SectionCollapse(expanded, onToggleExpanded),
        actionContent,
        content,
    )
}

@Composable
private fun SectionCardLayout(
    title: String,
    detail: String?,
    action: String?,
    actionColor: Color?,
    onClick: (() -> Unit)?,
    animateDetail: Boolean,
    titleIsAddress: Boolean,
    collapse: SectionCollapse?,
    actionContent: (@Composable () -> Unit)?,
    content: @Composable ColumnScope.() -> Unit,
) {
    val palette = tandemPalette
    SurfaceCard(onClick = onClick) {
        Column {
            if (title.isNotEmpty()) {
                Row(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .rowJumpTarget(title, collapse?.onToggle)
                            .then(
                                if (collapse != null) {
                                    Modifier
                                        .heightIn(min = MIN_TOUCH_TARGET)
                                        .clickable(role = Role.Button, onClick = collapse.onToggle)
                                } else {
                                    Modifier
                                },
                            ).padding(horizontal = TandemSpacing.large, vertical = TandemSpacing.medium),
                    horizontalArrangement = Arrangement.spacedBy(TandemSpacing.medium),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val trailing: (@Composable () -> Unit)? =
                        actionContent ?: action?.let {
                            {
                                Text(
                                    it,
                                    color = actionColor ?: if (onClick != null) palette.accent else palette.muted,
                                    fontSize = TandemTypography.label,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                        }
                    ListRowBody(trailing) { SectionTitleText(title, detail, animateDetail, titleIsAddress) }
                    if (collapse != null) SectionCollapseChevron(title, collapse)
                }
                if (collapse == null || collapse.expanded) DividerLine()
            }
            if (collapse == null) {
                content()
            } else {
                AnimatedVisibility(
                    visible = collapse.expanded,
                    enter = tandemRevealEnter(tandemReduceMotion),
                    exit = tandemRevealExit(tandemReduceMotion),
                ) {
                    Column(content = content)
                }
            }
        }
    }
}

/** Title and optional detail of a section card header. */
@Composable
private fun SectionTitleText(
    title: String,
    detail: String?,
    animateDetail: Boolean,
    titleIsAddress: Boolean,
) {
    val palette = tandemPalette
    Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(TandemSpacing.extraSmall)) {
        if (titleIsAddress) {
            MiddleEllipsisText(
                title,
                Modifier.semantics(mergeDescendants = true) { heading() },
                palette.text,
                TandemTypography.body,
                FontWeight.SemiBold,
            )
        } else {
            Text(
                title,
                modifier = Modifier.semantics { heading() },
                color = palette.text,
                style = TandemTextStyles.title,
            )
        }
        if (detail != null) {
            if (animateDetail) {
                AnimatedStatusText(
                    detail,
                    palette.muted,
                    fontSize = TandemTypography.caption,
                )
            } else {
                Text(
                    detail,
                    color = palette.muted,
                    fontSize = TandemTypography.caption,
                )
            }
        }
    }
}

/** Rotating chevron that toggles a collapsible section. */
@Composable
private fun SectionCollapseChevron(
    title: String,
    collapse: SectionCollapse,
) {
    val palette = tandemPalette
    val arrowRotation by
        animateFloatAsState(
            targetValue = if (!collapse.expanded) -90f else 0f,
            animationSpec = tandemMotionSpec(tandemReduceMotion, TandemMotion.CONTROL_MILLIS),
            label = "section-chevron-$title",
        )
    Icon(
        imageVector = Lucide.ChevronDown,
        contentDescription = stringResource(if (!collapse.expanded) Res.string.section_expand else Res.string.section_collapse, title),
        modifier =
            Modifier
                .size(TandemIconSize.medium)
                .graphicsLayer { rotationZ = arrowRotation },
        tint = palette.muted,
    )
}
