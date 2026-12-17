@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.design.rows

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.material.LocalTextStyle
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import app.tandemforactual.ui.design.buttons.MIN_TOUCH_TARGET
import app.tandemforactual.ui.design.inputs.NoteTagChip
import app.tandemforactual.ui.design.inputs.noteTagChipSize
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
    showTags: Boolean = false,
): AnnotatedString =
    buildAnnotatedString {
        val styles = TextLinkStyles(SpanStyle(color = linkColor, textDecoration = TextDecoration.Underline))
        var next = 0
        noteLinks(note).forEach { link ->
            appendNoteText(note.substring(next, link.range.first), showTags)
            val start = length
            append(note.substring(link.range))
            addLink(LinkAnnotation.Url(link.url, styles) { runCatching { uriHandler.openUri(link.url) } }, start, length)
            next = link.range.last + 1
        }
        appendNoteText(note.substring(next), showTags)
    }

private fun AnnotatedString.Builder.appendNoteText(
    text: String,
    showTags: Boolean,
) {
    if (!showTags) {
        append(text)
        return
    }
    notePieces(text).forEach { piece ->
        when (piece) {
            is NotePiece.Plain -> append(piece.text)
            is NotePiece.Tag -> appendInlineContent(noteTagContentId(piece.name), "#${piece.name}")
        }
    }
}

/** A chip for each tag [note] shows, sized to its label so it sits in the line like a word. */
@Composable
private fun rememberNoteTagChips(
    note: String,
    tags: Map<String, NoteTagLook>?,
): Map<String, InlineTextContent> {
    if (tags == null) return emptyMap()
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val style = LocalTextStyle.current.merge(TextStyle(fontSize = TandemTypography.compactBody, fontWeight = FontWeight.Medium))
    return remember(note, tags, measurer, density, style) {
        val names = notePieces(note).filterIsInstance<NotePiece.Tag>().map { it.name }.toSet()
        names.associate { name ->
            val size = with(density) { noteTagChipSize(measurer.measure("#$name", style, maxLines = 1, softWrap = false).size) }
            val placeholder =
                with(density) { Placeholder(size.width.toSp(), size.height.toSp(), PlaceholderVerticalAlign.TextCenter) }
            noteTagContentId(name) to
                InlineTextContent(placeholder) { NoteTagChip(name, tags[name]?.color, tags[name]?.hidden == true, style) }
        }
    }
}

/**
 * A note with tappable web addresses; past [COLLAPSED_LINES] it folds behind "Show more". Given [tags], each `#tag`
 * shows as a chip in the saved tag's colour, the way Actual shows tags in notes.
 */
@Composable
internal fun NoteText(
    note: String,
    modifier: Modifier = Modifier,
    tags: Map<String, NoteTagLook>? = null,
) {
    val uriHandler = LocalUriHandler.current
    val linkColor = tandemPalette.accent
    val showTags = tags != null
    val text = remember(note, linkColor, uriHandler, showTags) { linkedNote(note, linkColor, uriHandler, showTags) }
    val chips = rememberNoteTagChips(note, tags)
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
            inlineContent = chips,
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
