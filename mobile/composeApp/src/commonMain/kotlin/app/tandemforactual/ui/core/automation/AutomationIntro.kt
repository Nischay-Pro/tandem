package app.tandemforactual.ui.core.automation

import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.automation_intro
import app.tandemforactual.ui.generated.resources.automation_intro_assistants
import app.tandemforactual.ui.generated.resources.automation_intro_shortcuts
import org.jetbrains.compose.resources.StringResource

/** Names the callers this device has: Shortcuts and Siri on iOS, Tasker on Android, and assistants from Android 16. */
internal fun automationIntro(): StringResource =
    when {
        automationViaShortcuts -> Res.string.automation_intro_shortcuts
        automationViaAssistants -> Res.string.automation_intro_assistants
        else -> Res.string.automation_intro
    }
