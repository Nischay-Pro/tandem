@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.budget.grid

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.movableContentOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import app.tandemforactual.ui.design.cards.SurfaceCard
import app.tandemforactual.ui.design.sheets.CountOpenLayer
import app.tandemforactual.ui.design.templates.AmountKeypad
import app.tandemforactual.ui.design.templates.AmountKeypadActions
import app.tandemforactual.ui.design.templates.keypadMargin
import app.tandemforactual.ui.design.templates.keypadPadding
import app.tandemforactual.ui.design.templates.keypadSideWidth
import app.tandemforactual.ui.design.theme.LocalKeypadFold
import app.tandemforactual.ui.design.theme.TandemMotion
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemFadeEnter
import app.tandemforactual.ui.design.theme.tandemFadeExit
import app.tandemforactual.ui.design.theme.tandemMotionSpec
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.design.theme.tandemReduceMotion
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.budget_grid_show_keypad
import org.jetbrains.compose.resources.stringResource

private val GRID_TABLE_MIN_WIDTH = 300.dp

private const val OPERATOR_CHARACTERS = "+-−×÷*/()"

/** Sets the amount being typed with nothing selected, so the next key adds to it. */
internal fun BudgetGridState.typeDraft(text: String) {
    draft = TextFieldValue(text, TextRange(text.length))
    draftInvalid = false
}

/** Whether this cell is the one being typed into. */
internal fun BudgetGridState.editsAt(key: GridKey): Boolean = editing && focus == key

/** The decimal mark of the budget's amounts, or null when they have no decimals. */
private fun BudgetGridIo.decimalMark(): Char? = format(1L).filterNot { it.isDigit() }.lastOrNull()

/** The text the next key adds to: nothing while the whole amount is selected, so the first key replaces it. */
private fun BudgetGridState.typedBase(): String = if (draft.selection.collapsed) draft.text else ""

private fun withOperator(
    text: String,
    operator: String,
): String =
    when {
        text.isEmpty() -> if (operator == "−") operator else text
        text.last() in "+-−×÷*/" -> text.dropLast(1) + operator
        else -> text + operator
    }

private fun withDecimalMark(
    text: String,
    mark: Char,
): String {
    val number = text.takeLastWhile { it !in OPERATOR_CHARACTERS }
    return when {
        mark in number -> text
        number.isEmpty() -> text + "0" + mark
        else -> text + mark
    }
}

/** The keypad's keys for the open cell: they type into the same amount the keyboard does, sums included, as today. */
internal fun BudgetGridState.amountActions(
    data: BudgetGridData,
    io: BudgetGridIo,
): AmountKeypadActions {
    val mark = io.decimalMark()
    val below = data.cell(focus)?.let { it.row + 1 < data.size.rows } == true
    return AmountKeypadActions(
        onDigit = { typeDraft(typedBase() + it) },
        onDelete = { typeDraft(if (draft.selection.collapsed) draft.text.dropLast(1) else "") },
        onOperator = { typeDraft(withOperator(draft.text, it)) },
        onEquals = { evaluateAmount(draft.text, io::parse)?.let { typeDraft(io.format(it)) } ?: run { draftInvalid = true } },
        onDone = { if (commit(data, io)) moveDown(data, io) },
        onDecimal = mark?.let { { typeDraft(withDecimalMark(typedBase(), it)) } },
        onClear = { typeDraft("") },
        hasNext = below,
    )
}

private fun BudgetGridState.moveDown(
    data: BudgetGridData,
    io: BudgetGridIo,
) {
    val from = data.cell(focus) ?: return
    val target = from.moved(1, 0, data.size).takeIf { it != from }
    data.key(target ?: return)?.let { next ->
        focusOn(next)
        startEditing(data, io, null)
    }
}

/**
 * Lays out the table with the keypad of the cell being typed into: beside it at the end side when the table keeps room,
 * else under it. The table only resizes, so it keeps its scroll position. The keypad stays folded while keys are typed
 * on a keyboard, and a button brings it back.
 */
@Composable
internal fun GridKeypadHost(
    grid: BudgetGridState,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val fold = LocalKeypadFold.current
    val reduceMotion = tandemReduceMotion
    val current = rememberUpdatedState(content)
    val table = remember { movableContentOf { current.value() } }
    val context = grid.editorContext
    val shown = grid.editing && context != null && !fold.folded
    val size = tandemMotionSpec<IntSize>(reduceMotion, TandemMotion.REVEAL_MILLIS)
    if (grid.editing) CountOpenLayer()
    BoxWithConstraints(modifier.fillMaxSize()) {
        val tableMin = GRID_TABLE_MIN_WIDTH * maxOf(1f, LocalDensity.current.fontScale)
        val fullWidth = maxWidth
        val sideWidth = keypadSideWidth(fullWidth)?.takeIf { fullWidth - it >= tableMin }
        if (sideWidth != null) {
            Row(Modifier.fillMaxSize()) {
                Box(Modifier.weight(1f).fillMaxHeight()) { table() }
                AnimatedVisibility(
                    visible = shown,
                    enter = expandHorizontally(size) + tandemFadeEnter(reduceMotion),
                    exit = shrinkHorizontally(size) + tandemFadeExit(reduceMotion),
                ) {
                    Box(Modifier.width(sideWidth).fillMaxHeight(), contentAlignment = Alignment.BottomCenter) {
                        GridKeypadCard(grid, sideWidth)
                    }
                }
            }
        } else {
            Column(Modifier.fillMaxSize()) {
                Box(Modifier.weight(1f)) { table() }
                AnimatedVisibility(
                    visible = shown,
                    enter = expandVertically(size) + tandemFadeEnter(reduceMotion),
                    exit = shrinkVertically(size) + tandemFadeExit(reduceMotion),
                ) { GridKeypadCard(grid, fullWidth) }
            }
        }
        if (grid.editing && fold.folded) ShowKeypadButton(Modifier.align(Alignment.BottomEnd)) { fold.unfold() }
    }
}

@Composable
private fun GridKeypadCard(
    grid: BudgetGridState,
    width: Dp,
) {
    val context = grid.editorContext ?: return
    val margin = keypadMargin(width)
    SurfaceCard(Modifier.padding(margin)) {
        Box(Modifier.padding(keypadPadding(width))) {
            AmountKeypad(
                actions = grid.amountActions(context.data, context.io),
                decimalSeparator =
                    context.io
                        .format(1L)
                        .filterNot { it.isDigit() }
                        .lastOrNull() ?: '.',
                onPaste = { context.io.paste()?.let { pasted -> grid.typeDraft(pasted.trim()) } },
                onCopy = { context.io.copy(grid.draft.text) },
                takesFocus = false,
            )
        }
    }
}

@Composable
private fun ShowKeypadButton(
    modifier: Modifier,
    onClick: () -> Unit,
) {
    SurfaceCard(modifier.padding(TandemSpacing.large), onClick = onClick) {
        Text(
            stringResource(Res.string.budget_grid_show_keypad),
            Modifier.padding(horizontal = TandemSpacing.medium, vertical = TandemSpacing.small),
            color = tandemPalette.accent,
            fontSize = TandemTypography.caption,
        )
    }
}
