package app.tandemforactual.ui.design.rows

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import app.tandemforactual.ui.core.format.flagEmoji
import app.tandemforactual.ui.design.icons.ConceptIcons
import app.tandemforactual.ui.design.icons.LogoPainter
import app.tandemforactual.ui.design.icons.logoTileColor
import app.tandemforactual.ui.design.templates.financeIcon
import app.tandemforactual.ui.design.theme.tandemPalette
import com.composables.icons.lucide.Check
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Receipt
import com.composables.icons.lucide.Square
import com.composables.icons.lucide.Store
import com.composables.icons.lucide.WalletCards

private const val TINT_WASH = 0.16f

/** A category row's leading as the Budget screen draws it, from [logos]; any other leading as it is. */
@Composable
internal fun resolvedLeading(
    leading: RowLeading,
    logos: RowLogos?,
): RowLeading = (leading as? RowLeading.Category)?.let { logos?.categoryLeading?.invoke(it.id, it.name) } ?: leading

/** The symbol a row's leading tile falls back to when it has no logo or photo, or null for none; never guessed from the row's title. */
internal fun leadingVector(
    leading: RowLeading,
    chosen: ImageVector?,
): ImageVector? =
    when (leading) {
        RowLeading.None, is RowLeading.Letter -> null
        is RowLeading.Flag -> leading.fallback.takeIf { flagEmoji(leading.code.orEmpty()).isEmpty() }
        is RowLeading.Icon -> leading.imageVector ?: Lucide.Receipt
        is RowLeading.Merchant -> leading.fallback ?: ConceptIcons.payee
        is RowLeading.Payee -> payeeVector(leading)
        is RowLeading.Account -> chosen ?: leading.fallback ?: ConceptIcons.account
        is RowLeading.Category -> financeIcon(leading.name) ?: ConceptIcons.category
    }

private fun payeeVector(leading: RowLeading.Payee): ImageVector =
    leading.fallback ?: financeIcon(leading.name.orEmpty()) ?: ConceptIcons.payee

/** Whether the row's icon carries meaning, so it stays even at the font sizes that hide decorative icons. */
internal fun ListRowOptions.keepsLeading(leading: RowLeading): Boolean =
    badge != null || leadingRing != null || (leading as? RowLeading.Icon)?.let { it.showsSelection || it.meaningful } == true

/** Selected state when the leading tile is a rounded-square checkbox, or null for any other leading tile. */
internal fun boxCheckboxState(shown: RowLeading): Boolean? {
    val icon = (shown as? RowLeading.Icon)?.takeIf { it.showsSelection } ?: return null
    return when (icon.imageVector) {
        Lucide.Check -> true
        Lucide.Square -> false
        else -> null
    }
}

/** The soft fill of an icon tile whose icon has a colour of its own. */
@Composable
internal fun tintWash(tint: Color): Color = tint.copy(alpha = TINT_WASH).compositeOver(tandemPalette.raised)

/** Border and background styling for a row's leading tile, using a checkbox treatment when [checkbox] is non-null. */
@Composable
internal fun Modifier.leadingTileSurface(
    shape: Shape,
    checkbox: Boolean?,
    tint: Color?,
    resolvedPainter: LogoPainter?,
    muted: Boolean,
): Modifier {
    val palette = tandemPalette
    if (checkbox != null) {
        val borderColor = if (checkbox) palette.accent.copy(alpha = 0.55f) else palette.outline.copy(alpha = 0.45f)
        val fillColor = if (checkbox) palette.accentSurface else palette.raised
        return border(1.dp, borderColor, shape).background(fillColor)
    }
    val baseFill = if (muted) palette.surface else palette.raised
    val backgroundColor = tint?.let { tintWash(it) } ?: logoTileColor(resolvedPainter, baseFill, muted)
    return tileOutline(shape).background(backgroundColor)
}
