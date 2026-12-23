@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.automation

import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import app.tandemforactual.ui.core.ACCENT_KEY
import app.tandemforactual.ui.core.HIGH_CONTRAST_KEY
import app.tandemforactual.ui.core.REDUCE_MOTION_OVERRIDE_KEY
import app.tandemforactual.ui.core.THEME_KEY
import app.tandemforactual.ui.design.buttons.TandemActionButton
import app.tandemforactual.ui.design.buttons.TandemActionButtonTone
import app.tandemforactual.ui.design.buttons.TandemModalHeader
import app.tandemforactual.ui.design.feedback.InlineMessage
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.design.inputs.WrappingFilterPills
import app.tandemforactual.ui.design.templates.TextFieldCard
import app.tandemforactual.ui.design.templates.TextFieldOptions
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemSystemBars
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.ThemeMode
import app.tandemforactual.ui.design.theme.isDarkTheme
import app.tandemforactual.ui.design.theme.tandemPalette

/** One setting an automation action takes: typed text or an automation app's variable, with names to pick from. */
data class AutomationSetupField(
    val key: String,
    val label: String,
    val hint: String,
    val choices: List<String> = emptyList(),
)

data class AutomationSetupContent(
    val title: String,
    val intro: String,
    val fields: List<AutomationSetupField>,
    val initial: Map<String, String>,
    val notice: String? = null,
)

private const val MAX_CHOICES = 12

/** Matches first, but never fewer chips, so the row under a field keeps its place while the person types. */
internal fun choicesFor(
    choices: List<String>,
    value: String,
): List<String> {
    val text = value.trim()
    return choices
        .distinct()
        .sortedByDescending { it == value || it.contains(text, ignoreCase = true) }
        .take(MAX_CHOICES)
}

/** An automation action's settings page in the app's own theme. */
@Composable
fun AutomationSetupScreen(
    preferences: Map<String, String>,
    content: AutomationSetupContent,
    onClose: () -> Unit,
    onSave: (Map<String, String>) -> Unit,
) {
    val mode = ThemeMode.entries.firstOrNull { it.name == preferences[THEME_KEY] } ?: ThemeMode.SYSTEM
    TandemTheme(
        mode,
        AccentChoice.entries.firstOrNull { it.name == preferences[ACCENT_KEY] } ?: AccentChoice.ACTUAL_PURPLE,
        reduceMotion = preferences[REDUCE_MOTION_OVERRIDE_KEY]?.toBooleanStrictOrNull() == true,
        animateThemeChanges = false,
        highContrast = preferences[HIGH_CONTRAST_KEY]?.toBooleanStrictOrNull() == true,
    ) {
        TandemSystemBars(isDarkTheme(mode, isSystemInDarkTheme()))
        AutomationSetupPage(content, onClose, onSave)
    }
}

@Composable
private fun AutomationSetupPage(
    content: AutomationSetupContent,
    onClose: () -> Unit,
    onSave: (Map<String, String>) -> Unit,
) {
    val palette = tandemPalette
    val values = remember(content) { mutableStateMapOf<String, String>().apply { putAll(content.initial) } }
    Column(
        Modifier
            .fillMaxSize()
            .background(palette.background)
            .safeDrawingPadding()
            .imePadding()
            .padding(horizontal = TandemSpacing.screen, vertical = TandemSpacing.large),
        verticalArrangement = Arrangement.spacedBy(TandemSpacing.medium),
    ) {
        TandemModalHeader(content.title, onClose = onClose)
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(TandemSpacing.medium),
        ) {
            InlineMessage(content.intro, InlineMessageKind.INFO)
            content.notice?.let { Text(it, color = palette.warning, fontSize = TandemTypography.body) }
            content.fields.forEach { field ->
                val value = values[field.key].orEmpty()
                Column(verticalArrangement = Arrangement.spacedBy(TandemSpacing.small)) {
                    TextFieldCard(field.label, value, { values[field.key] = it }, TextFieldOptions(placeholder = field.hint))
                    if (field.choices.isNotEmpty()) {
                        WrappingFilterPills(choicesFor(field.choices, value).map { it to it }, value, { values[field.key] = it })
                    }
                }
            }
        }
        TandemActionButton("Save", TandemActionButtonTone.PRIMARY, Modifier.fillMaxWidth()) {
            onSave(content.fields.associate { it.key to values[it.key].orEmpty().trim() })
        }
    }
}
