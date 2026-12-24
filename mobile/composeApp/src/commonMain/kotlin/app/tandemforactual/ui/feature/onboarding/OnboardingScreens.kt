@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.onboarding

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.tandemforactual.data.database.BudgetRecordEntity
import app.tandemforactual.ui.core.format.LanguageButton
import app.tandemforactual.ui.core.format.formatMonth
import app.tandemforactual.ui.core.format.resolve
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.design.buttons.SetupPrimaryButton
import app.tandemforactual.ui.design.buttons.TandemActionButton
import app.tandemforactual.ui.design.buttons.TandemActionButtonTone
import app.tandemforactual.ui.design.buttons.TandemIconButton
import app.tandemforactual.ui.design.feedback.AnimatedReveal
import app.tandemforactual.ui.design.feedback.InlineMessage
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.design.theme.TandemLogoLoader
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.settings_section_budget
import app.tandemforactual.ui.generated.resources.setup_back
import app.tandemforactual.ui.generated.resources.setup_back_to_previous_setup_step
import app.tandemforactual.ui.generated.resources.setup_done
import app.tandemforactual.ui.generated.resources.setup_first_sync
import app.tandemforactual.ui.generated.resources.setup_opening_your_budget
import app.tandemforactual.ui.generated.resources.setup_optional
import app.tandemforactual.ui.generated.resources.setup_progress_step
import app.tandemforactual.ui.generated.resources.setup_server
import app.tandemforactual.ui.generated.resources.setup_sign_in
import app.tandemforactual.ui.generated.resources.setup_step_count
import app.tandemforactual.ui.generated.resources.setup_try_again
import com.composables.icons.lucide.ChevronLeft
import com.composables.icons.lucide.Lucide
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.stringResource

private const val LOADING_INDICATOR_DELAY_MILLIS = 300L

/** The logo while the app opens; when its settings can't be read yet, why it waits, with a way to try again. */
@Composable
internal fun StartupScreen(
    settingsError: String?,
    onRetry: () -> Unit,
) {
    val palette = tandemPalette
    var showLoadingIndicator by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay(LOADING_INDICATOR_DELAY_MILLIS)
        showLoadingIndicator = true
    }
    Column(
        modifier = Modifier.fillMaxSize().padding(TandemSpacing.extraLarge),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        TandemLogoLoader(Modifier.size(96.dp))
        AnimatedReveal(showLoadingIndicator) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Spacer(Modifier.height(24.dp))
                Text(stringResource(Res.string.setup_opening_your_budget), color = palette.muted, fontSize = TandemTypography.body)
            }
        }
        AnimatedReveal(settingsError != null) {
            Column(
                Modifier.padding(top = TandemSpacing.extraLarge),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(TandemSpacing.medium),
            ) {
                InlineMessage(settingsError.orEmpty(), InlineMessageKind.ERROR)
                TandemActionButton(
                    stringResource(Res.string.setup_try_again),
                    TandemActionButtonTone.NEUTRAL,
                    Modifier.fillMaxWidth(),
                    onClick = onRetry,
                )
            }
        }
    }
}

@Composable
internal fun SetupStepHeader(
    step: Int,
    navigation: AppNavigation,
    optional: Boolean = false,
    onBack: (() -> Unit)? = null,
    showProgress: Boolean = true,
) {
    val palette = tandemPalette
    val activeStep = step.coerceIn(1, 4)
    val stepNames =
        listOf(
            stringResource(Res.string.setup_server),
            stringResource(Res.string.setup_sign_in),
            stringResource(Res.string.settings_section_budget),
            stringResource(Res.string.setup_first_sync),
        )
    val progressDescription = stringResource(Res.string.setup_progress_step, activeStep, stepNames[activeStep - 1])
    Column(verticalArrangement = Arrangement.spacedBy(TandemSpacing.small)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TandemIconButton(
                Lucide.ChevronLeft,
                contentDescription = stringResource(Res.string.setup_back),
                onClickLabel = stringResource(Res.string.setup_back_to_previous_setup_step),
                sizeDp = 44,
                iconSizeDp = 24,
                onClick = onBack ?: navigation.back,
            )
            Spacer(Modifier.weight(1f))
            LanguageButton()
            if (showProgress) {
                SetupStepCount(optional, activeStep, stepNames.size)
            }
        }
        if (showProgress && !optional) {
            Row(
                Modifier
                    .padding(start = TandemSpacing.medium)
                    .clearAndSetSemantics {
                        contentDescription = progressDescription
                    },
                horizontalArrangement = Arrangement.spacedBy(TandemSpacing.extraSmall),
            ) {
                repeat(stepNames.size) { index ->
                    Box(
                        Modifier
                            .width(17.dp)
                            .height(3.dp)
                            .clip(CircleShape)
                            .background(if (index < activeStep) palette.accent else palette.border),
                    )
                }
            }
        }
    }
}

