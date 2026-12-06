package app.tandemforactual.ui.design.rows

import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsPropertyKey
import androidx.compose.ui.semantics.semantics

internal val ShortenedOnPurpose = SemanticsPropertyKey<Boolean>("ShortenedOnPurpose")

/** Only [NoteText] and [MiddleEllipsisText] shorten text, and they say so; everything else shows its text in full. */
internal fun Modifier.shortenedOnPurpose(): Modifier = semantics { this[ShortenedOnPurpose] = true }
