package app.tandemforactual.ui.core.ui

import androidx.compose.ui.graphics.vector.ImageVector
import app.tandemforactual.data.actual.containsText
import app.tandemforactual.data.actual.normalisedText
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.StringResource

/** A symbol someone can pick, by the [key] it's saved under. */
internal data class IconChoice(
    val key: String,
    val label: String,
    val icon: ImageVector? = null,
    val image: DrawableResource? = null,
    val searchTerms: List<String> = emptyList(),
    val labelRes: StringResource? = null,
)

/** The choices whose label or key holds [query], ignoring case and accents; all of them while it's blank. */
internal fun filterIconChoices(
    choices: List<IconChoice>,
    query: String,
): List<IconChoice> {
    val needle = normalisedText(query.trim())
    if (needle.isEmpty()) return choices
    return choices.filter { choice ->
        choice.label.containsText(needle) ||
            choice.key.containsText(needle) ||
            choice.searchTerms.any { it.containsText(needle) }
    }
}
