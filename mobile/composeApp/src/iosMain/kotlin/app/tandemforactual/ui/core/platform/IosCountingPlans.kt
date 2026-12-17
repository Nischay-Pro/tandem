package app.tandemforactual.ui.core.platform

import app.tandemforactual.data.database.TandemDatabase
import app.tandemforactual.data.planning.CountingPlan
import app.tandemforactual.ui.core.PLANNING_KEYS_KEYCHAIN
import app.tandemforactual.ui.core.session.planning.StoredCountingPlans

/** The budget's counting plan for widgets and Shortcuts, from [database] with this device's planning keys. */
internal suspend fun iosCountingPlan(
    database: TandemDatabase,
    budgetId: String,
    preferences: Map<String, String>,
): CountingPlan =
    StoredCountingPlans.read(database, IosDeviceCredentialStore(SecurityIosKeychainClient(PLANNING_KEYS_KEYCHAIN)), budgetId, preferences)
