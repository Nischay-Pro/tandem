package app.tandemforactual.data.planning

import app.tandemforactual.data.database.TandemDatabase

/**
 * Where one budget's planning is kept, and the cipher that seals it there. The cipher is built when first used, which a
 * move does holding the planning lock, so a key switched while it waited is the one it seals with.
 */
class PlanningPlace(
    val database: TandemDatabase,
    val budgetId: String,
    makeCipher: () -> PlanningCipher,
) {
    constructor(database: TandemDatabase, budgetId: String, cipher: PlanningCipher) : this(database, budgetId, { cipher })

    val cipher: PlanningCipher by lazy(makeCipher)
}
