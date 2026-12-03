package app.tandemforactual.ui.core.format

import androidx.compose.runtime.Composable
import org.jetbrains.compose.resources.PluralStringResource
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getPluralString
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** Text chosen outside Compose and read in the device language where it is shown. */
internal sealed interface UiText {
    data class Resource(
        val resource: StringResource,
        val args: List<Any> = emptyList(),
    ) : UiText

    data class Plural(
        val resource: PluralStringResource,
        val quantity: Int,
        val args: List<Any> = emptyList(),
    ) : UiText

    /** Text that is already final, such as a server's own message or a name. */
    data class Plain(
        val text: String,
    ) : UiText
}

internal fun uiText(
    resource: StringResource,
    vararg args: Any,
): UiText = UiText.Resource(resource, args.toList())

internal fun pluralUiText(
    resource: PluralStringResource,
    quantity: Int,
    vararg args: Any,
): UiText = UiText.Plural(resource, quantity, args.toList())

internal fun String.asUiText(): UiText = UiText.Plain(this)

@Composable
internal fun UiText.resolve(): String =
    when (this) {
        is UiText.Plain -> {
            text
        }

        is UiText.Resource -> {
            val resolved = args.map { if (it is UiText) it.resolve() else it }
            stringResource(resource, *resolved.toTypedArray())
        }

        is UiText.Plural -> {
            val resolved = args.map { if (it is UiText) it.resolve() else it }
            pluralStringResource(resource, quantity, *resolved.toTypedArray())
        }
    }

internal suspend fun UiText.load(): String =
    when (this) {
        is UiText.Plain -> {
            text
        }

        is UiText.Resource -> {
            val resolved = args.map { if (it is UiText) it.load() else it }
            getString(resource, *resolved.toTypedArray())
        }

        is UiText.Plural -> {
            val resolved = args.map { if (it is UiText) it.load() else it }
            getPluralString(resource, quantity, *resolved.toTypedArray())
        }
    }
