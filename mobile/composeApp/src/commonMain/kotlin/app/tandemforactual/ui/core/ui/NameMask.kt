package app.tandemforactual.ui.core.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.compositionLocalOf
import app.tandemforactual.ui.core.MASKED_NAME

/** Whether account, category and payee names are masked for screen sharing, along with the amounts. */
internal val LocalMaskNames = compositionLocalOf { false }

/** [name] as lists show it: masked while names are hidden. */
@Composable
@ReadOnlyComposable
internal fun maskedName(name: String): String = if (LocalMaskNames.current) MASKED_NAME else name
