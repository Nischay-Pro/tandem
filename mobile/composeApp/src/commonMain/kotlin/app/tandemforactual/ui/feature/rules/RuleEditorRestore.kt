@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.rules

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue

/** Closes a restored editor whose rule was deleted meanwhile, once the budget's rules have been read. */
@Composable
internal fun CloseWhenRuleGone(
    ruleId: String,
    missing: Boolean,
    rulesRead: Boolean,
    onGone: () -> Unit,
) {
    val gone = ruleId.isNotBlank() && missing && rulesRead
    LaunchedEffect(gone) {
        if (gone) onGone()
    }
}

/**
 * Once the rule is read, drops what a restored form typed if the rule changed on another device since the form was
 * opened, so the other device's edits are never written over.  */
@Composable
internal fun DropEditOfChangedRule(
    ruleId: String,
    loaded: Boolean,
    initial: RuleDraft,
    edit: MutableState<RuleEdit?>,
    onDropped: () -> Unit,
) {
    var checked by remember(ruleId) { mutableStateOf(false) }
    LaunchedEffect(loaded, ruleId) {
        if (!loaded || checked) return@LaunchedEffect
        checked = true
        val restored = edit.value
        if (restored != null && restored.base != initial) {
            edit.value = null
            onDropped()
        }
    }
}
