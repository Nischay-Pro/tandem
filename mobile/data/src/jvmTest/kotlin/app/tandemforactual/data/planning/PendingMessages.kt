package app.tandemforactual.data.planning

/** Everything waiting for extension sync, which the app itself only reads a batch at a time. */
internal suspend fun PlanningRecordDao.pendingMessages(budgetId: String): List<PlanningMessageEntity> =
    pendingIn(budgetId, pendingSizes(budgetId).map { it.cell })
