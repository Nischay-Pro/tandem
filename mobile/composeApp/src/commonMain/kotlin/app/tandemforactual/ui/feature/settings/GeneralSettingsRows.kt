@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.settings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import app.tandemforactual.ui.core.format.APP_LANGUAGES
import app.tandemforactual.ui.core.format.AppLanguageController
import app.tandemforactual.ui.core.format.LanguagePickerSheet
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.planning.yearReviewCanChange
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.design.rows.DividerLine
import app.tandemforactual.ui.design.rows.ListRow
import app.tandemforactual.ui.design.rows.ListRowOptions
import app.tandemforactual.ui.design.rows.RowLeading
import app.tandemforactual.ui.design.sheets.DestructiveConfirmationDialog
import app.tandemforactual.ui.design.templates.ToggleRow
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.menu_year_review_hint
import app.tandemforactual.ui.generated.resources.route_year_review
import app.tandemforactual.ui.generated.resources.settings_balance_after_save
import app.tandemforactual.ui.generated.resources.settings_balance_after_save_detail
import app.tandemforactual.ui.generated.resources.settings_keep_category_over_rules
import app.tandemforactual.ui.generated.resources.settings_keep_category_over_rules_detail
import app.tandemforactual.ui.generated.resources.settings_language
import app.tandemforactual.ui.generated.resources.settings_language_device
import app.tandemforactual.ui.generated.resources.settings_reset_personalization
import app.tandemforactual.ui.generated.resources.settings_reset_personalization_confirm
import app.tandemforactual.ui.generated.resources.settings_reset_personalization_confirm_message
import app.tandemforactual.ui.generated.resources.settings_reset_personalization_confirm_title
import app.tandemforactual.ui.generated.resources.settings_reset_personalization_detail
import app.tandemforactual.ui.generated.resources.settings_reset_personalization_dismiss
import com.composables.icons.lucide.Gift
import com.composables.icons.lucide.Languages
import com.composables.icons.lucide.ListChecks
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.RotateCcw
import com.composables.icons.lucide.WalletCards
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun LanguageRow(language: AppLanguageController) {
    var choosingLanguage by remember { mutableStateOf(false) }
    DividerLine()
    ListRow(
        stringResource(Res.string.settings_language),
        APP_LANGUAGES.firstOrNull { it.tag == language.current }?.nativeName
            ?: stringResource(Res.string.settings_language_device),
        leading = RowLeading.Icon(Lucide.Languages),
        onClick = { choosingLanguage = true },
    )
    LanguagePickerSheet(choosingLanguage, language) { choosingLanguage = false }
}

/** Appearance, language, notifications and how Home and the app are laid out. */
@Composable
internal fun EntryToggles(state: AppState) {
    DividerLine()
    ToggleRow(
        stringResource(Res.string.settings_balance_after_save),
        stringResource(Res.string.settings_balance_after_save_detail),
        state.balanceAfterSaveEnabled,
        leadingIcon = Lucide.WalletCards,
    ) { state.balanceAfterSaveEnabled = it }
    DividerLine()
    ToggleRow(
        stringResource(Res.string.settings_keep_category_over_rules),
        stringResource(Res.string.settings_keep_category_over_rules_detail),
        state.keepCategoryOverRules,
        leadingIcon = Lucide.ListChecks,
    ) { state.keepCategoryOverRules = it }
}

@Composable
internal fun YearReviewToggle(
    state: AppState,
    mobileSession: TandemMobileSession,
) {
    val budgetId = state.selectedBudgetId
    if (budgetId.isBlank()) return
    val scope = rememberCoroutineScope()
    DividerLine()
    ToggleRow(
        stringResource(Res.string.route_year_review),
        stringResource(Res.string.menu_year_review_hint),
        !mobileSession.planning.yearReviewOff(budgetId),
        enabled = yearReviewCanChange(state),
        leadingIcon = Lucide.Gift,
    ) { on -> scope.launch { mobileSession.planning.setYearReviewOff(budgetId, !on) } }
}

@Composable
internal fun ResetPersonalizationRow(state: AppState) {
    var confirming by remember { mutableStateOf(false) }
    ListRow(
        stringResource(Res.string.settings_reset_personalization),
        stringResource(Res.string.settings_reset_personalization_detail),
        leading = RowLeading.Icon(Lucide.RotateCcw),
        options = ListRowOptions(showChevron = false),
        onClick = { confirming = true },
    )
    if (confirming) {
        DestructiveConfirmationDialog(
            title = stringResource(Res.string.settings_reset_personalization_confirm_title),
            message = stringResource(Res.string.settings_reset_personalization_confirm_message),
            confirmLabel = stringResource(Res.string.settings_reset_personalization_confirm),
            dismissLabel = stringResource(Res.string.settings_reset_personalization_dismiss),
            onDismissRequest = { confirming = false },
        ) {
            confirming = false
            state.resetExperience()
        }
    }
}
