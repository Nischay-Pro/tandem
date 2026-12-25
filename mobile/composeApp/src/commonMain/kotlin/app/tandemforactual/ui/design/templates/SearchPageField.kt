@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.design.templates

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import app.tandemforactual.ui.design.buttons.TandemBackButton
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.keyboardCrampsPage

/**
 * The search field of a full page. With the keyboard up in a low window the page's title bar goes away and the field takes its
 * place, with the back arrow beside it, so the results sit directly under the field.
 */
@Composable
internal fun SearchPageField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    options: TextFieldOptions,
) {
    val host = LocalSearchPageHost.current
    val cramped = keyboardCrampsPage()
    DisposableEffect(host, cramped) {
        if (cramped) host?.hidesHeader?.value = true
        onDispose { host?.hidesHeader?.value = false }
    }
    val field: @Composable RowScope.() -> Unit = {
        Box(Modifier.weight(1f)) { TextFieldCard(label, value, onValueChange, options.copy(searchField = true)) }
    }
    val back = host?.onBack
    if (cramped && back != null) {
        Row(horizontalArrangement = Arrangement.spacedBy(TandemSpacing.small), verticalAlignment = Alignment.CenterVertically) {
            TandemBackButton(onClick = back)
            field()
        }
    } else {
        TextFieldCard(label, value, onValueChange, options.copy(searchField = true))
    }
}
