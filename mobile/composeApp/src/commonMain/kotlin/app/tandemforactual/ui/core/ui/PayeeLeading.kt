package app.tandemforactual.ui.core.ui

import androidx.compose.ui.graphics.vector.ImageVector
import app.tandemforactual.ui.design.rows.RowLeading
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Receipt
import org.jetbrains.compose.resources.DrawableResource

/** A payee's merchant logo when one matches, otherwise the first letter of [name], as the Activity list shows payees. */
internal fun payeeLeading(
    name: String,
    merchantIcon: DrawableResource?,
    fallback: ImageVector? = null,
    maskNames: Boolean = false,
): RowLeading =
    if (maskNames) {
        RowLeading.Icon(fallback ?: Lucide.Receipt)
    } else {
        unmaskedPayeeLeading(name, merchantIcon, fallback)
    }

private fun unmaskedPayeeLeading(
    name: String,
    merchantIcon: DrawableResource?,
    fallback: ImageVector?,
): RowLeading =
    merchantIcon?.let { RowLeading.Merchant(it, fallback) }
        ?: RowLeading.Letter(
            name
                .trim()
                .firstOrNull()
                ?.uppercaseChar()
                ?.toString() ?: "?",
        )
