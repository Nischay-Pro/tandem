package app.tandemforactual.ui.core.platform

import androidx.compose.runtime.Composable

/** Hands a file to the system share sheet so it can be saved or sent anywhere. */
@Composable
internal expect fun rememberFileSharer(): (name: String, mimeType: String, contents: ByteArray) -> Unit

/** Like [rememberFileSharer], but returns once the share sheet is asked for and throws if the file can't be written. */
@Composable
internal expect fun rememberFileHandOff(): suspend (name: String, mimeType: String, contents: ByteArray) -> Unit

/** Hands text to the system share sheet, such as to keep it in a password manager. */
@Composable
internal expect fun rememberTextSharer(): (text: String) -> Unit
