package app.tandemforactual.ui.core.session

import app.tandemforactual.data.database.TandemDatabase
import app.tandemforactual.data.planning.hasPlanning

/** [budgetId]'s unlocked vault, the only place on this device that holds its planning records. */
internal fun TandemMobileSession.unlockedVault(budgetId: String): TandemDatabase? =
    boundEncryptedDatabase?.takeIf { boundEncryptedBudgetId == budgetId }

internal suspend fun TandemMobileSession.hasVaultPlanning(budgetId: String): Boolean =
    unlockedVault(budgetId)?.hasPlanning(budgetId) == true
