package app.tandemforactual.ui.core.format

import androidx.compose.runtime.Composable

/** This app's version: a release (2026.12.5), a nightly (2026.12.5-nightly.412) or a local build (2026.12.5-local). */
@Composable
internal expect fun platformAppVersionName(): String
