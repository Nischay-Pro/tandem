@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.design.sheets

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.tandemforactual.ui.core.SHEET_CARD_BODY_TAG
import app.tandemforactual.ui.design.cards.SurfaceCard
import app.tandemforactual.ui.design.rows.rowsAmongFields
import app.tandemforactual.ui.design.templates.ButtonsThenKeypad
import app.tandemforactual.ui.design.templates.KeypadBesideWhenShort
import app.tandemforactual.ui.design.templates.LocalKeypadBeside
import app.tandemforactual.ui.design.templates.hasNumberKeypad
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.keyboardCrampsPage
import app.tandemforactual.ui.design.theme.tandemPalette

internal val SHEET_CARD_MAX_WIDTH = 440.dp

/** Room a sheet needs to keep its buttons pinned for each whole step of text enlargement, so enlarged text never leaves the body a sliver. */
private val SHEET_ROOM_PER_TEXT_STEP = 800.dp

/** Room a sheet with a number keypad needs to keep its buttons pinned: the buttons and one key row, which grow with the text. */
private val KEYPAD_SHEET_ROOM = 200.dp
private val KEYPAD_SHEET_ROOM_PER_TEXT_STEP = 160.dp

/**
 * The card inside a task sheet or dialog. Its width is capped, and in a short window the [body] shrinks and scrolls
 * while the [header] and [actions] stay in view, until the window is too short for the text size, then the
 * [actions] scroll with the body; with a number keypad that is when not even the buttons and one key row fit. Pass [scrollBody] false when the body holds its own scrolling list,
 * and give that list `Modifier.weight(1f, fill = false)` so it shrinks instead.
 */
@Composable
internal fun SheetCard(
    modifier: Modifier = Modifier,
    maxWidth: Dp = SHEET_CARD_MAX_WIDTH,
    spacing: Dp = TandemSpacing.medium,
    scrollBody: Boolean = true,
    slim: Boolean = false,
    header: (@Composable ColumnScope.() -> Unit)? = null,
    actions: (@Composable ColumnScope.() -> Unit)? = null,
    body: @Composable ColumnScope.() -> Unit,
) {
    KeypadBesideWhenShort(side = actions) {
        SheetCardContent(modifier, maxWidth, spacing, scrollBody, slim, header, actions.takeUnless { LocalKeypadBeside.current }, body)
    }
}

@Composable
private fun SheetCardContent(
    modifier: Modifier,
    maxWidth: Dp,
    spacing: Dp,
    scrollBody: Boolean,
    slim: Boolean,
    header: (@Composable ColumnScope.() -> Unit)?,
    actions: (@Composable ColumnScope.() -> Unit)?,
    body: @Composable ColumnScope.() -> Unit,
) {
    val scroll = rememberScrollState()
    val divider = tandemPalette.border
    val cramped = keyboardCrampsPage()
    BoxWithConstraints(modifier) {
        val textSteps = LocalDensity.current.fontScale - 1f
        val roomNeeded =
            if (hasNumberKeypad() &&
                !LocalKeypadBeside.current
            ) {
                KEYPAD_SHEET_ROOM + KEYPAD_SHEET_ROOM_PER_TEXT_STEP * textSteps
            } else {
                SHEET_ROOM_PER_TEXT_STEP *
                    textSteps
            }
        val actionsScroll = actions != null && (maxHeight < roomNeeded || cramped)
        val inBody = actions.takeIf { actionsScroll }
        val pinned = actions.takeUnless { actionsScroll }
        SurfaceCard(
            Modifier
                .padding(horizontal = TandemSpacing.large)
                .wrapContentWidth()
                .widthIn(max = maxWidth)
                .fillMaxWidth(),
        ) {
            Column(
                Modifier.fillMaxWidth().padding(vertical = sheetCardInset(cramped, slim)),
                verticalArrangement = Arrangement.spacedBy(spacing),
            ) {
                header?.let { SheetCardSection(spacing, Modifier, content = it) }
                SheetCardSection(
                    spacing,
                    Modifier
                        .weight(1f, fill = false)
                        .testTag(SHEET_CARD_BODY_TAG)
                        .then(if (scrollBody) Modifier.verticalScroll(scroll) else Modifier),
                ) {
                    body()
                    inBody?.invoke(this)
                }
                pinned?.let {
                    SheetCardSection(
                        spacing,
                        Modifier.drawBehind {
                            if (scroll.canScrollForward) {
                                val y = -spacing.toPx() / 2
                                drawLine(divider, Offset(0f, y), Offset(size.width, y), 1.dp.toPx())
                            }
                        },
                        provideColumn = true,
                        content = it,
                    )
                }
            }
        }
    }
}

/** The room above and below a sheet card's content; [slim] leaves only an edge. */
private fun sheetCardInset(
    cramped: Boolean,
    slim: Boolean,
): Dp =
    when {
        slim -> TandemSpacing.xxSmall
        cramped -> TandemSpacing.small
        else -> TandemSpacing.large
    }

@Composable
private fun SheetCardSection(
    spacing: Dp,
    modifier: Modifier,
    provideColumn: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    CompositionLocalProvider(*rowsAmongFields) {
        Column(
            modifier.fillMaxWidth().padding(horizontal = TandemSpacing.large),
            verticalArrangement = Arrangement.spacedBy(spacing),
        ) {
            if (provideColumn) ButtonsThenKeypad(content) else content()
        }
    }
}
