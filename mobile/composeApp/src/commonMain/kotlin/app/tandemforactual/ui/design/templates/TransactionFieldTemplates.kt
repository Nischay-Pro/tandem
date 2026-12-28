@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.design.templates

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.OutputTransformation
import androidx.compose.foundation.text.input.TextFieldBuffer
import androidx.compose.foundation.text.input.insert
import androidx.compose.material.Icon
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import app.tandemforactual.ui.core.INCOME
import app.tandemforactual.ui.core.NARROW_NO_BREAK_SPACE
import app.tandemforactual.ui.core.TANDEM_STATUS_CHIP_TINT_ALPHA
import app.tandemforactual.ui.core.TRANSFER
import app.tandemforactual.ui.design.buttons.MIN_TOUCH_TARGET
import app.tandemforactual.ui.design.icons.ConceptIcons
import app.tandemforactual.ui.design.inputs.pointerHighlight
import app.tandemforactual.ui.design.money.amountFractionRanges
import app.tandemforactual.ui.design.theme.TandemIconSize
import app.tandemforactual.ui.design.theme.TandemPalette
import app.tandemforactual.ui.design.theme.TandemShapes
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.design.theme.tandemReduceMotion
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.templates_choose_type
import app.tandemforactual.ui.generated.resources.templates_delete_transaction
import app.tandemforactual.ui.generated.resources.templates_enter_amount
import com.composables.icons.lucide.ArrowLeftRight
import com.composables.icons.lucide.ChevronDown
import com.composables.icons.lucide.HandCoins
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Trash2
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun FieldLabel(label: String) {
    Text(label, color = tandemPalette.muted, fontSize = TandemTypography.label, fontWeight = FontWeight.Medium)
}

internal data class TextFieldOptions(
    val placeholder: String = "",
    val currencySymbol: String? = null,
    val currencySymbolAfter: Boolean = false,
    val currencySymbolSpace: Boolean = false,
    val amountFractionDigits: Int? = null,
    val singleLine: Boolean = true,
    val isSecret: Boolean = false,
    val secretKeyboardType: KeyboardType = KeyboardType.Password,
    val keyboardOptions: KeyboardOptions? = null,
    val keyboardActions: KeyboardActions? = null,
    val textAlign: TextAlign = TextAlign.Start,
    val large: Boolean = false,
    val onFocusedChange: ((Boolean) -> Unit)? = null,
    val leadingIcon: ImageVector? = null,
    val leadingIconTint: Color? = null,
    val leadingIconDescription: String? = null,
    val onSubmit: (() -> Unit)? = null,
    val autoFocus: Boolean = false,
    val monospace: Boolean = false,
    val onClear: (() -> Unit)? = null,
    val searchField: Boolean = false,
    val enabled: Boolean = true,
)

internal fun currencySymbolTransformation(
    symbol: String,
    afterAmount: Boolean,
    addSpace: Boolean,
    fractionDigits: Int = 0,
): OutputTransformation {
    val separator = if (addSpace) NARROW_NO_BREAK_SPACE else ""
    return OutputTransformation {
        if (length == 0) return@OutputTransformation
        applyAmountFractionStyles(fractionDigits)
        val negative = charAt(0) == '-'
        when {
            afterAmount -> append("$separator$symbol")
            negative -> insert(1, "$symbol$separator")
            else -> insert(0, "$symbol$separator")
        }
    }
}

internal fun amountFractionTransformation(fractionDigits: Int): OutputTransformation =
    OutputTransformation { applyAmountFractionStyles(fractionDigits) }

private fun TextFieldBuffer.applyAmountFractionStyles(fractionDigits: Int) {
    val ranges = amountFractionRanges(asCharSequence().toString(), fractionDigits)
    ranges.forEach { range ->
        addStyle(SpanStyle(fontSize = 0.75.em), range.first, range.last + 1)
    }
}

