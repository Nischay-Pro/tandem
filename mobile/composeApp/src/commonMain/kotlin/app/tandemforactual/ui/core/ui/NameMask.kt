package app.tandemforactual.ui.core.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.compositionLocalOf
import app.tandemforactual.ui.core.MASKED_NAME
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.design.rows.RowLeading
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Receipt
import com.composables.icons.lucide.Wallet

/** Whether account, category and payee names are masked for screen sharing, along with the amounts. */
internal val LocalMaskNames = compositionLocalOf { false }

/** [name] as lists show it: masked while names are hidden. */
@Composable
@ReadOnlyComposable
internal fun maskedName(name: String): String = if (LocalMaskNames.current) MASKED_NAME else name

/** [name] masked while names are hidden, or [fallback] as it is when there's no name. */
@Composable
@ReadOnlyComposable
internal fun maskedNameOr(
    name: String?,
    fallback: String,
): String = if (name.isNullOrBlank()) fallback else maskedName(name)

/** A payee or account's logo and first letter give the name away, so [maskNames] swaps them for a plain symbol. */
internal fun RowLeading.hidingNames(maskNames: Boolean): RowLeading =
    when {
        !maskNames -> this
        this is RowLeading.Payee -> RowLeading.Icon(fallback ?: Lucide.Receipt)
        this is RowLeading.Account -> RowLeading.Icon(fallback ?: Lucide.Wallet)
        else -> this
    }

internal fun String.maskedWhen(masked: Boolean): String = if (masked) MASKED_NAME else this

/** Whether account, category and payee names are hidden: both Hide budget amounts and Hide names too are on. */
internal val AppState.namesHidden: Boolean get() = privacyModeEnabled && privacyMaskNames
