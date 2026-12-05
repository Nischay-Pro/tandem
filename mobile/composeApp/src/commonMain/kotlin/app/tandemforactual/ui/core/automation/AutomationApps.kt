package app.tandemforactual.ui.core.automation

import androidx.compose.runtime.staticCompositionLocalOf

/** An automation app holding its own key to Tandem's actions and events. */
data class AutomationApp(
    val id: String,
    val name: String,
)

/** The automation apps that hold a key; revoking one stops everything it saved from Tandem. */
interface AutomationApps {
    fun list(): List<AutomationApp>

    fun revoke(id: String)
}

val LocalAutomationApps = staticCompositionLocalOf<AutomationApps?> { null }
