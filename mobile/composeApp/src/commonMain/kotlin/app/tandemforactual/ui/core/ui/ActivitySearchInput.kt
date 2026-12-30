@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.core.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.material.Icon
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.tandemforactual.ui.design.buttons.MIN_TOUCH_TARGET
import app.tandemforactual.ui.design.cards.SurfaceCard
import app.tandemforactual.ui.design.feedback.TandemLoadingIndicator
import app.tandemforactual.ui.design.templates.FocusOnOpen
import app.tandemforactual.ui.design.templates.rememberSyncedTextFieldState
import app.tandemforactual.ui.design.theme.TandemIconSize
import app.tandemforactual.ui.design.theme.TandemMotion
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.activity_search_clear
import app.tandemforactual.ui.generated.resources.activity_search_placeholder
import app.tandemforactual.ui.generated.resources.activity_search_searching
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Search
import com.composables.icons.lucide.X
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun ActivitySearchInput(
    value: String,
    onValueChange: (String) -> Unit,
    autoFocus: Boolean = false,
    focusRequestKey: Int = 0,
    placeholder: String? = null,
    busy: Boolean = false,
) {
    val palette = tandemPalette
    val searchPlaceholder = placeholder ?: stringResource(Res.string.activity_search_placeholder)
    val clearSearchLabel = stringResource(Res.string.activity_search_clear)
    val focusRequester = remember { FocusRequester() }
    val state = rememberSyncedTextFieldState(value, onValueChange)
    FocusOnOpen(focusRequester, TandemMotion.ROUTE_MILLIS.toLong(), autoFocus, focusRequestKey)
    SurfaceCard {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 54.dp).padding(horizontal = TandemSpacing.medium),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(TandemSpacing.medium),
        ) {
            SearchLeadingIcon(busy)
            SearchTextField(state, searchPlaceholder, focusRequester)
            if (state.text.isNotEmpty()) SearchClearButton(clearSearchLabel) { onValueChange("") }
        }
    }
}

/** The search symbol, or while [busy] a spinner in its place, which takes no room from the results. */
@Composable
private fun SearchLeadingIcon(busy: Boolean) {
    val modifier = Modifier.size(TandemIconSize.medium)
    if (busy) {
        val searching = stringResource(Res.string.activity_search_searching)
        TandemLoadingIndicator(modifier.semantics { contentDescription = searching }, tandemPalette.accent, 2.dp)
    } else {
        Icon(Lucide.Search, contentDescription = null, modifier = modifier, tint = tandemPalette.muted)
    }
}

@Composable
private fun RowScope.SearchTextField(
    state: TextFieldState,
    placeholder: String,
    focusRequester: FocusRequester,
) {
    val palette = tandemPalette
    BasicTextField(
        state = state,
        modifier =
            Modifier
                .weight(1f)
                .heightIn(min = 48.dp)
                .focusRequester(focusRequester)
                .semantics { contentDescription = placeholder },
        lineLimits = TextFieldLineLimits.SingleLine,
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.None, autoCorrectEnabled = false),
        textStyle =
            TextStyle(
                color = palette.text,
                fontSize = TandemTypography.body,
                lineHeight = TandemTypography.bodyLineHeight,
                textAlign = TextAlign.Start,
            ),
        cursorBrush = SolidColor(palette.accent),
        decorator = { innerTextField ->
            Box(
                Modifier.fillMaxWidth().heightIn(min = 48.dp),
                contentAlignment = Alignment.CenterStart,
            ) {
                if (state.text.isEmpty()) {
                    Text(
                        placeholder,
                        color = palette.muted,
                        fontSize = TandemTypography.body,
                        lineHeight = TandemTypography.bodyLineHeight,
                    )
                }
                innerTextField()
            }
        },
    )
}

@Composable
private fun SearchClearButton(
    label: String,
    onClick: () -> Unit,
) {
    Box(
        Modifier
            .size(MIN_TOUCH_TARGET)
            .clip(CircleShape)
            .semantics { contentDescription = label }
            .clickable(role = Role.Button, onClickLabel = label, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(Lucide.X, contentDescription = null, modifier = Modifier.size(TandemIconSize.medium), tint = tandemPalette.muted)
    }
}
