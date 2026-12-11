package app.tandemforactual.ui.core.platform

import androidx.compose.runtime.Composable

/** Copies a secret, such as a recovery key, marked so the system hides its preview and keeps it out of clipboard history. */
@Composable
internal expect fun rememberSecretCopier(): (secret: String) -> Unit