internal fun transactionTypeColor(
    type: String,
    palette: TandemPalette,
) = when (type) {
    INCOME -> palette.positive
    TRANSFER -> palette.accent
    else -> palette.negative
}

/** The type's icon: a receipt for spending, money coming in for income, and arrows both ways for a transfer. */
internal fun transactionTypeIcon(type: String): ImageVector =
    when (type) {
        INCOME -> Lucide.HandCoins
        TRANSFER -> Lucide.ArrowLeftRight
        else -> ConceptIcons.transaction
    }

@Composable
internal fun AmountFieldShell(
    fill: Color,
    outline: Color,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit,
) {
    val shape = RoundedCornerShape(TandemShapes.large)
    Box(
        modifier
            .fillMaxWidth()
            .heightIn(min = 88.dp)
            .clip(shape)
            .background(fill)
            .border(1.5.dp, outline, shape)
            .then(
                if (onClick != null) {
                    Modifier.pointerHighlight(tandemPalette.text, shape, tandemReduceMotion).clickable(
                        role = Role.Button,
                        onClickLabel = stringResource(Res.string.templates_enter_amount),
                        onClick = onClick,
                    )
                } else {
                    Modifier
                },
            ).padding(horizontal = TandemSpacing.large, vertical = TandemSpacing.medium),
        contentAlignment = Alignment.Center,
        content = content,
    )
}

/** The chip's tint under its label, light enough that the type's colour stays readable as text on it; none in high contrast. */
internal fun typeChipFill(
    tone: Color,
    highContrast: Boolean,
): Color = if (highContrast) Color.Transparent else tone.copy(alpha = TANDEM_STATUS_CHIP_TINT_ALPHA)

@Composable
internal fun TransactionTypeChip(
    type: String,
    label: String,
    onClick: () -> Unit,
) {
    val palette = tandemPalette
    val typeTint = transactionTypeColor(type, palette)
    Row(
        modifier =
            Modifier
                .heightIn(min = MIN_TOUCH_TARGET)
                .clip(CircleShape)
                .background(typeChipFill(typeTint, palette.highContrast))
                .border(1.dp, typeTint.copy(alpha = 0.35f), CircleShape)
                .pointerHighlight(palette.text, CircleShape, tandemReduceMotion)
                .clickable(role = Role.Button, onClickLabel = stringResource(Res.string.templates_choose_type), onClick = onClick)
                .padding(horizontal = TandemSpacing.screen, vertical = TandemSpacing.medium),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(TandemSpacing.small),
    ) {
        Icon(transactionTypeIcon(type), contentDescription = null, modifier = Modifier.size(TandemIconSize.medium), tint = typeTint)
        Text(label, color = typeTint, fontSize = TandemTypography.body, fontWeight = FontWeight.SemiBold)
        Icon(
            Lucide.ChevronDown,
            contentDescription = null,
            modifier = Modifier.size(TandemIconSize.medium),
            tint = typeTint.copy(alpha = 0.82f),
        )
    }
}

internal enum class AmountPadKeyStyle {
    NUMBER,
    OPERATOR,
    EQUALS,
    DONE,
}

internal val AMOUNT_KEYPAD_HEIGHT = 216.dp

@Composable
internal fun FloatingTransactionDeleteAction(
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = tandemPalette
    val label = stringResource(Res.string.templates_delete_transaction)
    Box(
        modifier =
            modifier
                .size(56.dp)
                .clip(CircleShape)
                .background(palette.negative.copy(alpha = if (enabled) 0.15f else 0.08f))
                .border(1.dp, palette.negative.copy(alpha = if (enabled) 0.75f else 0.32f), CircleShape)
                .semantics(mergeDescendants = true) { contentDescription = label }
                .clickable(enabled = enabled, role = Role.Button, onClickLabel = label, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            Lucide.Trash2,
            contentDescription = null,
            modifier = Modifier.size(TandemIconSize.large),
            tint = if (enabled) palette.negative else palette.muted,
        )
    }
}
