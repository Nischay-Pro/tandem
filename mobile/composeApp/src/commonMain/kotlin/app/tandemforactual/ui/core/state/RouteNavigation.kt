@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.core.state
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.snapshots.SnapshotStateList

internal enum class BackRequestDisposition {
    START,
    DEFER_UNTIL_ROUTE_TRANSITION_FINISHES,
    QUEUE_AFTER_BACK_TRANSITION,
}

internal fun shouldRenderRouteHeader(
    route: AppRoute,
    hasStationaryTabShell: Boolean,
): Boolean = !route.isSetupRoute() && hasStationaryTabShell

internal fun shouldRenderStandaloneRouteHeader(route: AppRoute): Boolean = !route.isSetupRoute()

internal fun backRequestDisposition(
    routeTransitionInputBlocked: Boolean,
    backButtonTransitionRunning: Boolean,
): BackRequestDisposition =
    when {
        backButtonTransitionRunning -> BackRequestDisposition.QUEUE_AFTER_BACK_TRANSITION
        routeTransitionInputBlocked -> BackRequestDisposition.DEFER_UNTIL_ROUTE_TRANSITION_FINISHES
        else -> BackRequestDisposition.START
    }

internal data class AppRouteEntry(
    val route: AppRoute,
    val id: Long,
) {
    val stateKey: String
        get() = if (route.isTab()) "tab-${route.name}" else "route-${route.name}-$id"
}

internal fun routeContentStateKey(
    entry: AppRouteEntry,
    selectedBudgetId: String,
): String =
    if (entry.route == AppRoute.BUDGET && selectedBudgetId.isNotBlank()) {
        "${entry.stateKey}-budget-$selectedBudgetId"
    } else {
        entry.stateKey
    }

/** What tapping the tab that's already open does: back to the top first, then on to its search. */
internal enum class TabReselectAction {
    SCROLL_TO_TOP,
    OPEN_ACTIVITY_SEARCH,
    SHOW_ACCOUNT_SEARCH,
    NONE,
}

internal fun tabReselectAction(
    tab: AppRoute,
    atTop: Boolean,
): TabReselectAction =
    when {
        !atTop -> TabReselectAction.SCROLL_TO_TOP
        tab == AppRoute.ACTIVITY -> TabReselectAction.OPEN_ACTIVITY_SEARCH
        tab == AppRoute.ACCOUNTS -> TabReselectAction.SHOW_ACCOUNT_SEARCH
        else -> TabReselectAction.NONE
    }

internal val appRouteStackSaver =
    listSaver<SnapshotStateList<AppRouteEntry>, String>(
        save = { stack -> stack.map { "${it.id}:${it.route.name}" } },
        restore = { saved ->
            mutableStateListOf<AppRouteEntry>().apply {
                saved.forEachIndexed { index, value ->
                    val split = value.split(':', limit = 2)
                    val savedId = split.firstOrNull()?.toLongOrNull()
                    val routeName = if (savedId == null) value else split.getOrNull(1).orEmpty()
                    val route = AppRoute.entries.firstOrNull { it.name == routeName }
                    if (route != null) add(AppRouteEntry(route, savedId ?: index.toLong() + 1))
                }
                if (isEmpty() || (size == 1 && single().route == AppRoute.WELCOME)) {
                    clear()
                    add(AppRouteEntry(AppRoute.STARTUP, 1))
                }
            }
        },
    )

internal fun AppRoute.isTab(): Boolean =
    this == AppRoute.HOME ||
        this == AppRoute.BUDGET ||
        this == AppRoute.ACCOUNTS ||
        this == AppRoute.ACTIVITY ||
        this == AppRoute.REPORTS ||
        this == AppRoute.SETTINGS

internal fun AppRoute.isTab(mode: InterfaceMode): Boolean =
    when (mode) {
        InterfaceMode.MINIMAL -> {
            this == AppRoute.HOME ||
                this == AppRoute.ACTIVITY ||
                this == AppRoute.BUDGET ||
                this == AppRoute.SETTINGS
        }

        InterfaceMode.ADVANCED -> {
            this == AppRoute.HOME ||
                this == AppRoute.ACCOUNTS ||
                this == AppRoute.ACTIVITY ||
                this == AppRoute.BUDGET ||
                this == AppRoute.REPORTS
        }
    }
