@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.budget.grid

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.tandemforactual.ui.core.TABULAR_NUMERALS
import app.tandemforactual.ui.core.keyboard.keyPress
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.currencyFractionDigitsForDisplay
import app.tandemforactual.ui.core.state.formatCurrency
import app.tandemforactual.ui.design.money.PrivacyAmountText
import app.tandemforactual.ui.design.templates.AmountKeypadActions
import app.tandemforactual.ui.design.templates.handleAmountKeypadKey
import app.tandemforactual.ui.design.templates.handleClipboardKey
import app.tandemforactual.ui.design.templates.rememberSyncedTextFieldValueState
import app.tandemforactual.ui.design.theme.KeypadFold
import app.tandemforactual.ui.design.theme.LocalKeypadFold
import app.tandemforactual.ui.design.theme.TandemLayout
import app.tandemforactual.ui.design.theme.TandemMotion
import app.tandemforactual.ui.design.theme.TandemShapes
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemMotionSpec
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.design.theme.tandemReduceMotion
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.budget_budgeted_amount
import app.tandemforactual.ui.generated.resources.budget_waiting_to_sync
import org.jetbrains.compose.resources.stringResource

internal val GridCellMinHeight = TandemLayout.compactListRowMinHeight
internal const val GRID_EDITOR_TAG = "budget-grid-editor"
private val BAR_HEIGHT = 3.dp
private val PENDING_DOT = 6.dp
private const val APPROACHING = 0.9f

/** The budgeted amount as typed: arithmetic is allowed, and an amount that doesn't add up turns the field red. */
@Composable
internal fun BudgetGridEditor(
    context: GridCellContext,
    modifier: Modifier = Modifier,
) {
    val grid = context.grid
    val palette = tandemPalette
    val requester = remember { FocusRequester() }
    val hadFocus = remember { mutableStateOf(false) }
    val budgetedAmount = stringResource(Res.string.budget_budgeted_amount)
    val fold = LocalKeypadFold.current
    val view = remember { BringIntoViewRequester() }
    LaunchedEffect(requester) { runCatching { requester.requestFocus() } }
    val key = remember { grid.focus }
    GridEditorHandoff(grid, context, key, view)
    val actions = grid.amountActions(context.data, context.io)
    val outline by animateColorAsState(
        if (grid.draftInvalid) palette.negative else palette.accent,
        tandemMotionSpec(tandemReduceMotion, TandemMotion.COLOR_MILLIS),
        label = "grid editor outline",
    )
    val state = rememberSyncedTextFieldValueState(grid.draft) { grid.draft = it }
    BasicTextField(
        state = state,
        modifier =
            modifier
                .testTag(GRID_EDITOR_TAG)
                .focusRequester(requester)
                .onFocusChanged { grid.focusChanged(it.isFocused, hadFocus, fold.folded, context) }
                .bringIntoViewRequester(view)
                .onPreviewKeyEvent { grid.editorKey(it, actions, fold, context) }
                .semantics { contentDescription = budgetedAmount }
                .background(palette.surface, RoundedCornerShape(TandemShapes.small))
                .drawBehind {
                    val stroke = 1.5.dp.toPx()
                    drawRect(outline, topLeft = Offset(0f, size.height - stroke), size = Size(size.width, stroke))
                }.padding(horizontal = TandemSpacing.extraSmall, vertical = TandemSpacing.xxSmall),
        lineLimits = TextFieldLineLimits.SingleLine,
        readOnly = true,
        textStyle =
            TextStyle(
                color = palette.text,
                fontSize = TandemTypography.caption,
                lineHeight = TandemTypography.tightLineHeight,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.End,
                fontFeatureSettings = TABULAR_NUMERALS,
            ),
        cursorBrush = SolidColor(palette.accent),
    )
}

private fun BudgetGridState.focusChanged(
    focused: Boolean,
    hadFocus: MutableState<Boolean>,
    folded: Boolean,
    context: GridCellContext,
) {
    if (focused) {
        hadFocus.value = true
    } else if (hadFocus.value && editing && folded) {
        finishEditing(context.data, context.io)
    }
}

private fun BudgetGridState.editorKey(
    event: KeyEvent,
    actions: AmountKeypadActions,
    fold: KeypadFold,
    context: GridCellContext,
): Boolean =
    onEditorKey(event.keyPress(), context.data, context.io) ||
        handleClipboardKey(event, { context.io.paste()?.let { typeDraft(it.trim()) } }) { context.io.copy(draft.text) } ||
        handleAmountKeypadKey(event, actions) { fold.fold() }

/**
 * Keeps the open amount safe and in view: it is saved when the cell is left, the screen goes away or the window loses
 * focus, and the table scrolls to it while the keypad opens.
 */
