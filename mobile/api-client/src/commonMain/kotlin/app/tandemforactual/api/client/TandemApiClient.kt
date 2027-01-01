package app.tandemforactual.api.client

import app.tandemforactual.data.actual.ShortMonths
import app.tandemforactual.data.database.ActualBudgetFiles
import app.tandemforactual.data.store.UnlockedWriteLock
import app.tandemforactual.data.store.WriteLock
import app.tandemforactual.data.store.budgetErasures
import io.ktor.client.HttpClient
import kotlin.time.Clock
import kotlin.uuid.Uuid
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.serialization.json.JsonArray

/**
 * Talks to the user's Actual server directly. Budgets are downloaded into [budgetFiles], synced with Actual's own
 * protocol, and edited on the device with Actual's rules. [close] closes the open budgets and the HTTP client, which is
 * only built on first use unless [http] is given. While [writeLock] is locked, budgets only download and refuse every edit.
 */
class TandemApiClient(
    internal val allowInsecurePrivateNetwork: Boolean = false,
    http: HttpClient? = null,
    var budgetFiles: ActualBudgetFiles? = null,
    var today: () -> String = ::localTodayIsoDate,
    internal val now: () -> Long = { Clock.System.now().toEpochMilliseconds() },
    internal val newId: () -> String = { Uuid.random().toString() },
    internal val writeLock: WriteLock = UnlockedWriteLock,
    internal val keyWork: BudgetKeyWork = processKeyWork,
) : AutoCloseable {
    internal val sessionMutex = Mutex()
    private val baseHttp = lazy { http ?: actualHttpClient() }
    private val http: HttpClient by baseHttp

    /** Headers sent with every request to the signed-in server, such as an access proxy's token. */
    var customHeaders: Map<String, String> = emptyMap()
        set(value) {
            if (value == field) return
            field = value
            val previous = headerHttp
            headerHttp = http.withHeaders(value).takeIf { it !== http }
            server?.http = serverHttp
            previous?.close()
        }
    private var headerHttp: HttpClient? = null
    internal val serverHttp: HttpClient get() = headerHttp ?: http
    internal val plainHttp: HttpClient get() = http
    internal val budgetMutex = processBudgetMutex
    internal var server: ActualServerClient? = null

    /** The [budgetErasures] this client signed in after; once it changes, that sign-in opens no budget any more. */
    var signedInErasures = budgetErasures.value
        internal set
    internal var serverUrl: String? = null
    internal var localServerUrl: String? = null
    internal var signedOutServerUrl: String? = null
    internal var verifiedLocalServerUrl: String? = null
    internal var savedServerAnswers: JsonArray? = null
    internal var device: AuthenticatedDevice? = null
    internal val copiesRemoved = processCopiesRemoved
    internal val copiesClosed = MutableStateFlow(0)
    internal val budgetUnlocks = mutableMapOf<String, BudgetUnlock>()
    internal var extension: ExtensionCapabilities? = null
    internal var extensionRetryAt = 0L
    internal var extensionBackoff = 0L
    internal val openBudgets = mutableMapOf<String, ActualDirectBudget>()
    internal val keyedBudgets = MutableStateFlow<Set<String>>(emptySet())
    internal val budgetRules = MutableStateFlow<Map<String, ShortMonths?>>(emptyMap())
    internal val setAsideNotices = MutableStateFlow<Set<String>>(emptySet())

    /** Budgets whose unreadable copy was set aside and nobody has been told yet. */
    val unreadableCopyNotices: StateFlow<Set<String>> = setAsideNotices.asStateFlow()

    /** What each open budget's server does in a month too short for a date; null until that budget's release is known. */
    val shortMonthsByBudget: StateFlow<Map<String, ShortMonths?>> = budgetRules.asStateFlow()

    /** Budgets this device has open with their Actual encryption key, kept current as budgets open and close. */
    val budgetsOpenWithKey: StateFlow<Set<String>> = keyedBudgets.asStateFlow()

    val isAuthenticated: Boolean get() = server?.token != null

    /** How much this server's extension sync stores per budget, once known; null when unknown or it doesn't say. */
    val extensionBudgetBytes: Long? get() = extension?.budgetBytes

    /** Whether this server's extension sync can start planning sync over, once known; null while unknown. */
    val extensionKeyReset: Boolean? get() = extension?.planningKeyReset

    val currentServerUrl: String? get() = serverUrl

    val activeServerUrl: String? get() = verifiedLocalServerUrl ?: serverUrl

    val isUsingLocalServer: Boolean get() = verifiedLocalServerUrl != null

    /** The signed-in server's own address on the home network or VPN; another server never inherits it. */
    val localServerAddress: String? get() = localServerUrl

    override fun close() {
        copiesClosed.update { it + 1 }
        openBudgets.values.forEach { runCatching { it.closeNow() } }
        openBudgets.clear()
        openBudgetsChanged()
        headerHttp?.close()
        if (baseHttp.isInitialized()) http.close()
    }
}

/** Foreground and background clients download, replace and retire the same budget files, so they share one lock. */
private val processBudgetMutex = Mutex()

/** How often each budget's copy was removed or set aside, by any client, so one still opening it doesn't bring it back. */
private val processCopiesRemoved = MutableStateFlow<Map<String, Int>>(emptyMap())

private val processKeyWork = BudgetKeyWork()
