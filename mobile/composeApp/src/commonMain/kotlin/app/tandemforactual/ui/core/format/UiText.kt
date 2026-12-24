package app.tandemforactual.ui.core.format

import androidx.compose.runtime.Composable
import androidx.compose.runtime.saveable.Saver
import app.tandemforactual.ui.core.MASKED_NAME
import app.tandemforactual.ui.core.ui.maskedName
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.allPluralStringResources
import app.tandemforactual.ui.generated.resources.allStringResources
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

    /** A payee, category, account or schedule name inside a message: masked where shown while names are hidden. */
    data class Named(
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

internal fun named(name: String): UiText = UiText.Named(name)

@Composable
internal fun UiText.resolve(): String =
    when (this) {
        is UiText.Plain -> {
            text
        }

        is UiText.Named -> {
            maskedName(text)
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

/**
 * The text in the device language. [maskNames] has no default, so every caller decides whether a [UiText.Named] shows.
 */
internal suspend fun UiText.load(maskNames: Boolean): String =
    when (this) {
        is UiText.Plain -> {
            text
        }

        is UiText.Named -> {
            if (maskNames) MASKED_NAME else text
        }

        is UiText.Resource -> {
            val resolved = args.map { if (it is UiText) it.load(maskNames) else it }
            getString(resource, *resolved.toTypedArray())
        }

        is UiText.Plural -> {
            val resolved = args.map { if (it is UiText) it.load(maskNames) else it }
            getPluralString(resource, quantity, *resolved.toTypedArray())
        }
    }

/** Keeps a [UiText] across recreation by its resource names, dropping text whose resource no longer exists. */
internal val UiTextSaver: Saver<UiText?, Any> =
    Saver(
        save = { it?.toSaveable() },
        restore = { restoreUiText(it) },
    )

private fun UiText.toSaveable(): List<Any> =
    when (this) {
        is UiText.Plain -> listOf(PLAIN, text)
        is UiText.Named -> listOf(NAMED, text)
        is UiText.Resource -> listOf(RESOURCE, resource.key, args.map(::saveableArg))
        is UiText.Plural -> listOf(PLURAL, resource.key, args.map(::saveableArg), quantity)
    }

private fun saveableArg(arg: Any): Any =
    when (arg) {
        is UiText -> arg.toSaveable()
        is String, is Number, is Boolean -> arg
        else -> arg.toString()
    }

private fun restoreUiText(saved: Any?): UiText? {
    val parts = saved as? List<*> ?: return null
    val name = parts.getOrNull(1) as? String ?: return null
    val args = (parts.getOrNull(2) as? List<*>)?.map { restoreArg(it) ?: return null }.orEmpty()
    return when (parts.first()) {
        PLAIN -> name.asUiText()
        NAMED -> named(name)
        RESOURCE -> Res.allStringResources[name]?.let { UiText.Resource(it, args) }
        PLURAL -> Res.allPluralStringResources[name]?.let { UiText.Plural(it, parts.getOrNull(PLURAL_QUANTITY_INDEX) as? Int ?: 0, args) }
        else -> null
    }
}

private fun restoreArg(arg: Any?): Any? = if (arg is List<*>) restoreUiText(arg) else arg

private const val PLAIN = "plain"
private const val NAMED = "named"
private const val RESOURCE = "string"
private const val PLURAL = "plural"
private const val PLURAL_QUANTITY_INDEX = 3
