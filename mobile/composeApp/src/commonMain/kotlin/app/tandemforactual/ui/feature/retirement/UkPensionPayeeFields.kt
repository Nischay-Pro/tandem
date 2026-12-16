@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.retirement

import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import app.tandemforactual.data.planning.AccountMovement
import app.tandemforactual.data.planning.RetirementProfile
import app.tandemforactual.data.planning.UkPensionPayees
import app.tandemforactual.data.planning.UkReliefSetting
import app.tandemforactual.data.planning.naturalCompare
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.recordName
import app.tandemforactual.ui.design.feedback.InlineMessage
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.design.inputs.ToggleFilterPills
import app.tandemforactual.ui.design.inputs.WrappingFilterPills
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.error_state_retry
import app.tandemforactual.ui.generated.resources.retirement_limits_uk_loading_payees
import app.tandemforactual.ui.generated.resources.retirement_limits_uk_no_payees
import app.tandemforactual.ui.generated.resources.retirement_limits_uk_payee_moved
import app.tandemforactual.ui.generated.resources.retirement_limits_uk_payees_failed
import app.tandemforactual.ui.generated.resources.retirement_limits_uk_relief_payees
import app.tandemforactual.ui.generated.resources.retirement_limits_uk_relief_payees_detail
import app.tandemforactual.ui.generated.resources.retirement_limits_uk_relief_timing
import app.tandemforactual.ui.generated.resources.retirement_limits_uk_relief_timing_hmrc
import app.tandemforactual.ui.generated.resources.retirement_limits_uk_relief_timing_now
import app.tandemforactual.ui.generated.resources.retirement_limits_uk_transfer_payees
import app.tandemforactual.ui.generated.resources.retirement_limits_uk_transfer_payees_detail
import org.jetbrains.compose.resources.stringResource

/** The payees to pick from, sorted by name, and Tandem's guess at the relief payees from the deposits alone. */
internal class UkPayeeOptions(
    val names: Map<String, String>,
    val guess: Set<String>,
)

/** The payees once loaded, or whether loading them [failed], with a way to [retry]. */
internal class UkPayeeLoad(
    val options: UkPayeeOptions?,
    val failed: Boolean,
    val retry: () -> Unit,
)

/**
 * Edits to the budget's one UK relief setting, shown over the [latest] saved one. Each field stays null until it's edited, so
 * saving changes only what was edited here and keeps anything sync changed meanwhile.
 */
internal class UkReliefDraft(
    private val latest: () -> UkReliefSetting?,
) {
    var relief by mutableStateOf<Set<String>?>(null)
        private set
    var transfers by mutableStateOf<Set<String>?>(null)
        private set
    var straightAway by mutableStateOf<Boolean?>(null)

    /** True once a payee moved from one list to the other, since a payee is either relief or a transfer. */
    var moved by mutableStateOf(false)
        private set

    fun shownRelief(guess: Set<String>): Set<String> = relief ?: latest()?.relief ?: guess

    fun shownTransfers(): Set<String> = transfers ?: latest()?.transfers.orEmpty()

    fun shownStraightAway(): Boolean = (straightAway ?: latest()?.straightAway) == true

    /** Payees picked in either list, leaving out the guess. */
    fun picked(): Set<String> = (relief ?: latest()?.relief).orEmpty() + shownTransfers()

    fun pickRelief(
        id: String,
        guess: Set<String>,
    ) {
        val now = shownRelief(guess).let { if (id in it) it - id else it + id }
        relief = now
        if (id in now && id in shownTransfers()) {
            transfers = shownTransfers() - id
            moved = true
        }
    }

    fun pickTransfer(
        id: String,
        guess: Set<String>,
    ) {
        val now = shownTransfers().let { if (id in it) it - id else it + id }
        transfers = now
        if (id in now && id in shownRelief(guess)) {
            relief = shownRelief(guess) - id
            moved = true
        }
    }

    /** The setting to save: the latest one with this screen's edits; null when nothing was edited. */
    fun settings(): UkReliefSetting? = UkReliefSetting.edited(latest(), relief, transfers, straightAway)
}

