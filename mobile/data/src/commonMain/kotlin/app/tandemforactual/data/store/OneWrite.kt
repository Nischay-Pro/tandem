package app.tandemforactual.data.store

import androidx.room3.withWriteTransaction
import app.tandemforactual.data.database.TandemDatabase

/** Runs [block] as one write to this database: all of it is saved, or none. It must not wait for another database. */
internal suspend fun TandemDatabase.inOneWrite(block: suspend () -> Unit) {
    withWriteTransaction { block() }
}
