@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.design.rows

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import app.tandemforactual.ui.design.buttons.MIN_TOUCH_TARGET
import app.tandemforactual.ui.design.theme.TandemMotion
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemMotionSpec
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.design.theme.tandemReduceMotion
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.note_show_less
import app.tandemforactual.ui.generated.resources.note_show_more
import org.jetbrains.compose.resources.stringResource

internal data class NoteLink(
    val range: IntRange,
    val url: String,
)

private val noteUrl = Regex("""(?i)\b(?:https?://|www\.)[^\s<>"]+""")

/** Web addresses in [text], without trailing punctuation or an unmatched closing bracket; `www.` links open over https. */
internal fun noteLinks(text: String): List<NoteLink> =
    noteUrl
        .findAll(text)
        .mapNotNull { match ->
            var raw = match.value
            while (raw.isNotEmpty() && (raw.last() in ".,;:!?'*_" || unmatchedClose(raw))) raw = raw.dropLast(1)
            val prefix = if (raw.startsWith("www.", ignoreCase = true)) "www." else raw.substringBefore("://") + "://"
            if (raw.length <= prefix.length) return@mapNotNull null
            val url = if (prefix == "www.") "https://$raw" else raw
            NoteLink(match.range.first until match.range.first + raw.length, url)
        }.toList()

private fun unmatchedClose(text: String): Boolean {
    val pairs = mapOf(')' to '(', ']' to '[', '}' to '{')
    val open = pairs[text.last()] ?: return false
    return text.count { it == text.last() } > text.count { it == open }
}

internal fun linkedNote(
    note: String,
    linkColor: Color,
    uriHandler: UriHandler,
): AnnotatedString =
    buildAnnotatedString {
        append(note)
        val styles = TextLinkStyles(SpanStyle(color = linkColor, textDecoration = TextDecoration.Underline))
        noteLinks(note).forEach { link ->
            addLink(
                LinkAnnotation.Url(link.url, styles) { runCatching { uriHandler.openUri(link.url) } },
                link.range.first,
                link.range.last + 1,
            )
        }
    }

/** A note with tappable web addresses; past [COLLAPSED_LINES] it folds behind "Show more". */
@Composable
internal fun NoteText(
    note: String,
    modifier: Modifier = Modifier,
) {
    val uriHandler = LocalUriHandler.current
    val linkColor = tandemPalette.accent
    val text = remember(note, linkColor, uriHandler) { linkedNote(note, linkColor, uriHandler) }
    var expanded by rememberSaveable(note) { mutableStateOf(false) }
    var overflows by remember(note) { mutableStateOf(false) }
    Column(modifier.animateContentSize(tandemMotionSpec(tandemReduceMotion, TandemMotion.CONTENT_SIZE_MILLIS))) {
        Text(
            text,
            modifier = Modifier.shortenedOnPurpose(),
            color = tandemPalette.text,
            fontSize = TandemTypography.body,
            lineHeight = TandemTypography.bodyLineHeight,
            maxLines = if (expanded) Int.MAX_VALUE else COLLAPSED_LINES,
            overflow = TextOverflow.Ellipsis,
            onTextLayout = { if (!expanded) overflows = it.hasVisualOverflow },
        )
        if (overflows) {
            Text(
                stringResource(if (expanded) Res.string.note_show_less else Res.string.note_show_more),
                color = tandemPalette.accent,
                fontSize = TandemTypography.caption,
                fontWeight = FontWeight.SemiBold,
                modifier =
                    Modifier
                        .defaultMinSize(minWidth = MIN_TOUCH_TARGET, minHeight = MIN_TOUCH_TARGET)
                        .clickable(role = Role.Button) { expanded = !expanded }
                        .padding(top = TandemSpacing.small, bottom = TandemSpacing.extraSmall),
            )
        }
    }
}

private const val COLLAPSED_LINES = 3
