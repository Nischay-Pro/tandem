@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.design.rows

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.Icon
import androidx.compose.material.LocalTextStyle
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import app.tandemforactual.ui.core.LIST_ROW_CHEVRON_TAG
import app.tandemforactual.ui.core.MUTED_LOGO_ALPHA
import app.tandemforactual.ui.design.buttons.TandemIconButton
import app.tandemforactual.ui.design.feedback.AnimatedStatusText
import app.tandemforactual.ui.design.feedback.Badge
import app.tandemforactual.ui.design.feedback.HapticEvent
import app.tandemforactual.ui.design.feedback.ProgressRing
import app.tandemforactual.ui.design.feedback.TandemHaptics
import app.tandemforactual.ui.design.feedback.rememberTandemHaptics
import app.tandemforactual.ui.design.icons.LogoPainter
import app.tandemforactual.ui.design.icons.logoTileColor
import app.tandemforactual.ui.design.icons.rememberMerchantArtwork
import app.tandemforactual.ui.design.inputs.pointerHighlight
import app.tandemforactual.ui.design.money.PrivacyAmountText
import app.tandemforactual.ui.design.money.amountAnnotatedString
import app.tandemforactual.ui.design.money.looksLikeAmount
import app.tandemforactual.ui.design.money.tabularTextStyle
import app.tandemforactual.ui.design.theme.TandemIconSize
import app.tandemforactual.ui.design.theme.TandemLayout
import app.tandemforactual.ui.design.theme.TandemShapes
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.design.theme.tandemReduceMotion
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.row_select
import com.composables.icons.lucide.Check
import com.composables.icons.lucide.ChevronRight
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Square
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun ListRow(
    title: String,
    subtitle: String? = null,
    trailing: String? = null,
    leading: RowLeading,
    options: ListRowOptions = ListRowOptions(),
    modifier: Modifier = Modifier,
    onLongClick: (() -> Unit)? = null,
    onClick: (() -> Unit)? = null,
    subtitleContent: (@Composable () -> Unit)? = null,
    trailingContent: (@Composable () -> Unit)? = null,
) {
    val palette = tandemPalette
    val titleColor = if (options.muted) palette.muted else options.titleColor ?: palette.text
    val rowMinHeight = if (options.dense) TandemLayout.compactListRowMinHeight else TandemLayout.listRowMinHeight
    val fontScale = LocalDensity.current.fontScale
    val stackTrailing = fontScale >= 1.5f
    val showLeading = leading != RowLeading.None && (fontScale < LEADING_HIDDEN_FONT_SCALE || options.keepsLeading(leading))
    val haptics = rememberTandemHaptics()
    val selectLabel = stringResource(Res.string.row_select, title)
    Row(
        modifier =
            modifier
                .bleedHorizontally(rowBleed)
                .fillMaxWidth()
                .defaultMinSize(minHeight = rowMinHeight)
                .rowJumpTarget(title, onClick)
                .then(if (options.selected) Modifier.background(palette.accentSurface).semantics { selected = true } else Modifier)
                .then(
                    listRowClicks(ListRowClickLabels(title, selectLabel), palette.text, tandemReduceMotion, haptics, onClick, onLongClick),
                ).padding(
                    horizontal = TandemLayout.listRowHorizontalInset,
                    vertical =
                        if (options.dense) {
                            TandemLayout.compactListRowVerticalInset
                        } else {
                            TandemLayout.listRowVerticalInset
                        },
                ),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(TandemLayout.listRowGap),
    ) {
        if (showLeading) {
            ListRowLeadingTile(title, leading, options, titleColor)
        }
        val trailingText: (@Composable () -> Unit)? =
            trailing?.takeIf { trailingContent == null }?.let { { ListRowTrailingText(it, options) } }
        ListRowBody(trailingContent.takeUnless { stackTrailing } ?: trailingText) {
            ListRowText(title, subtitle, options, titleColor, subtitleContent, trailingContent.takeIf { stackTrailing })
        }
        ListRowTrailing(options, showChevron = onClick != null && options.showChevron && trailing == null, trailingContent)
    }
}

