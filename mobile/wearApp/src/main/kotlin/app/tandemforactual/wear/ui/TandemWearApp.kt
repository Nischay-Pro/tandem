@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.wear.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalResources
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.wear.compose.material3.AppScaffold
import androidx.wear.compose.navigation.SwipeDismissableNavHost
import androidx.wear.compose.navigation.composable
import androidx.wear.compose.navigation.rememberSwipeDismissableNavController
import app.tandemforactual.watch.QuickAddQueue
import app.tandemforactual.watch.WatchSummary
import app.tandemforactual.watch.link.PairingMethod
import app.tandemforactual.wear.CLOCK_TICK_MS
import app.tandemforactual.wear.data.AmountEntry
import app.tandemforactual.wear.data.LinkStatus
import app.tandemforactual.wear.data.LinkText
import app.tandemforactual.wear.data.LostEntries
import app.tandemforactual.wear.data.QuickAddDelivery
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

private object Routes {
    const val GLANCE = "glance"
    const val CATEGORY = "category/{id}"
    const val AMOUNT = "add/amount"
    const val CATEGORY_CHOICE = "add/category"
    const val PAYEE = "add/payee"
    const val CONFIRM = "add/confirm"
    const val SENT = "add/sent"
    const val LINK = "link"
    const val LINK_CODE = "link/code"

    fun category(id: String) = "category/$id"
}

/** What the person has chosen so far while adding a transaction on the watch. */
class QuickAddDraft {
    var amount by mutableStateOf(AmountEntry())
    var categoryId by mutableStateOf<String?>(null)
    var categoryName by mutableStateOf<String?>(null)
    var payee by mutableStateOf<String?>(null)
    var budgetTag by mutableStateOf<String?>(null)
    var delivery by mutableStateOf(QuickAddDelivery.SAVED)

    fun reset(
        fractionDigits: Int,
        budgetTag: String? = null,
    ) {
        this.budgetTag = budgetTag
        amount = AmountEntry(fractionDigits = fractionDigits)
        categoryId = null
        categoryName = null
        payee = null
    }
}

/** The link's state as the screens show it: its status, when the phone last answered and whether it's connected now. */
class LinkFlows(
    val status: StateFlow<LinkStatus>,
    val lastContactAt: StateFlow<Long?>,
    val connected: StateFlow<Boolean>,
    val lost: StateFlow<LostEntries?>,
    val dismissLost: () -> Unit,
    val refusals: StateFlow<List<String>>,
    val dismissRefusals: () -> Unit,
)

/** What the glance says about the link: its [status], [outOfReach] once the phone hasn't answered for a while, and [lost] entries an unlink cleared. */
class GlanceLink(
    val status: LinkStatus,
    val outOfReach: String? = null,
    val lost: String? = null,
    val dismissLost: () -> Unit = {},
    val refused: String? = null,
    val dismissRefused: () -> Unit = {},
)

/** What linking does: pair by a method while showing its QR code or code, and unlink, true when the phone heard. */
class LinkActions(
    val pair: suspend (PairingMethod, (String) -> Unit) -> Unit,
    val unlink: suspend () -> Boolean,
)

@Composable
fun TandemWearApp(
    summaryFlow: StateFlow<WatchSummary?>,
    queueFlow: StateFlow<QuickAddQueue>,
    linkFlows: LinkFlows,
    quickAddRequest: Int,
    onAdd: suspend (amountMinor: Long, categoryId: String?, payee: String?, budgetTag: String?) -> QuickAddDelivery,
    onRefresh: () -> Unit,
    onSendNow: suspend () -> Unit,
    link: LinkActions,
) {
    val summary by summaryFlow.collectAsState()
    val queue by queueFlow.collectAsState()
    val navController = rememberSwipeDismissableNavController()
    val draft = remember { QuickAddDraft() }
    val scope = rememberCoroutineScope()
    val digits = summary?.money?.fractionDigits ?: 2

    fun startQuickAdd() {
        draft.reset(digits, summary?.budgetTag)
        if (queue.isFull) draft.delivery = QuickAddDelivery.FULL
        navController.navigate(if (queue.isFull) Routes.SENT else Routes.AMOUNT) { popUpTo(Routes.GLANCE) }
    }

    LeaveQuickAddWhenUnlinked(summary == null, navController, draft, digits)

    LaunchedEffect(quickAddRequest) { if (quickAddRequest > 0 && summary?.quickAdd == true) startQuickAdd() }

    TandemWearTheme {
        AppScaffold {
            SwipeDismissableNavHost(navController = navController, startDestination = Routes.GLANCE) {
                composable(Routes.GLANCE) {
                    GlancePager(
                        summary = summary,
                        waiting = queue.items.size,
                        waitingForUnlock = queue.waitingForUnlock,
                        unlockReason = queue.unlockReason,
                        link = rememberGlanceLink(linkFlows),
                        onCategory = { navController.navigate(Routes.category(it)) },
                        onAdd = { startQuickAdd() },
                        onRefresh = onRefresh,
                        onSendNow = onSendNow,
                        onLink = { navController.navigate(Routes.LINK) },
                    )
                }
                linkRoutes(navController, linkFlows, link)
                composable(Routes.CATEGORY) { entry ->
                    CategoryScreen(summary, summary?.categories?.firstOrNull { it.id == entry.arguments?.getString("id") })
                }
                composable(Routes.AMOUNT) {
                    AmountScreen(draft, summary) {
                        navController.navigate(if (summary?.namesHidden == true) Routes.CONFIRM else Routes.CATEGORY_CHOICE)
                    }
                }
                composable(Routes.CATEGORY_CHOICE) { CategoryChoiceRoute(summary, draft, navController) }
                composable(Routes.PAYEE) {
                    PayeeChoiceScreen(summary?.recentPayees.orEmpty()) { payee ->
                        draft.payee = payee
                        navController.navigate(Routes.CONFIRM)
                    }
                }
                composable(Routes.CONFIRM) {
                    ConfirmScreen(draft, summary) {
                        scope.launch {
                            draft.delivery = onAdd(draft.amount.signedMinor, draft.categoryId, draft.payee, draft.budgetTag)
                            navController.navigate(Routes.SENT) { popUpTo(Routes.GLANCE) }
                        }
                    }
                }
                composable(Routes.SENT) {
                    SentScreen(draft.delivery) { navController.popBackStack(Routes.GLANCE, inclusive = false) }
                }
            }
        }
    }
}

