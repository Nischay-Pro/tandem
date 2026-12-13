@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.core.format

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material.Icon
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ProvidedValue
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.tandemforactual.ui.core.ENGLISH_LANGUAGE_CODE
import app.tandemforactual.ui.core.PERCENT
import app.tandemforactual.ui.design.buttons.TandemIconButton
import app.tandemforactual.ui.design.feedback.Badge
import app.tandemforactual.ui.design.sheets.SheetCard
import app.tandemforactual.ui.design.sheets.TandemTaskSheet
import app.tandemforactual.ui.design.templates.ChoiceRow
import app.tandemforactual.ui.design.theme.TandemIconSize
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemAlloFamily
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.language_change
import app.tandemforactual.ui.generated.resources.language_close
import app.tandemforactual.ui.generated.resources.language_device_detail
import app.tandemforactual.ui.generated.resources.language_name_cs
import app.tandemforactual.ui.generated.resources.language_name_da
import app.tandemforactual.ui.generated.resources.language_name_de
import app.tandemforactual.ui.generated.resources.language_name_en
import app.tandemforactual.ui.generated.resources.language_name_en_gb
import app.tandemforactual.ui.generated.resources.language_name_es
import app.tandemforactual.ui.generated.resources.language_name_fr
import app.tandemforactual.ui.generated.resources.language_name_fr_ca
import app.tandemforactual.ui.generated.resources.language_name_it
import app.tandemforactual.ui.generated.resources.language_name_nb
import app.tandemforactual.ui.generated.resources.language_name_nl
import app.tandemforactual.ui.generated.resources.language_name_pl
import app.tandemforactual.ui.generated.resources.language_name_pt_br
import app.tandemforactual.ui.generated.resources.language_name_sv
import app.tandemforactual.ui.generated.resources.language_name_te
import app.tandemforactual.ui.generated.resources.language_name_zh_cn
import app.tandemforactual.ui.generated.resources.language_partial
import app.tandemforactual.ui.generated.resources.settings_language
import app.tandemforactual.ui.generated.resources.settings_language_device
import com.composables.icons.lucide.Languages
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.X
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

internal data class AppLanguage(
    val tag: String,
    val nativeName: String,
    val name: StringResource,
)

/** Languages offered in the picker; a translation lives in composeResources/values-<tag>/strings.xml. */
internal val APP_LANGUAGES =
    listOf(
        AppLanguage(ENGLISH_LANGUAGE_CODE, "English", Res.string.language_name_en),
        AppLanguage("en-GB", "English (UK)", Res.string.language_name_en_gb),
        AppLanguage("cs", "Čeština", Res.string.language_name_cs),
        AppLanguage("da", "Dansk", Res.string.language_name_da),
        AppLanguage("de", "Deutsch", Res.string.language_name_de),
        AppLanguage("es", "Español", Res.string.language_name_es),
        AppLanguage("fr", "Français", Res.string.language_name_fr),
        AppLanguage("fr-CA", "Français (Canada)", Res.string.language_name_fr_ca),
        AppLanguage("it", "Italiano", Res.string.language_name_it),
        AppLanguage("nb", "Norsk bokmål", Res.string.language_name_nb),
        AppLanguage("nl", "Nederlands", Res.string.language_name_nl),
        AppLanguage("pl", "Polski", Res.string.language_name_pl),
        AppLanguage("pt-BR", "Português (Brasil)", Res.string.language_name_pt_br),
        AppLanguage("sv", "Svenska", Res.string.language_name_sv),
        AppLanguage("te", "తెలుగు", Res.string.language_name_te),
        AppLanguage("zh-CN", "简体中文", Res.string.language_name_zh_cn),
    )

/** The share of strings [tag] translates when it's only partly translated, or null when it's complete. */
internal fun partialTranslation(tag: String): Int? = TRANSLATION_COVERAGE[tag]?.takeIf { it < FULL_COVERAGE_PERCENT }

/** A saved choice that's no longer offered falls back to the device language. */
internal fun appLanguageTag(saved: String): String? = APP_LANGUAGES.firstOrNull { it.tag == saved }?.tag

internal class AppLanguageController(
    val current: String,
    val choose: (String) -> Unit,
)

internal val LocalAppLanguage = staticCompositionLocalOf<AppLanguageController?> { null }

/** Overrides the language used for resources and formatting; null follows the device. */
expect object LocalAppLocale {
    val current: String
        @Composable get

    @Composable
    infix fun provides(value: String?): ProvidedValue<*>
}

@Composable
internal fun AppLocaleEnvironment(
    languageTag: String?,
    content: @Composable () -> Unit,
) {
    CompositionLocalProvider(LocalAppLocale provides languageTag) {
        key(languageTag) { content() }
    }
}

@Composable
internal fun LanguageButton() {
    val controller = LocalAppLanguage.current ?: return
    var open by remember { mutableStateOf(false) }
    TandemIconButton(
        Lucide.Languages,
        stringResource(Res.string.settings_language),
        onClickLabel = stringResource(Res.string.language_change),
        iconSizeDp = 22,
    ) { open = true }
    LanguagePickerSheet(open, controller) { open = false }
}

@Composable
internal fun LanguagePickerSheet(
    visible: Boolean,
    controller: AppLanguageController,
    onDismiss: () -> Unit,
) {
    TandemTaskSheet(visible = visible, onDismissRequest = onDismiss, onDismissed = {}) {
        LanguagePickerContent(controller, onDismiss)
    }
}

@Composable
private fun LanguagePickerContent(
    controller: AppLanguageController,
    onDismiss: () -> Unit,
) {
    val palette = tandemPalette
    SheetCard(
        maxWidth = 460.dp,
        spacing = TandemSpacing.small,
        header = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(TandemSpacing.small)) {
                Icon(Lucide.Languages, contentDescription = null, modifier = Modifier.size(TandemIconSize.large), tint = palette.accent)
                Text(
                    stringResource(Res.string.settings_language),
                    modifier = Modifier.weight(1f),
                    color = palette.text,
                    fontSize = TandemTypography.sectionTitle,
                    fontFamily = tandemAlloFamily(),
                    fontWeight = FontWeight.Bold,
                )
                TandemIconButton(Lucide.X, stringResource(Res.string.language_close), sizeDp = 40, modalClose = true, onClick = onDismiss)
            }
        },
    ) {
        ChoiceRow(
            stringResource(Res.string.settings_language_device),
            stringResource(Res.string.language_device_detail),
            selected = controller.current.isBlank(),
        ) {
            controller.choose("")
            onDismiss()
        }
        APP_LANGUAGES.forEach { language ->
            val partial = partialTranslation(language.tag)
            ChoiceRow(
                language.nativeName,
                stringResource(language.name).takeIf { it != language.nativeName },
                selected = controller.current == language.tag,
                trailing =
                    partial?.let { share ->
                        {
                            Badge(
                                stringResource(Res.string.language_partial, platformFormatWholePercentage(share.toLong())),
                                palette.warning,
                            )
                        }
                    },
            ) {
                controller.choose(language.tag)
                onDismiss()
            }
        }
    }
}

private const val FULL_COVERAGE_PERCENT = PERCENT
