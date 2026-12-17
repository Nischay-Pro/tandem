package app.tandemforactual.ui.design.rows

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.vector.ImageVector
import app.tandemforactual.ui.core.format.flagEmoji
import app.tandemforactual.ui.design.templates.financeIcon
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Receipt
import com.composables.icons.lucide.Store
import com.composables.icons.lucide.WalletCards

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
        is RowLeading.Merchant -> leading.fallback ?: Lucide.Store
        is RowLeading.Payee -> payeeVector(leading)
        is RowLeading.Account -> chosen ?: leading.fallback ?: Lucide.WalletCards
        is RowLeading.Category -> financeIcon(leading.name) ?: Lucide.Receipt
    }

private fun payeeVector(leading: RowLeading.Payee): ImageVector = leading.fallback ?: financeIcon(leading.name.orEmpty()) ?: Lucide.Store

/** Whether the row's icon carries meaning, so it stays even at the font sizes that hide decorative icons. */
internal fun ListRowOptions.keepsLeading(leading: RowLeading): Boolean =
    badge != null || leadingRing != null || (leading as? RowLeading.Icon)?.showsSelection == true