@Composable
private fun ListRowTitle(
    title: String,
    color: Color,
    options: ListRowOptions,
    modifier: Modifier = Modifier,
) {
    val tabular = options.titleIsAmount
    if (options.animateChanges) {
        AnimatedStatusText(
            title,
            color,
            modifier,
            fontSize = TandemTypography.body,
            fontWeight = FontWeight.Medium,
            tabularFigures = tabular,
        )
    } else {
        Text(
            if (options.titleHasAmounts) amountAnnotatedString(title) else AnnotatedString(title),
            modifier,
            color = color,
            fontSize = TandemTypography.body,
            fontWeight = FontWeight.Medium,
            style = if (tabular) tabularTextStyle else LocalTextStyle.current,
        )
    }
}

private class ListRowClickLabels(
    val click: String,
    val longClick: String,
)

private fun listRowClicks(
    labels: ListRowClickLabels,
    highlight: Color,
    reduceMotion: Boolean,
    haptics: TandemHaptics,
    onClick: (() -> Unit)?,
    onLongClick: (() -> Unit)?,
): Modifier =
    if (onClick != null || onLongClick != null) {
        Modifier
            .pointerHighlight(highlight, reduceMotion = reduceMotion)
            .combinedClickable(
                role = Role.Button,
                onClickLabel = labels.click,
                onLongClickLabel = labels.longClick,
                hapticFeedbackEnabled = false,
                onClick = onClick ?: {},
                onLongClick =
                    onLongClick?.let { longClick ->
                        {
                            haptics.perform(HapticEvent.LONG_PRESS)
                            longClick()
                        }
                    },
            )
    } else {
        Modifier
    }

/** Leading icon, merchant logo or letter tile of a list row, with its badge. */
@Composable
private fun ListRowLeadingTile(
    title: String,
    leading: RowLeading,
    options: ListRowOptions,
    titleColor: Color,
) {
    val palette = tandemPalette
    val logos = LocalRowLogos.current
    val shown = resolvedLeading(leading, logos)
    val artwork = rememberLeadingArtwork(shown, logos)
    val resolvedPainter =
        when {
            artwork.chosen != null -> null
            artwork.chosenArtworkResource != null -> artwork.chosenArtwork
            else -> artwork.bankIcon ?: artwork.merchantArtwork
        }
    val resolvedVector = if (artwork.chosenArtwork != null) null else leadingVector(shown, artwork.chosen)
    val tint = (shown as? RowLeading.Icon)?.tint?.takeUnless { options.muted }
    val tileSize = if (options.dense) TandemLayout.compactListRowLeadingSize else TandemLayout.listRowLeadingSize
    val ring = options.leadingRing
    val tileShape = if (ring == null) RoundedCornerShape(TandemShapes.medium) else CircleShape
    val selectionIcon = (shown as? RowLeading.Icon)?.takeIf { it.showsSelection }
    val isBoxCheckbox = selectionIcon?.imageVector == Lucide.Check || selectionIcon?.imageVector == Lucide.Square
    val checkboxSelected = selectionIcon?.imageVector == Lucide.Check
    val tile =
        @Composable {
            val baseModifier =
                Modifier
                    .size(if (ring == null) tileSize else tileSize - (ring.style.stroke + TandemSpacing.xxSmall) * 2)
                    .clip(tileShape)
            val styledModifier =
                if (isBoxCheckbox) {
                    baseModifier
                        .border(
                            1.dp,
                            if (checkboxSelected) palette.accent.copy(alpha = 0.55f) else palette.outline.copy(alpha = 0.45f),
                            tileShape,
                        ).background(
                            if (checkboxSelected) palette.accentSurface else palette.raised,
                        )
                } else {
                    baseModifier
                        .tileOutline(tileShape)
                        .background(
                            tint?.copy(alpha = TINT_WASH)?.compositeOver(palette.raised)
                                ?: logoTileColor(resolvedPainter, if (options.muted) palette.surface else palette.raised, options.muted),
                        )
                }
            Box(
                modifier = styledModifier,
                contentAlignment = Alignment.Center,
            ) {
                val glyphVector = if (isBoxCheckbox && !checkboxSelected) null else resolvedVector
                val glyph = LeadingGlyph(artwork.photo, resolvedPainter, glyphVector, tint)
                ListRowLeadingContent(shown, glyph, if (ring == null) options else options.copy(dense = true), titleColor)
            }
        }
    Box {
        if (ring == null) tile() else ProgressRing(ring.fraction, ring.color, ring.description, tileSize, ring.style) { tile() }
        options.badge?.let { RowBadgeMark(it) }
    }
}