@Composable
private fun SetupStepCount(
    optional: Boolean,
    activeStep: Int,
    stepCount: Int,
) {
    Text(
        if (optional) {
            stringResource(Res.string.setup_optional)
        } else {
            stringResource(Res.string.setup_step_count, twoDigits(activeStep), twoDigits(stepCount))
        },
        color = tandemPalette.muted,
        fontSize = TandemTypography.label,
        fontWeight = FontWeight.Medium,
    )
}

@Composable
internal fun SignInTransportWarning(serverUrl: String) {
    signInHttpTransportWarning(serverUrl)?.let { warning ->
        InlineMessage(warning.resolve(), InlineMessageKind.WARNING)
    }
}

@Composable
internal fun FirstSyncCompletionAction(
    state: AppState,
    navigation: AppNavigation,
    syncComplete: Boolean,
    actionLabel: String = stringResource(Res.string.setup_done),
    onComplete: () -> Unit,
) {
    SetupPrimaryButton(actionLabel, modifier = Modifier.fillMaxWidth(), enabled = syncComplete) {
        state.pendingBudgetSelectionOrigin = null
        state.connectionsAsked = true
        onComplete()
        state.inheritExperience()
        if (state.hasCompletedSyncOnboarding) navigation.selectTab(AppRoute.HOME) else continueSetup(state, navigation)
    }
}

internal fun nextSetupRoute(state: AppState): AppRoute =
    when {
        !state.permissionsReviewed -> AppRoute.PERMISSIONS
        state.experience == null -> AppRoute.PERSONALIZE
        else -> AppRoute.SETUP_COMPLETE
    }

internal fun continueSetup(
    state: AppState,
    navigation: AppNavigation,
) {
    navigation.open(nextSetupRoute(state))
}

internal fun budgetPasswordRequired(
    isEncrypted: Boolean,
    hasUnlockedPassword: Boolean,
): Boolean = isEncrypted && !hasUnlockedPassword

internal fun budgetOpenButtonEnabled(
    selectedBudgetAvailable: Boolean,
    loadingBudgets: Boolean,
    hasCachedSnapshot: Boolean,
    passwordRequired: Boolean,
    budgetPassword: String,
): Boolean =
    selectedBudgetAvailable &&
        (!loadingBudgets || hasCachedSnapshot) &&
        (!passwordRequired || budgetPassword.isNotBlank())

internal fun selectLatestCachedMonth(
    state: AppState,
    budgetMonthIds: List<String>,
    transactionRecords: List<BudgetRecordEntity>,
) {
    val cachedMonthIds =
        budgetMonthIds
            .mapNotNull { monthId ->
                val parts = monthId.split('-')
                if (parts.size != 2) return@mapNotNull null
                val year = parts[0].toIntOrNull() ?: return@mapNotNull null
                val month = parts[1].toIntOrNull()?.takeIf { it in 1..12 } ?: return@mapNotNull null
                if (year !in 1..9999) return@mapNotNull null
                monthId
            }.distinct()
            .sorted()
    if (state.selectedMonthId in cachedMonthIds) return

    val latestActivityMonth =
        transactionRecords
            .mapNotNull { it.recordDate?.take(7)?.takeIf { monthId -> monthId in cachedMonthIds } }
            .maxOrNull()
    val selectedMonthId =
        latestActivityMonth
            ?: cachedMonthIds.filter { it <= state.selectedMonthId }.maxOrNull()
            ?: cachedMonthIds.firstOrNull()
            ?: return
    val (year, month) = selectedMonthId.split('-').map(String::toInt)
    state.selectedMonthId = selectedMonthId
    state.selectedMonth = formatMonth(year, month)
}

private fun twoDigits(value: Int): String = value.toString().padStart(2, '0')
