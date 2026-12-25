package app.tandemforactual.data.memory

import androidx.room3.Room
import app.tandemforactual.data.database.TandemDatabase
import app.tandemforactual.data.database.openTandemDatabase
import app.tandemforactual.data.store.ACTUAL_PLAN
import app.tandemforactual.data.store.AlertKind
import app.tandemforactual.data.store.AppPreferencesStore
import app.tandemforactual.data.store.LocalBudgetRepository
import app.tandemforactual.data.store.NotificationPolicy
import app.tandemforactual.data.store.priceRiseAlert
import app.tandemforactual.data.store.storedCounting
import app.tandemforactual.data.store.uncategorizedAlert
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking

private const val TODAY = "2026-12-24"
private const val MEGABYTE = 1024 * 1024
private const val NOON = 720

/** What the widgets, the assistant and the background alerts read of a budget held in the database file named by the argument. */
fun main(args: Array<String>) =
    runBlocking {
        val database =
            openTandemDatabase(Room.databaseBuilder<TandemDatabase>(name = args.first()).setQueryCoroutineContext(Dispatchers.IO))
        try {
            val repository = LocalBudgetRepository(database, today = { TODAY }, now = { 1L })
            val counting = storedCounting(repository, "budget", ACTUAL_PLAN)
            println(counting.flows("2026-12", TODAY).spendingMinor)
            println(counting.netWorth(TODAY).netMinor)
            val policy = NotificationPolicy(setOf(AlertKind.PRICE_RISE, AlertKind.UNCATEGORIZED))
            val preferences = AppPreferencesStore(database)
            println(priceRiseAlert(repository, preferences, "budget", TODAY, policy) { it.toString() })
            println(uncategorizedAlert(repository, preferences, "budget", TODAY, policy, NOON) { it.toString() })
            println("done ${Runtime.getRuntime().maxMemory() / MEGABYTE}MB")
        } finally {
            database.close()
        }
    }
