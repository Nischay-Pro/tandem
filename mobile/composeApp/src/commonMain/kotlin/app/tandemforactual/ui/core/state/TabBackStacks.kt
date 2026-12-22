package app.tandemforactual.ui.core.state

internal fun encodeAppTabBackStacks(stacks: Map<AppRoute, List<AppRouteEntry>>): String =
    stacks.entries
        .filter { (tab, _) -> tab.isTab() }
        .joinToString("|") { (tab, entries) ->
            "${tab.name}=" + entries.joinToString(",") { "${it.id}:${it.route.name}" }
        }

internal fun decodeAppTabBackStacks(value: String): Map<AppRoute, List<AppRouteEntry>> =
    value
        .split('|')
        .mapNotNull { encodedStack ->
            val separator = encodedStack.indexOf('=')
            if (separator < 1) {
                null
            } else {
                val tab = AppRoute.entries.firstOrNull { it.name == encodedStack.substring(0, separator) && it.isTab() }
                val entries =
                    encodedStack
                        .substring(separator + 1)
                        .split(',')
                        .mapNotNull { encodedEntry ->
                            val entrySeparator = encodedEntry.indexOf(':')
                            if (entrySeparator < 1) {
                                null
                            } else {
                                val id = encodedEntry.substring(0, entrySeparator).toLongOrNull()
                                val route = AppRoute.entries.firstOrNull { it.name == encodedEntry.substring(entrySeparator + 1) }
                                if (id == null || route == null) null else AppRouteEntry(route, id)
                            }
                        }
                if (tab == null || entries.isEmpty() || entries.any { it.route.isBudgetFlowRoute() }) null else tab to entries
            }
        }.toMap()

/** Switching budget and setup pages: they belong to no tab, so a tab never brings them back. */
internal fun AppRoute.isBudgetFlowRoute(): Boolean = isSetupRoute() || this == AppRoute.SWITCH_BUDGET

/** The tab stacks kept on a tab change: none when leaving a budget flow, since every tab then starts again at its root. */
private fun keptTabStacks(
    currentBackStack: List<AppRouteEntry>,
    savedTabBackStacks: String,
): MutableMap<AppRoute, List<AppRouteEntry>> =
    if (currentBackStack.leavesBudgetFlow()) mutableMapOf() else decodeAppTabBackStacks(savedTabBackStacks).toMutableMap()

private fun List<AppRouteEntry>.leavesBudgetFlow(): Boolean = any { it.route.isBudgetFlowRoute() }

private fun List<AppRouteEntry>.activeTab(): AppRoute? = if (leavesBudgetFlow()) null else lastOrNull { it.route.isTab() }?.route

internal data class AppTabSelection(
    val backStack: List<AppRouteEntry>,
    val savedTabBackStacks: String,
)

internal fun selectAppTabNavigation(
    currentBackStack: List<AppRouteEntry>,
    savedTabBackStacks: String,
    selectedTab: AppRoute,
    newRouteEntry: (AppRoute) -> AppRouteEntry,
): AppTabSelection {
    val tabStacks = keptTabStacks(currentBackStack, savedTabBackStacks)
    val activeTab = currentBackStack.activeTab()
    val nextBackStack =
        if (activeTab == selectedTab) {
            if (currentBackStack.lastOrNull()?.route == selectedTab) {
                currentBackStack
            } else {
                tabStacks.remove(selectedTab)
                buildList {
                    if (selectedTab != AppRoute.HOME) add(newRouteEntry(AppRoute.HOME))
                    add(newRouteEntry(selectedTab))
                }
            }
        } else {
            activeTab?.let { tabStacks[it] = currentBackStack }
            tabStacks[selectedTab] ?: buildList {
                if (selectedTab != AppRoute.HOME) add(newRouteEntry(AppRoute.HOME))
                add(newRouteEntry(selectedTab))
            }
        }
    return AppTabSelection(nextBackStack, encodeAppTabBackStacks(tabStacks))
}

internal fun selectAppTabRootNavigation(
    currentBackStack: List<AppRouteEntry>,
    savedTabBackStacks: String,
    selectedTab: AppRoute,
    newRouteEntry: (AppRoute) -> AppRouteEntry,
): AppTabSelection {
    require(selectedTab.isTab())
    val tabStacks = keptTabStacks(currentBackStack, savedTabBackStacks)
    val activeTab = currentBackStack.activeTab()
    if (activeTab != null && activeTab != selectedTab) tabStacks[activeTab] = currentBackStack
    tabStacks.remove(selectedTab)
    val rootBackStack =
        buildList {
            if (selectedTab != AppRoute.HOME) add(newRouteEntry(AppRoute.HOME))
            add(newRouteEntry(selectedTab))
        }
    return AppTabSelection(rootBackStack, encodeAppTabBackStacks(tabStacks))
}
