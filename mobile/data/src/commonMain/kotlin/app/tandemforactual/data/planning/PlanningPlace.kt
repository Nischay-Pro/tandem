package app.tandemforactual.data.planning

import app.tandemforactual.data.database.TandemDatabase

/** Where one budget's planning is kept, and the cipher that seals it there. */
class PlanningPlace(
    val database: TandemDatabase,
    val budgetId: String,
    val cipher: PlanningCipher,
)
