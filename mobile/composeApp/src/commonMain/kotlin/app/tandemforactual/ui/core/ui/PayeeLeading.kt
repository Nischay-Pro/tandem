package app.tandemforactual.ui.core.ui

import androidx.compose.ui.graphics.vector.ImageVector
import app.tandemforactual.ui.design.rows.RowLeading
import org.jetbrains.compose.resources.DrawableResource

/** A payee's merchant logo when one matches, otherwise the first letter of [name], as the Activity list shows payees. */
internal fun payeeLeading(
    name: String,
    merchantIcon: DrawableResource?,
    fallback: ImageVector? = null,
): RowLeading =
    merchantIcon?.let { RowLeading.Merchant(it, fallback) }
        ?: RowLeading.Letter(
            name
                .trim()
                .firstOrNull()
                ?.uppercaseChar()
                ?.toString() ?: "?",
        )
