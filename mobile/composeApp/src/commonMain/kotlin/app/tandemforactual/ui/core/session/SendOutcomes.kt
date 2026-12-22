package app.tandemforactual.ui.core.session

import app.tandemforactual.data.store.InvalidLocalWriteException

/**
 * Runs [record], which stores how a send ended. A change that stopped being sent meanwhile, because its budget was
 * downloaded again or removed, keeps the state it was given then.
 */
internal suspend fun recordWhileSending(record: suspend () -> Unit) {
    try {
        record()
    } catch (_: InvalidLocalWriteException) {
        return
    } catch (_: NoSuchElementException) {
        return
    }
}
