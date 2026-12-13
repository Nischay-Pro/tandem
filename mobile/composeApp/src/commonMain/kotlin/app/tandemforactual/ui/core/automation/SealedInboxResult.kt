package app.tandemforactual.ui.core.automation

import app.tandemforactual.ui.core.format.UiText
import app.tandemforactual.ui.core.format.pluralUiText
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.automation_sealed_add_failed
import app.tandemforactual.ui.generated.resources.automation_sealed_unreadable

/** What opening a budget's inbox did; [failures] are the reasons entries couldn't be added. */
data class SealedInboxResult(
    val added: Int,
    val failures: List<AutomationException>,
    val unreadable: Int,
) {
    /** One line for the person who just unlocked, or null when everything went in. */
    internal val message: UiText?
        get() =
            when {
                failures.isNotEmpty() -> {
                    pluralUiText(Res.plurals.automation_sealed_add_failed, failures.size, failures.size, failures.first().text)
                }

                unreadable > 0 -> {
                    pluralUiText(Res.plurals.automation_sealed_unreadable, unreadable, unreadable)
                }

                else -> {
                    null
                }
            }
}
