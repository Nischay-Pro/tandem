package app.tandemforactual.ui.core.session

import app.tandemforactual.data.planning.PlanningMessageEntity
import app.tandemforactual.data.planning.PlanningRecordDao

/** Everything waiting for extension sync, which the app itself only reads a batch at a time. */
internal suspend fun PlanningRecordDao.pendingMessages(budgetId: String): List<PlanningMessageEntity> =
    pendingIn(budgetId, pendingSizes(budgetId).map { it.cell })
