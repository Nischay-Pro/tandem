package app.tandemforactual.ui.core.platform

import androidx.compose.runtime.Composable

/** Whether a screen reader is running now, following it as it's switched on or off. */
@Composable
internal expect fun screenReaderRunning(): Boolean
