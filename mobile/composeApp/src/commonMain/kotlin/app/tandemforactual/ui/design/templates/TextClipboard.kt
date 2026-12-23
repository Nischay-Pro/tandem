package app.tandemforactual.ui.design.templates

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString

/** Reads and writes plain text on the system clipboard; the one place that touches the platform clipboard API. */
internal class TextClipboard(
    val read: () -> String?,
    val write: (String) -> Unit,
)

@Suppress("DEPRECATION")
@Composable
internal fun rememberTextClipboard(): TextClipboard {
    val clipboard = LocalClipboardManager.current
    return TextClipboard({ clipboard.getText()?.text }, { clipboard.setText(AnnotatedString(it)) })
}