private class LeadingGlyph(
    val photo: ImageBitmap?,
    val painter: LogoPainter?,
    val vector: ImageVector?,
    val tint: Color?,
)

@Composable
private fun ListRowLeadingContent(
    shown: RowLeading,
    glyph: LeadingGlyph,
    options: ListRowOptions,
    titleColor: Color,
) {
    val palette = tandemPalette
    val resolvedPainter = glyph.painter
    val resolvedVector = glyph.vector
    val tint = glyph.tint
    when {
        glyph.photo != null -> {
            AccountPhotoFill(glyph.photo)
        }

        resolvedPainter != null -> {
            Image(
                painter = resolvedPainter,
                contentDescription = null,
                modifier =
                    Modifier
                        .size(if (options.dense) TandemLayout.compactListRowLogoSize else TandemLayout.listRowLogoSize)
                        .padding(TandemSpacing.xxSmall)
                        .alpha(if (options.muted) MUTED_LOGO_ALPHA else 1f),
                contentScale = ContentScale.Fit,
            )
        }

        resolvedVector != null -> {
            Icon(
                imageVector = resolvedVector,
                contentDescription = null,
                modifier =
                    Modifier.size(
                        if (options.dense) TandemLayout.compactListRowIconSize else TandemLayout.listRowIconSize,
                    ),
                tint = tint ?: if (options.muted) palette.muted else palette.accent,
            )
        }

        shown is RowLeading.Flag && shown.code != null -> {
            FlagGlyph(shown.code, if (options.dense) TandemLayout.compactListRowFlagSize else TandemLayout.listRowFlagSize)
        }

        shown is RowLeading.Letter -> {
            Text(
                shown.value,
                modifier = Modifier.clearAndSetSemantics {},
                color = titleColor,
                fontSize = if (options.dense) TandemTypography.action else TandemTypography.cardTitle,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}

private data class LeadingArtwork(
    val bankIcon: LogoPainter?,
    val photo: ImageBitmap?,
    val chosen: ImageVector?,
    val chosenArtworkResource: DrawableResource?,
    val chosenArtwork: LogoPainter?,
    val merchantArtwork: LogoPainter?,
)

@Composable
private fun rememberLeadingArtwork(
    leading: RowLeading,
    logos: RowLogos?,
): LeadingArtwork {
    val accountName = (leading as? RowLeading.Account)?.name?.takeIf(String::isNotBlank)
    val merchantResource =
        when (leading) {
            is RowLeading.Merchant -> leading.resource
            is RowLeading.Payee -> leading.name?.takeIf(String::isNotBlank)?.let { logos?.payee?.invoke(it) }
            is RowLeading.Account -> accountName?.let { logos?.account?.invoke(it) }
            else -> null
        }
    val chosenArtworkResource = accountName?.let { logos?.chosenArtwork?.invoke(it) }
    return LeadingArtwork(
        bankIcon = accountName?.let { logos?.bankIcon?.invoke(it) },
        photo = accountName?.let { logos?.photo?.invoke(it) },
        chosen = accountName?.let { logos?.chosenIcon?.invoke(it) },
        chosenArtworkResource = chosenArtworkResource,
        chosenArtwork = rememberMerchantArtwork(chosenArtworkResource),
        merchantArtwork = rememberMerchantArtwork(merchantResource),
    )
}

/** The title column with [trailing] centered beside it, or under it once beside it would squeeze a word of the title apart. */
@Composable
internal fun RowScope.ListRowBody(
    trailing: (@Composable () -> Unit)?,
    text: @Composable () -> Unit,
) {
    Layout(
        content = {
            Box { text() }
            if (trailing != null) Box { trailing() }
        },
        modifier = Modifier.weight(1f),
    ) { measurables, constraints ->
        val width = constraints.maxWidth
        val gap = TandemLayout.listRowGap.roundToPx()
        val value = measurables.getOrNull(1)?.measure(Constraints(maxWidth = width, maxHeight = constraints.maxHeight))
        val titleRoom = maxOf(LIST_ROW_MIN_TITLE_WIDTH.roundToPx(), measurables[0].minIntrinsicWidth(constraints.maxHeight))
        val beside = value == null || value.width == 0 || value.width + gap <= width - titleRoom
        val textWidth = if (value != null && value.width > 0 && beside) width - value.width - gap else width
        val label = measurables[0].measure(Constraints(textWidth, textWidth, 0, constraints.maxHeight))
        val under = TandemSpacing.extraSmall.roundToPx()
        val height =
            when {
                value == null -> label.height
                beside -> maxOf(label.height, value.height)
                else -> label.height + under + value.height
            }.coerceAtLeast(constraints.minHeight)
        layout(width, height) {
            if (value == null || beside) {
                label.place(0, (height - label.height) / 2)
                value?.place(width - value.width, (height - value.height) / 2)
            } else {
                label.place(0, 0)
                value.place(width - value.width, label.height + under)
            }
        }
    }
}

private val LIST_ROW_MIN_TITLE_WIDTH = 112.dp

/** Title, subtitle and (at large font scales) stacked trailing content of a list row; every line wraps in full. */
@Composable
private fun ListRowText(
    title: String,
    subtitle: String?,
    options: ListRowOptions,
    titleColor: Color,
    subtitleContent: (@Composable () -> Unit)?,
    stackedTrailing: (@Composable () -> Unit)?,
) {
    val palette = tandemPalette
    Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(TandemSpacing.extraSmall)) {
        val badge = options.titleBadge
        if (badge == null) {
            ListRowTitle(title, titleColor, options)
        } else {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(TandemSpacing.small)) {
                ListRowTitle(title, titleColor, options, Modifier.weight(1f, fill = false))
                Badge(badge)
            }
        }
        if (subtitleContent != null) {
            subtitleContent()
        } else if (subtitle != null) {
            if (options.animateChanges) {
                AnimatedStatusText(
                    subtitle,
                    palette.muted,
                    fontSize = TandemTypography.caption,
                    fractionDigits = 2,
                    tabularFigures = options.subtitleIsAmount,
                )
            } else {
                Text(
                    amountAnnotatedString(subtitle),
                    color = palette.muted,
                    fontSize = TandemTypography.caption,
                    style = if (options.subtitleIsAmount) tabularTextStyle else LocalTextStyle.current,
                )
            }
        }
        if (stackedTrailing != null) {
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) { stackedTrailing() }
        }
    }
}

