package app.tandemforactual.ui.core.automation

import androidx.compose.runtime.staticCompositionLocalOf

/** An app on this device whose payment notifications can be read. */
data class NotificationSourceApp(
    val packageName: String,
    val label: String,
)

/** The system's notification access for payment capture, on platforms that have it. */
interface NotificationAccess {
    fun granted(): Boolean

    /** Opens the system screen where the person allows or removes Tandem's notification access. */
    fun openSettings()

    /** The apps the person can pick from, sorted by name. */
    fun apps(): List<NotificationSourceApp>

    /** Starts or stops listening after capture is turned on or off. */
    fun update(enabled: Boolean)
}

val LocalNotificationAccess = staticCompositionLocalOf<NotificationAccess?> { null }
