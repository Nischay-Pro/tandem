@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.core.platform

import androidx.compose.runtime.Composable

/** Keeps the system keyboard from taking the whole window in landscape, so the page stays visible beside it. */
@Composable
internal expect fun WithoutExtractedKeyboard(content: @Composable () -> Unit)