/** Payees of the money paid into the UK pension accounts plus any already picked, or the state of loading them. */
@Composable
internal fun rememberUkPensionPayees(
    state: AppState,
    mobileSession: TandemMobileSession,
    profiles: List<RetirementProfile>,
    draft: UkReliefDraft,
): UkPayeeLoad {
    var attempt by remember { mutableStateOf(0) }
    var movements by remember(state.selectedBudgetId) { mutableStateOf<Map<String, List<AccountMovement>>?>(null) }
    var failed by remember(state.selectedBudgetId) { mutableStateOf(false) }
    val accountIds = profiles.flatMap { it.accountIds }.distinct()
    LaunchedEffect(state.selectedBudgetId, accountIds, attempt) {
        failed = false
        val loaded =
            mobileSession.insights.tryLoadAccountMovements(
                state.selectedBudgetId,
                accountIds,
                state.encryptedPassword.takeIf { it.isNotBlank() },
            )
        movements = loaded
        failed = loaded == null
    }
    val retry: () -> Unit = { attempt++ }
    val found = UkPensionPayees.depositPayees(profiles, movements ?: return UkPayeeLoad(null, failed, retry))
    val chosen = draft.picked() - found.keys
    val named =
        mobileSession.payeeRecords
            .filter { it.recordId in chosen }
            .mapNotNull { record -> record.recordName()?.let { record.recordId to it } }
    val names = (found.toList() + named).sortedWith { a, b -> naturalCompare(a.second, b.second) }.toMap()
    return UkPayeeLoad(UkPayeeOptions(names, UkPensionPayees.guessRelief(found)), false, retry)
}

/** When the provider adds relief, which payees' deposits are relief-at-source credits, and which are pensions transferred in. */
@Composable
internal fun UkPensionPayeeFields(
    draft: UkReliefDraft,
    load: UkPayeeLoad,
) {
    val palette = tandemPalette
    Text(stringResource(Res.string.retirement_limits_uk_relief_timing), color = palette.muted, fontSize = TandemTypography.label)
    WrappingFilterPills(
        listOf(
            false to stringResource(Res.string.retirement_limits_uk_relief_timing_hmrc),
            true to stringResource(Res.string.retirement_limits_uk_relief_timing_now),
        ),
        draft.shownStraightAway(),
        { draft.straightAway = it },
    )
    Text(stringResource(Res.string.retirement_limits_uk_relief_payees), color = palette.muted, fontSize = TandemTypography.label)
    val payees = load.options
    val empty =
        when {
            load.failed -> null
            payees == null -> Res.string.retirement_limits_uk_loading_payees
            payees.names.isEmpty() -> Res.string.retirement_limits_uk_no_payees
            else -> null
        }
    if (load.failed) {
        InlineMessage(
            stringResource(Res.string.retirement_limits_uk_payees_failed),
            InlineMessageKind.ERROR,
            actionLabel = stringResource(Res.string.error_state_retry),
            onAction = load.retry,
        )
    }
    if (empty != null) Text(stringResource(empty), color = palette.muted, fontSize = TandemTypography.label)
    if (payees == null || payees.names.isEmpty()) return
    val options = payees.names.toList()
    ToggleFilterPills(options, draft.shownRelief(payees.guess)) { draft.pickRelief(it, payees.guess) }
    Text(stringResource(Res.string.retirement_limits_uk_relief_payees_detail), color = palette.muted, fontSize = TandemTypography.label)
    Text(stringResource(Res.string.retirement_limits_uk_transfer_payees), color = palette.muted, fontSize = TandemTypography.label)
    ToggleFilterPills(options, draft.shownTransfers()) { draft.pickTransfer(it, payees.guess) }
    Text(stringResource(Res.string.retirement_limits_uk_transfer_payees_detail), color = palette.muted, fontSize = TandemTypography.label)
    if (draft.moved) {
        Text(
            stringResource(Res.string.retirement_limits_uk_payee_moved),
            color = palette.muted,
            fontSize = TandemTypography.label,
        )
    }
}