/** A row's trailing value on one line, shrinking before it wraps; it moves under the title when it doesn't fit beside it. */
@Composable
private fun ListRowTrailingText(
    trailing: String,
    options: ListRowOptions,
) {
    val color = if (options.muted) tandemPalette.muted else options.trailingColor ?: tandemPalette.muted
    if (options.animateChanges) {
        AnimatedStatusText(
            trailing,
            color,
            fontSize = TandemTypography.compactBody,
            fontWeight = FontWeight.SemiBold,
            fractionDigits = 2,
            textAlign = TextAlign.End,
            tabularFigures = true,
        )
    } else if (looksLikeAmount(trailing)) {
        PrivacyAmountText(
            trailing,
            privacyModeEnabled = false,
            color = color,
            fontSize = TandemTypography.compactBody,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.End,
        )
    } else {
        Text(trailing, color = color, fontSize = TandemTypography.compactBody, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.End)
    }
}

/** The chevron of a row that opens something, for custom trailing content to end with. */
@Composable
internal fun RowChevron() {
    Icon(
        Lucide.ChevronRight,
        contentDescription = null,
        modifier = Modifier.size(TandemIconSize.medium).clearAndSetSemantics { testTag = LIST_ROW_CHEVRON_TAG },
        tint = tandemPalette.muted,
    )
}

/** Chevron and trailing action of a list row. */
@Composable
private fun ListRowTrailing(
    options: ListRowOptions,
    showChevron: Boolean,
    trailingContent: (@Composable () -> Unit)?,
) {
    val palette = tandemPalette
    if (trailingContent == null && showChevron) RowChevron()
    options.trailingAction?.let { action ->
        TandemIconButton(
            icon = action.icon,
            contentDescription = action.contentDescription,
            modifier = Modifier.padding(start = TandemSpacing.extraSmall),
            sizeDp = 40,
            iconSizeDp = 18,
            enabled = action.enabled,
            tint = palette.accent,
            containerColor = palette.raised,
            onClick = action.onClick,
        )
    }
}

private const val TINT_WASH = 0.16f

/** At the largest text sizes a row drops its decorative icon so the words keep the room. */
private const val LEADING_HIDDEN_FONT_SCALE = 1.8f
