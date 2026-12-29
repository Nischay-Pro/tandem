package app.tandemforactual.ui.core.format

/**
 * The two-letter country of the phone's own locale, or null when it names none. This is a language setting, not where
 * the phone is.
 */
internal expect fun platformDeviceRegion(): String?
