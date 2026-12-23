package app.tandemforactual.ui.core.session

/** Budgets of the server signed out of whose changes nothing can send any more; none while it could still take them. */
internal suspend fun TandemMobileSession.changesLostBySwitching(
    target: SavedServer,
    approved: Set<String>,
): Set<String> {
    val store = preferencesStore ?: return emptySet()
    return lostChanges(store, budgetsToErase(store, target.owner), previousSession = null, approved).orEmpty()
}

internal suspend fun TandemMobileSession.questionBeforeSwitch(
    target: SavedServer,
    approved: Set<String>,
    lost: Set<String>,
): SwitchQuestion? {
    val store = preferencesStore ?: return null
    val erase = budgetsToErase(store, target.owner)
    return plansAtRisk(store, erase, target.owner, target.serverUrl, approved, lost)?.let { SwitchQuestion(it, target) }
}

/** The budgets switching to [target] erases, or null when one has changes that aren't [lost] and must be sent first. */
internal suspend fun TandemMobileSession.erasedBySwitching(
    target: SavedServer,
    lost: Set<String>,
): Set<String>? {
    val erase = preferencesStore?.let { budgetsToErase(it, target.owner) }.orEmpty()
    return erase.takeIf { (budgetsWithUnsentChanges(it) - lost).isEmpty() }
}
