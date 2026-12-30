@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.app

import androidx.compose.ui.graphics.vector.ImageVector
import app.tandemforactual.ui.app.routes.accountsMenu
import app.tandemforactual.ui.app.routes.bankingMenu
import app.tandemforactual.ui.app.routes.budgetMenu
import app.tandemforactual.ui.app.routes.checkupMenu
import app.tandemforactual.ui.app.routes.cryptoMenu
import app.tandemforactual.ui.app.routes.currencyMenu
import app.tandemforactual.ui.app.routes.homeMenu
import app.tandemforactual.ui.app.routes.householdMenu
import app.tandemforactual.ui.app.routes.insightsMenu
import app.tandemforactual.ui.app.routes.planningMenu
import app.tandemforactual.ui.app.routes.reimbursementsMenu
import app.tandemforactual.ui.app.routes.reportsMenu
import app.tandemforactual.ui.app.routes.residenceMenu
import app.tandemforactual.ui.app.routes.retailOrdersMenu
import app.tandemforactual.ui.app.routes.retirementMenu
import app.tandemforactual.ui.app.routes.rulesMenu
import app.tandemforactual.ui.app.routes.schedulesMenu
import app.tandemforactual.ui.app.routes.sharedBillsMenu
import app.tandemforactual.ui.app.routes.syncMenu
import app.tandemforactual.ui.app.routes.tagsMenu
import app.tandemforactual.ui.core.format.UiText
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.core.state.BudgetSheetRequest
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.menu_add_transaction
import app.tandemforactual.ui.generated.resources.menu_scan_a_receipt
import app.tandemforactual.ui.generated.resources.menu_scan_a_receipt_hint
import app.tandemforactual.ui.generated.resources.menu_share_feedback
import app.tandemforactual.ui.generated.resources.route_settings
import app.tandemforactual.ui.generated.resources.security_lock_editing
import app.tandemforactual.ui.generated.resources.settings_search_keywords_lock_editing
import app.tandemforactual.ui.generated.resources.settings_security
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.MessageSquare
import com.composables.icons.lucide.Plus
import com.composables.icons.lucide.ScanLine
import com.composables.icons.lucide.Settings
import com.composables.icons.lucide.ShieldCheck

/** One destination in the menu, with an optional short hint on the right such as a count. */
internal data class AppMenuItem(
    val icon: ImageVector,
    val label: UiText,
    val hint: UiText? = null,
    val hintIsAlert: Boolean = false,
    val external: Boolean = false,
    val beta: Boolean = false,
    /** Related words that find the item. One with them shows only in a search, or once it is pinned. */
    val searchWords: UiText? = null,
    val onClick: () -> Unit,
) {
    /** What a pin remembers: the label's resource name, so pins outlast a change of language. */
    val id: String
        get() = (label as? UiText.Resource)?.resource?.key ?: (label as? UiText.Plain)?.text.orEmpty()
}

/** What menu entries may read when deciding whether and how to show themselves. */
internal class MenuContext(
    val advanced: Boolean,
    val ruleCount: Int,
    val scheduleCount: Int,
    val payeeCount: Int,
    val conflictCount: Int,
    val reimbursementsOwedMinor: Long,
    val formatMoney: (Long) -> String,
    val readOnly: Boolean,
    val open: (AppRoute) -> Unit,
    val onAddTransaction: () -> Unit,
    val onScanReceipt: () -> Unit,
    val onManageBanks: () -> Unit,
    val onImportStatement: () -> Unit,
    val onFeedback: () -> Unit,
    val tracking: Boolean = false,
    val openBudgetSheet: (BudgetSheetRequest) -> Unit = {},
    val yearReview: Boolean = true,
)

/** One menu entry; [order] keeps the menu in a stable order across features. Returns null when hidden. */
internal class MenuEntry(
    val order: Int,
    val build: (MenuContext) -> AppMenuItem?,
)

private val shellMenu: List<MenuEntry> =
    listOf(
        MenuEntry(
            10,
        ) { ctx ->
            with(
                ctx,
            ) { if (!readOnly) AppMenuItem(Lucide.Plus, uiText(Res.string.menu_add_transaction), onClick = onAddTransaction) else null }
        },
        MenuEntry(20) { ctx ->
            with(ctx) {
                if (!readOnly) {
                    AppMenuItem(
                        Lucide.ScanLine,
                        uiText(Res.string.menu_scan_a_receipt),
                        uiText(Res.string.menu_scan_a_receipt_hint),
                        onClick = onScanReceipt,
                    )
                } else {
                    null
                }
            }
        },
        MenuEntry(285) { ctx ->
            AppMenuItem(Lucide.Settings, uiText(Res.string.route_settings)) { ctx.open(AppRoute.SETTINGS) }
        },
        MenuEntry(286) { ctx ->
            AppMenuItem(
                Lucide.ShieldCheck,
                uiText(Res.string.security_lock_editing),
                uiText(Res.string.settings_security),
                searchWords = uiText(Res.string.settings_search_keywords_lock_editing),
            ) { ctx.open(AppRoute.SECURITY_PRIVACY) }
        },
        MenuEntry(290) { ctx ->
            with(ctx) {
                AppMenuItem(Lucide.MessageSquare, uiText(Res.string.menu_share_feedback), external = true, onClick = onFeedback)
            }
        },
    )

internal val menuEntries: List<MenuEntry> =
    (
        shellMenu +
            accountsMenu +
            bankingMenu +
            budgetMenu +
            checkupMenu +
            cryptoMenu +
            currencyMenu +
            homeMenu +
            householdMenu +
            insightsMenu +
            planningMenu +
            reimbursementsMenu +
            sharedBillsMenu +
            reportsMenu +
            retirementMenu +
            residenceMenu +
            retailOrdersMenu +
            rulesMenu +
            schedulesMenu +
            tagsMenu +
            syncMenu +
            emptyList()
    ).sortedBy { it.order }

/** The menu's tools for the open budget, with counts where they help decide where to go next. */
internal fun appMenuItems(
    advanced: Boolean,
    ruleCount: Int,
    scheduleCount: Int,
    payeeCount: Int,
    conflictCount: Int,
    reimbursementsOwedMinor: Long,
    formatMoney: (Long) -> String,
    readOnly: Boolean,
    open: (AppRoute) -> Unit,
    onAddTransaction: () -> Unit,
    onScanReceipt: () -> Unit,
    onManageBanks: () -> Unit,
    onImportStatement: () -> Unit,
    onFeedback: () -> Unit,
    tracking: Boolean = false,
    openBudgetSheet: (BudgetSheetRequest) -> Unit = {},
    yearReview: Boolean = true,
): List<AppMenuItem> {
    val context =
        MenuContext(
            advanced,
            ruleCount,
            scheduleCount,
            payeeCount,
            conflictCount,
            reimbursementsOwedMinor,
            formatMoney,
            readOnly,
            open,
            onAddTransaction,
            onScanReceipt,
            onManageBanks,
            onImportStatement,
            onFeedback,
            tracking,
            openBudgetSheet,
            yearReview,
        )
    return menuEntries.mapNotNull { it.build(context) }
}