private fun NavGraphBuilder.linkRoutes(
    navController: NavHostController,
    linkFlows: LinkFlows,
    link: LinkActions,
) {
    val back = { navController.popBackStack(Routes.GLANCE, inclusive = false) }
    composable(Routes.LINK) {
        val linked = remember { linkFlows.status.value == LinkStatus.LINKED }
        val lastContactAt by linkFlows.lastContactAt.collectAsState()
        if (linked) {
            LinkedScreen(lastContactAt, link.unlink) { back() }
        } else {
            PairingScreen(
                PairingMethod.QR_CODE,
                link.pair,
                { navController.navigate(Routes.LINK_CODE) { popUpTo(Routes.GLANCE) } },
            ) { back() }
        }
    }
    composable(Routes.LINK_CODE) {
        PairingScreen(PairingMethod.TYPED_CODE, link.pair, { navController.navigate(Routes.LINK) { popUpTo(Routes.GLANCE) } }) { back() }
    }
}

/** The link's status, and "Phone out of reach · updated 10:42" while the phone hasn't answered for an hour, checked each minute. */
@Composable
private fun rememberGlanceLink(linkFlows: LinkFlows): GlanceLink {
    val status by linkFlows.status.collectAsState()
    val lastContactAt by linkFlows.lastContactAt.collectAsState()
    val connected by linkFlows.connected.collectAsState()
    val lost by linkFlows.lost.collectAsState()
    val refusals by linkFlows.refusals.collectAsState()
    val now by produceState(System.currentTimeMillis()) {
        while (true) {
            delay(CLOCK_TICK_MS)
            value = System.currentTimeMillis()
        }
    }
    val res = LocalResources.current
    val outOfReach = if (connected || status == LinkStatus.UNLINKED) null else LinkText.outOfReach(res, lastContactAt, now)
    return GlanceLink(
        status,
        outOfReach,
        lost?.let { LinkText.lost(res, it) },
        linkFlows.dismissLost,
        refusals.takeIf { it.isNotEmpty() }?.joinToString("\n"),
        linkFlows.dismissRefusals,
    )
}

/** Goes back to the glance and forgets the draft when the watch is unlinked while an entry is being added. */
@Composable
internal fun LeaveQuickAddWhenUnlinked(
    unlinked: Boolean,
    navController: NavHostController,
    draft: QuickAddDraft,
    fractionDigits: Int,
) {
    LaunchedEffect(unlinked) {
        val route = navController.currentBackStackEntry?.destination?.route
        if (unlinked && route in QUICK_ADD_ROUTES) {
            draft.reset(fractionDigits)
            navController.popBackStack(Routes.GLANCE, false)
        }
    }
}

private val QUICK_ADD_ROUTES = setOf(Routes.AMOUNT, Routes.CATEGORY_CHOICE, Routes.PAYEE, Routes.CONFIRM)

@Composable
private fun CategoryChoiceRoute(
    summary: WatchSummary?,
    draft: QuickAddDraft,
    navController: NavHostController,
) {
    CategoryChoiceScreen(summary?.categoryChoices.orEmpty()) { choice ->
        draft.categoryId = choice?.id
        draft.categoryName = choice?.name
        navController.navigate(if (summary?.recentPayees.isNullOrEmpty()) Routes.CONFIRM else Routes.PAYEE)
    }
}