@Composable
private fun GridEditorHandoff(
    grid: BudgetGridState,
    context: GridCellContext,
    key: GridKey?,
    view: BringIntoViewRequester,
) {
    val latest = rememberUpdatedState(context)
    val windowFocused = LocalWindowInfo.current.isWindowFocused
    val wasFocused = remember { mutableStateOf(windowFocused) }
    val stillOpen = { key != null && grid.editsAt(key) }
    SideEffect { grid.editorContext = context }
    DisposableEffect(grid) {
        onDispose {
            grid.editorContext = null
            if (stillOpen()) grid.finishEditing(latest.value.data, latest.value.io)
        }
    }
    LaunchedEffect(windowFocused) {
        if (wasFocused.value && !windowFocused && stillOpen()) grid.finishEditing(latest.value.data, latest.value.io)
        wasFocused.value = windowFocused
    }
    LaunchedEffect(grid.editing) {
        val begun = withFrameMillis { it }
        var now = begun
        while (now - begun < TandemMotion.REVEAL_MILLIS * 2) {
            view.bringIntoView()
            now = withFrameMillis { it }
        }
    }
}

/** One of a cell's three figures; a dot marks a budgeted amount still waiting to sync. */
@Composable
internal fun RowScope.GridAmountText(
    state: AppState,
    amountMinor: Long?,
    color: Color,
    bold: Boolean = false,
    pending: Boolean = false,
) {
    val waiting = stringResource(Res.string.budget_waiting_to_sync)
    Row(Modifier.weight(1f), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
        if (pending) {
            Box(
                Modifier
                    .padding(end = TandemSpacing.extraSmall)
                    .size(PENDING_DOT)
                    .background(tandemPalette.syncing, CircleShape)
                    .semantics { contentDescription = waiting },
            )
        }
        if (amountMinor == null) {
            Text("–", color = tandemPalette.muted, fontSize = TandemTypography.caption, textAlign = TextAlign.End)
        } else {
            PrivacyAmountText(
                state.formatCurrency(amountMinor),
                state.privacyModeEnabled,
                color = color,
                fontSize = TandemTypography.caption,
                fontWeight = if (bold) FontWeight.SemiBold else FontWeight.Normal,
                textAlign = TextAlign.End,
                fractionDigits = state.currencyFractionDigitsForDisplay,
            )
        }
    }
}

/** How much of the money on hand, carryover included, is spent: calm while under, amber when nearly gone, red once over. */
@Composable
internal fun GridSpendingBar(
    amounts: GridAmounts,
    modifier: Modifier = Modifier,
) {
    val palette = tandemPalette
    val fraction = spendingFraction(amounts)
    val color =
        when (spendingStatus(amounts)) {
            SpendingStatus.OVER -> palette.negative
            SpendingStatus.APPROACHING -> palette.warning
            SpendingStatus.UNDER -> palette.positive
        }
    val shown by animateFloatAsState(
        fraction,
        tandemMotionSpec(tandemReduceMotion, TandemMotion.CONTENT_SIZE_MILLIS),
        label = "grid spending",
    )
    val tint by animateColorAsState(color, tandemMotionSpec(tandemReduceMotion, TandemMotion.COLOR_MILLIS), label = "grid spending color")
    val track = palette.border
    Box(
        modifier
            .fillMaxWidth()
            .padding(horizontal = TandemSpacing.small)
            .height(BAR_HEIGHT)
            .drawBehind {
                val radius = CornerRadius(size.height / 2)
                drawRoundRect(track, cornerRadius = radius)
                if (shown > 0f) drawRoundRect(tint, size = Size(size.width * shown, size.height), cornerRadius = radius)
            },
    )
}

internal enum class SpendingStatus { UNDER, APPROACHING, OVER }

internal fun spendingFraction(amounts: GridAmounts): Float {
    val available = amounts.balance + amounts.spent
    return when {
        amounts.spent <= 0 -> 0f
        available <= 0 -> 1f
        else -> (amounts.spent.toFloat() / available).coerceIn(0f, 1f)
    }
}

internal fun spendingStatus(amounts: GridAmounts): SpendingStatus =
    when {
        amounts.balance < 0 -> SpendingStatus.OVER
        amounts.spent > 0 && spendingFraction(amounts) >= APPROACHING -> SpendingStatus.APPROACHING
        else -> SpendingStatus.UNDER
    }

@Composable
internal fun balanceColor(amountMinor: Long): Color =
    when {
        amountMinor < 0 -> tandemPalette.negative
        amountMinor > 0 -> tandemPalette.positive
        else -> tandemPalette.muted
    }
