package app.tandemforactual.ui.core.platform

/** Whether this platform can show a count on the app icon itself. */
internal expect val appIconBadgeSupported: Boolean

/** The preference that turns on the app icon's count of transactions needing attention. */
internal const val APP_ICON_BADGE_PREFERENCE = "appIconBadge"
