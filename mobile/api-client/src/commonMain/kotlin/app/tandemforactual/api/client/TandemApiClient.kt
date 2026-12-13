package app.tandemforactual.api.client

import app.tandemforactual.data.actual.ActualBudgetEdits
import app.tandemforactual.data.actual.ActualBudgetKey
import app.tandemforactual.data.actual.ActualDatabase
import app.tandemforactual.data.actual.applyBudgetTemplate
import app.tandemforactual.data.actual.closeAccount
import app.tandemforactual.data.actual.copyBudgetMonth
import app.tandemforactual.data.actual.createAccount
import app.tandemforactual.data.actual.createCategory
import app.tandemforactual.data.actual.createCategoryGroup
import app.tandemforactual.data.actual.createPayee
import app.tandemforactual.data.actual.deleteCategory
import app.tandemforactual.data.actual.holdBudgetForNextMonth
import app.tandemforactual.data.actual.manageCategory
import app.tandemforactual.data.actual.manageCategoryGroup
import app.tandemforactual.data.actual.moveAccount
import app.tandemforactual.data.actual.moveMoney
import app.tandemforactual.data.actual.renameAccount
import app.tandemforactual.data.actual.renameCategory
import app.tandemforactual.data.actual.reopenAccount
import app.tandemforactual.data.actual.resetBudgetHold
import app.tandemforactual.data.actual.setBudgetAmount
import app.tandemforactual.data.actual.setBudgetCarryover
import app.tandemforactual.data.actual.setCategoryNote
import app.tandemforactual.data.actual.setOrders
import app.tandemforactual.data.database.ActualBudgetFiles
import app.tandemforactual.data.store.UnlockedWriteLock
import app.tandemforactual.data.store.WriteLock
import io.ktor.client.HttpClient
import kotlin.time.Clock
import kotlin.uuid.Uuid
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put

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
    private val now: () -> Long = { Clock.System.now().toEpochMilliseconds() },
    internal val newId: () -> String = { Uuid.random().toString() },
    internal val writeLock: WriteLock = UnlockedWriteLock,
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
    private val budgetMutex = processBudgetMutex
    private var server: ActualServerClient? = null
    private var serverUrl: String? = null
    private var localServerUrl: String? = null
    private var verifiedLocalServerUrl: String? = null
    internal var savedServerAnswers: JsonArray? = null
    private var device: AuthenticatedDevice? = null
    private val budgetPasswords = mutableMapOf<String, String>()
    private var extension: ExtensionCapabilities? = null
    private var extensionRetryAt = 0L
    private var extensionBackoff = 0L
    private val openBudgets = mutableMapOf<String, ActualDirectBudget>()
    private val keyedBudgets = MutableStateFlow<Set<String>>(emptySet())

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

    /** Sets the server's address on the home network or VPN, held to the same rules as the server address; blank removes it. */
    fun setLocalServerUrl(value: String?) {
        localServerUrl = value?.takeIf { it.isNotBlank() }?.let { parse(it).toString().trimEnd('/') }
        if (verifiedLocalServerUrl != localServerUrl) useServerUrl()
    }

    /**
     * Sends requests to the local address while, within [timeoutMillis], it answers like the server address and then
     * accepts this session's token, and to the server address otherwise. Returns whether the local address is in use.
     */
    suspend fun refreshLocalServer(timeoutMillis: Long = LOCAL_SERVER_CHECK_MILLIS): Boolean {
        val candidate = localServerUrl
        val session = server?.let { client -> client.token?.let { token -> client to token } }
        val main = serverUrl?.takeIf { it != candidate }
        if (candidate == null || session == null || main == null) {
            useServerUrl()
            return false
        }
        return probeLocalServer(candidate, session.first, session.second, main, timeoutMillis)
    }

    private suspend fun probeLocalServer(
        candidate: String,
        client: ActualServerClient,
        token: String,
        main: String,
        timeoutMillis: Long,
    ): Boolean {
        val probe = ActualServerClient(serverHttp, candidate).also { it.token = token }
        val confirmed = withTimeoutOrNull(timeoutMillis) { acceptsSession(main, probe) } == true
        if (localServerUrl != candidate || server !== client) return isUsingLocalServer
        if (confirmed) {
            verifiedLocalServerUrl = candidate
            client.base = candidate
        } else {
            useServerUrl()
        }
        return confirmed
    }

    fun useExternalServerAfterLocalFailure() = useServerUrl()

    private fun useServerUrl() {
        verifiedLocalServerUrl = null
        val url = serverUrl ?: return
        server?.base = url
    }

    fun readServerCapabilities(): ServerCapabilities? = if (isAuthenticated) ServerCapabilities(DIRECT_FEATURES) else null

    suspend fun <T> withExclusiveSession(block: suspend () -> T): T = sessionMutex.withLock { block() }

    fun exportStoredSession(): String? {
        val url = serverUrl
        val token = server?.token
        val current = device
        if (url == null || token == null || current == null) return null
        return buildJsonObject {
            put("serverUrl", url)
            put("token", token)
            put("deviceId", current.deviceId)
            put("principalId", current.principalId)
            put("budgetIds", JsonArray(current.budgetIds.map(::JsonPrimitive)))
            if (customHeaders.isNotEmpty()) put("headers", JsonObject(customHeaders.mapValues { JsonPrimitive(it.value) }))
            savedServerAnswers?.let { put("serverAnswers", it) }
        }.toString()
    }

    suspend fun restoreStoredSession(value: String): AuthenticatedDevice {
        val root =
            runCatching { Json.parseToJsonElement(value).jsonObject }.getOrNull()
                ?: throw TandemApiProtocolException("Stored session is invalid")

        fun text(key: String) =
            (root[key] as? JsonPrimitive)?.contentOrNull ?: throw TandemApiProtocolException("Stored session is invalid")
        val restored =
            AuthenticatedDevice(
                text("deviceId"),
                text("principalId"),
                (root["budgetIds"] as? JsonArray)?.map { (it as JsonPrimitive).content }
                    ?: throw TandemApiProtocolException("Stored session is invalid"),
            )
        return sessionMutex.withLock {
            customHeaders = (root["headers"] as? JsonObject)?.mapValues { (it.value as? JsonPrimitive)?.contentOrNull.orEmpty() }.orEmpty()
            connect(text("serverUrl")).token = text("token")
            savedServerAnswers = root["serverAnswers"] as? JsonArray
            device = restored
            restored
        }
    }

    suspend fun readActualLoginMethods(serverUrl: String): ActualLoginMethods {
        val client = ActualServerClient(serverHttp, parse(serverUrl).toString())
        val status = this.call(serverUrl) { client.status() }
        return ActualLoginMethods(
            apiKeys = client.actualRelease().apiKeys,
            bootstrapped = status.bootstrapped,
            loginMethod = status.loginMethods.firstOrNull { it.active }?.method,
            availableLoginMethods = status.loginMethods.map { ActualLoginMethodOption(it.method, it.displayName ?: it.method, it.active) },
        )
    }

    @Suppress("UNUSED_PARAMETER")
    suspend fun signInWithPassword(
        serverUrl: String,
        password: String,
        deviceName: String,
    ): AuthenticatedDevice =
        sessionMutex.withLock {
            closeBudgets()
            val client = connect(serverUrl)
            call { client.signIn(password) }
            signedIn(serverUrl, client)
        }

    /**
     * Asks Actual for the provider's sign-in page. Actual sends the browser back to the return address with `/openid-cb?token=`
     * appended; the address carries [callbackState] so only a sign-in this device started can complete.
     */
    @Suppress("UNUSED_PARAMETER")
    suspend fun startActualOpenIdSignIn(
        serverUrl: String,
        deviceName: String,
        codeChallenge: String,
        callbackState: String,
    ): String =
        sessionMutex.withLock {
            val client = ActualServerClient(serverHttp, parse(serverUrl).toString())
            this.call(serverUrl) { client.startOpenId("$OPEN_ID_RETURN/$callbackState") }
        }

    /**
     * Signs in with a [token] Actual accepts in place of a password: the session token OpenID sign-in returns, as
     * Actual's own web app uses it, or an API key made in Actual's security settings, which opens only its budgets.
     */
    suspend fun signInWithToken(
        serverUrl: String,
        token: String,
    ): AuthenticatedDevice =
        sessionMutex.withLock {
            closeBudgets()
            val client = connect(serverUrl)
            client.token = token.trim()
            if (!call { client.validate() }) throw TandemApiException("invalid_credentials", HTTP_UNAUTHORIZED)
            signedIn(serverUrl, client)
        }

    private suspend fun signedIn(
        serverUrl: String,
        client: ActualServerClient,
    ): AuthenticatedDevice {
        val budgetIds = call { client.listFiles() }.filter { !it.deleted }.mapNotNull { it.groupId }
        return AuthenticatedDevice(deviceId = newId(), principalId = "actual:${parse(serverUrl).host}", budgetIds = budgetIds)
            .also { device = it }
    }

    suspend fun listBudgets(): List<BudgetCatalogItem> =
        sessionMutex.withLock {
            val client = requireServer()
            call { client.listFiles() }.filter { !it.deleted && !it.groupId.isNullOrBlank() }.map {
                BudgetCatalogItem(it.groupId!!, it.name, it.encryptKeyId != null)
            }
        }

    suspend fun revokeCurrentDevice() = forgetSession()

    suspend fun forgetSession() {
        sessionMutex.withLock {
            closeBudgets()
            server = null
            serverUrl = null
            verifiedLocalServerUrl = null
            device = null
            budgetPasswords.clear()
            forgetExtension()
        }
    }

    /** Opens the device's copy of a budget, downloading it from Actual the first time unless [download] is false. */
    internal suspend fun budget(
        budgetId: String,
        password: String? = null,
        download: Boolean = true,
    ): ActualDirectBudget = withContext(Dispatchers.IO) { openBudget(budgetId, password, download) }

    /** Whether Actual encrypts the device's copy of this budget, or null when the device has no copy. */
    suspend fun storedCopyEncrypted(budgetId: String): Boolean? =
        withContext(Dispatchers.IO) {
            budgetMutex.withLock {
                val files = budgetFiles ?: return@withLock null
                if (files.sealedKeyInfo(budgetId) != null) return@withLock true
                val db = files.open(budgetId) ?: return@withLock null
                try {
                    ActualDirectBudget.storedFileId(db)?.let { ActualDirectBudget.storedKeyInfo(db) != null }
                } finally {
                    db.close()
                }
            }
        }

    private suspend fun openBudget(
        budgetId: String,
        password: String?,
        download: Boolean,
    ): ActualDirectBudget =
        budgetMutex.withLock {
            password?.let { budgetPasswords[budgetId] = it }
            openBudgets[budgetId]?.let { return@withLock it }
            val client = requireServer()
            val files = budgetFiles ?: throw TandemApiException("not_supported")
            val budget =
                reopenStored(client, files, budgetId) ?: run {
                    if (!download) throw TandemApiException("no_device_copy")
                    val file = call { client.budgetFile(budgetId) }
                    call {
                        ActualDirectBudget.download(
                            client,
                            file.fileId,
                            now,
                            newId,
                            expectedGroupId = budgetId,
                            unlock = { info -> unlock(budgetId, info) },
                            installSealed =
                                if (files.canSeal) {
                                    { bytes, key, info ->
                                        files.installSealed(
                                            budgetId,
                                            bytes,
                                            ActualDirectBudget.copyKey(key, budgetId),
                                            ActualDirectBudget.encodeKeyInfo(info),
                                        )
                                    }
                                } else {
                                    null
                                },
                        ) { files.install(budgetId, it) }
                    }
                }
            budget.writeLock = writeLock
            openBudgets[budgetId] = budget
            openBudgetsChanged()
            budget
        }

    /**
     * Opens the device's copy, or null when there's none to open. An encrypted budget's copy is kept encrypted under a
     * key derived from its Actual key.
     */
    private suspend fun reopenStored(
        client: ActualServerClient,
        files: ActualBudgetFiles,
        budgetId: String,
    ): ActualDirectBudget? {
        val stored = files.sealedKeyInfo(budgetId)
        return if (stored != null) reopenSealed(client, files, budgetId, stored) else reopenPlain(client, files, budgetId)
    }

    private suspend fun reopenSealed(
        client: ActualServerClient,
        files: ActualBudgetFiles,
        budgetId: String,
        stored: String,
    ): ActualDirectBudget? {
        val info = ActualDirectBudget.decodeKeyInfo(stored) ?: return null
        val key = unlock(budgetId, info)
        val sealed = runCatching { files.openSealed(budgetId, ActualDirectBudget.copyKey(key, budgetId)) }.getOrNull()
        return sealed?.let(::readableOrClosed)?.let { reopen(client, files, it, budgetId, key) }
    }

    private suspend fun reopenPlain(
        client: ActualServerClient,
        files: ActualBudgetFiles,
        budgetId: String,
    ): ActualDirectBudget? {
        val existing = files.open(budgetId) ?: return null
        val info = ActualDirectBudget.storedKeyInfo(existing)
        val key = info?.let { runCatching { unlock(budgetId, it) }.onFailure { existing.close() }.getOrThrow() }
        return reopen(client, files, existing, budgetId, key)
    }

    private suspend fun reopen(
        client: ActualServerClient,
        files: ActualBudgetFiles,
        db: ActualDatabase,
        budgetId: String,
        key: ActualBudgetKey?,
    ): ActualDirectBudget? {
        val fileId = ActualDirectBudget.storedFileId(db)
        if (fileId == null) {
            db.close()
            files.remove(budgetId)
            return null
        }
        return ActualDirectBudget.reopen(db, client, fileId, budgetId, now, newId, key)
    }

    private fun unlock(
        budgetId: String,
        info: ActualKeyInfo,
    ): ActualBudgetKey = unlockBudgetKey(budgetPasswords, budgetId, info)

    /** Closes and deletes the device's copy of a budget. */
    suspend fun removeBudget(budgetId: String) {
        budgetMutex.withLock {
            openBudgets.remove(budgetId).also { openBudgetsChanged() }?.close()
            budgetFiles?.remove(budgetId)
        }
    }

    /**
     * Planning sync for a budget when this server runs Tandem's extension service, otherwise null. Throws
     * [ExtensionSyncException] while the server can't say whether it does; it asks again after a growing pause.
     */
    suspend fun planningTransport(budgetId: String): ExtensionSyncClient? {
        val url = serverUrl ?: return null
        val known = extension != null || discoverExtension(url)
        return if (known && extension?.planningMessages == true) {
            ExtensionSyncClient({ serverHttp }, url, budgetId) { server?.token }
        } else {
            null
        }
    }

    private suspend fun discoverExtension(url: String): Boolean {
        if (now() < extensionRetryAt) throw ExtensionSyncException(null)
        val answer = ExtensionSyncClient.capabilities(serverHttp, url)
        if (url != serverUrl) return false
        if (answer == null) {
            extensionBackoff = (extensionBackoff * 2).coerceIn(EXTENSION_RETRY_MIN_MILLIS, EXTENSION_RETRY_MAX_MILLIS)
            extensionRetryAt = now() + extensionBackoff
            throw ExtensionSyncException(null)
        }
        extension = answer
        extensionBackoff = 0
        return true
    }

    private fun forgetExtension() {
        extension = null
        extensionRetryAt = 0
        extensionBackoff = 0
    }

    /** The Actual key of an open encrypted budget, used to wrap its planning key. */
    suspend fun budgetSecret(budgetId: String): ByteArray? = budgetMutex.withLock { openBudgets[budgetId]?.keySecret }

    /**
     * How Actual's server encrypts this budget now, against the key this device has it open with. It asks the server,
     * never the device's copy, which can be behind another device's change.
     */
    suspend fun serverEncryption(budgetId: String): ServerBudgetEncryption {
        val file = sessionMutex.withLock { requireServer().let { client -> call { client.budgetFile(budgetId) } } }
        val serverKeyId = file.encryptKeyId ?: return ServerBudgetEncryption.OFF
        val openKeyId = budgetMutex.withLock { openBudgets[budgetId]?.keyId }
        return if (serverKeyId == openKeyId) ServerBudgetEncryption.THIS_KEY else ServerBudgetEncryption.OTHER_KEY
    }

    /** Sets the device's copy aside as a dated backup, for when Actual reset the budget's sync history. */
    suspend fun retireBudget(budgetId: String) {
        budgetMutex.withLock {
            openBudgets.remove(budgetId).also { openBudgetsChanged() }?.close()
            budgetPasswords.remove(budgetId)
            budgetFiles?.retire(budgetId, "reset-${now()}")
        }
    }

    internal suspend fun <T> edit(
        budgetId: String,
        password: String? = null,
        block: (ActualBudgetEdits) -> T,
    ): T {
        val budget = budget(budgetId, password)
        return call { budget.edit(today(), block) }
    }

    @Suppress("UNUSED_PARAMETER")
    suspend fun createBudgetAccount(
        budgetId: String,
        name: String,
        offbudget: Boolean,
        accountGroupId: String?,
        encryptionPassword: String?,
        idempotencyKeyOverride: String? = null,
    ): String = edit(budgetId, encryptionPassword) { it.createAccount(name, offbudget, accountGroupId) }

    @Suppress("UNUSED_PARAMETER")
    suspend fun closeBudgetAccount(
        budgetId: String,
        accountId: String,
        transferAccountId: String?,
        transferCategoryId: String?,
        encryptionPassword: String?,
        idempotencyKeyOverride: String? = null,
    ) = edit(budgetId, encryptionPassword) { it.closeAccount(accountId, transferAccountId, transferCategoryId) }

    @Suppress("UNUSED_PARAMETER")
    suspend fun renameBudgetAccount(
        budgetId: String,
        accountId: String,
        name: String,
        encryptionPassword: String?,
        idempotencyKeyOverride: String? = null,
    ) = edit(budgetId, encryptionPassword) { it.renameAccount(accountId, name) }

    @Suppress("UNUSED_PARAMETER")
    suspend fun reopenBudgetAccount(
        budgetId: String,
        accountId: String,
        encryptionPassword: String?,
        idempotencyKeyOverride: String? = null,
    ) = edit(budgetId, encryptionPassword) { it.reopenAccount(accountId) }

    @Suppress("UNUSED_PARAMETER")
    suspend fun moveBudgetAccount(
        budgetId: String,
        accountId: String,
        targetAccountId: String?,
        encryptionPassword: String?,
        idempotencyKeyOverride: String? = null,
    ) = edit(budgetId, encryptionPassword) { it.moveAccount(accountId, targetAccountId) }

    @Suppress("UNUSED_PARAMETER")
    suspend fun renameBudgetCategory(
        budgetId: String,
        categoryId: String,
        name: String,
        encryptionPassword: String?,
        idempotencyKey: String? = null,
    ) = edit(budgetId, encryptionPassword) { it.renameCategory(categoryId, name) }

    @Suppress("UNUSED_PARAMETER")
    suspend fun setBudgetCategoryNote(
        budgetId: String,
        categoryId: String,
        note: String,
        encryptionPassword: String?,
        idempotencyKey: String? = null,
    ) = edit(budgetId, encryptionPassword) { it.setCategoryNote(categoryId, note) }

    @Suppress("UNUSED_PARAMETER")
    suspend fun createBudgetCategory(
        budgetId: String,
        categoryGroupId: String,
        name: String,
        encryptionPassword: String?,
        idempotencyKey: String? = null,
    ): String = edit(budgetId, encryptionPassword) { it.createCategory(categoryGroupId, name) }

    @Suppress("UNUSED_PARAMETER")
    suspend fun createBudgetCategoryGroup(
        budgetId: String,
        name: String,
        isIncome: Boolean,
        encryptionPassword: String?,
        idempotencyKey: String? = null,
    ): String = edit(budgetId, encryptionPassword) { it.createCategoryGroup(name, isIncome) }

    @Suppress("UNUSED_PARAMETER")
    suspend fun manageBudgetCategoryGroup(
        budgetId: String,
        groupId: String,
        action: String,
        name: String?,
        targetId: String?,
        encryptionPassword: String?,
        idempotencyKey: String? = null,
    ) = edit(budgetId, encryptionPassword) { it.manageCategoryGroup(groupId, action, name, targetId) }

    @Suppress("UNUSED_PARAMETER")
    suspend fun manageBudgetCategory(
        budgetId: String,
        categoryId: String,
        action: String,
        targetId: String?,
        encryptionPassword: String?,
        targetGroupId: String? = null,
        idempotencyKey: String? = null,
    ) = edit(budgetId, encryptionPassword) { it.manageCategory(categoryId, action, targetId, targetGroupId) }

    /** [order] holds optional `categoryGroups`, `categories` and `accounts` lists, each with `baseOrder` and `order`. */
    @Suppress("UNUSED_PARAMETER")
    suspend fun setBudgetOrder(
        budgetId: String,
        order: JsonObject,
        encryptionPassword: String?,
        idempotencyKey: String,
    ) {
        edit(budgetId, encryptionPassword) { it.setOrders(order) }
    }

    @Suppress("UNUSED_PARAMETER")
    suspend fun createBudgetPayee(
        budgetId: String,
        name: String,
        encryptionPassword: String?,
        idempotencyKeyOverride: String? = null,
    ): String = edit(budgetId, encryptionPassword) { it.createPayee(name) }

    @Suppress("UNUSED_PARAMETER")
    suspend fun setBudgetCategoryAmount(
        budgetId: String,
        categoryId: String,
        month: String,
        amountMinor: Long,
        encryptionPassword: String?,
        idempotencyKeyOverride: String? = null,
    ) = edit(budgetId, encryptionPassword) { it.setBudgetAmount(categoryId, month, amountMinor) }

    @Suppress("UNUSED_PARAMETER")
    suspend fun setBudgetCategoryCarryover(
        budgetId: String,
        categoryId: String,
        month: String,
        enabled: Boolean,
        encryptionPassword: String?,
        idempotencyKeyOverride: String? = null,
    ) = edit(budgetId, encryptionPassword) { it.setBudgetCarryover(categoryId, month, enabled) }

    @Suppress("UNUSED_PARAMETER")
    suspend fun copyBudgetMonth(
        budgetId: String,
        month: String,
        encryptionPassword: String?,
        idempotencyKeyOverride: String? = null,
    ) = edit(budgetId, encryptionPassword) { it.copyBudgetMonth(month) }

    @Suppress("UNUSED_PARAMETER")
    suspend fun applyBudgetTemplate(
        budgetId: String,
        month: String,
        assignments: List<Pair<String, Long>>,
        encryptionPassword: String?,
        idempotencyKeyOverride: String? = null,
    ) = edit(budgetId, encryptionPassword) { it.applyBudgetTemplate(month, assignments) }

    @Suppress("UNUSED_PARAMETER")
    suspend fun holdBudgetForNextMonth(
        budgetId: String,
        month: String,
        amountMinor: Long,
        encryptionPassword: String?,
        idempotencyKeyOverride: String? = null,
    ) = edit(budgetId, encryptionPassword) { it.holdBudgetForNextMonth(month, amountMinor) }

    @Suppress("UNUSED_PARAMETER")
    suspend fun resetBudgetHold(
        budgetId: String,
        month: String,
        encryptionPassword: String?,
        idempotencyKeyOverride: String? = null,
    ) = edit(budgetId, encryptionPassword) { it.resetBudgetHold(month) }

    @Suppress("UNUSED_PARAMETER")
    suspend fun moveMoneyBetweenCategories(
        budgetId: String,
        month: String,
        fromCategoryId: String,
        toCategoryId: String,
        amountMinor: Long,
        encryptionPassword: String?,
        idempotencyKeyOverride: String? = null,
    ) = edit(budgetId, encryptionPassword) { it.moveMoney(month, fromCategoryId, toCategoryId, amountMinor) }

    @Suppress("UNUSED_PARAMETER")
    suspend fun deleteBudgetCategory(
        budgetId: String,
        categoryId: String,
        transferCategoryId: String?,
        encryptionPassword: String?,
        idempotencyKey: String? = null,
    ) = edit(budgetId, encryptionPassword) { it.deleteCategory(categoryId, transferCategoryId) }

    private fun parse(serverUrl: String) = parseServerUrl(serverUrl, allowInsecurePrivateNetwork)

    private suspend fun connect(serverUrl: String): ActualServerClient {
        val url = parse(serverUrl).toString().trimEnd('/')
        if (url != this.serverUrl) {
            closeBudgets()
            forgetExtension()
            savedServerAnswers = null
        }
        return ActualServerClient(serverHttp, url).also {
            server = it
            this.serverUrl = url
            verifiedLocalServerUrl = null
        }
    }

    internal fun requireServer(): ActualServerClient = server?.takeIf { it.token != null } ?: throw TandemApiException("sign_in_required")

    private suspend fun closeBudgets() =
        budgetMutex.withLock {
            openBudgets.values.forEach { runCatching { it.close() } }
            openBudgets.clear()
            openBudgetsChanged()
        }

    private fun openBudgetsChanged() {
        keyedBudgets.value = openBudgets.filterValues { it.keySecret != null }.keys.toSet()
    }

    override fun close() {
        openBudgets.values.forEach { runCatching { it.closeNow() } }
        openBudgets.clear()
        openBudgetsChanged()
        headerHttp?.close()
        if (baseHttp.isInitialized()) http.close()
    }
}

/** Foreground and background clients download, replace and retire the same budget files, so they share one lock. */
private val processBudgetMutex = Mutex()

private val DIRECT_FEATURES = setOf("hold-total", "budget-order-merge", "rule-edit")

private const val EXTENSION_RETRY_MIN_MILLIS = 30_000L
private const val EXTENSION_RETRY_MAX_MILLIS = 15 * 60_000L
private const val LOCAL_SERVER_CHECK_MILLIS = 3_000L

private const val HTTP_UNAUTHORIZED = 401

/** The device copy's database when it can still be read, otherwise closed and null. */
private fun readableOrClosed(db: ActualDatabase): ActualDatabase? =
    if (runCatching { db.first("SELECT count(*) AS tables FROM sqlite_master") }.isFailure) {
        runCatching { db.close() }
        null
    } else {
        db
    }

/** Derives the budget key from its password and checks it against Actual's test message. */
private fun unlockBudgetKey(
    budgetPasswords: MutableMap<String, String>,
    budgetId: String,
    info: ActualKeyInfo,
): ActualBudgetKey {
    val password = budgetPasswords[budgetId] ?: throw TandemApiException("budget_password_required")
    val (keyId, test) = keyCheck(info)
    val key = ActualBudgetKey.derive(keyId, password, info.salt.orEmpty())
    if (!key.opens(test)) {
        budgetPasswords.remove(budgetId)
        throw TandemApiException("budget_password_incorrect")
    }
    return key
}

private fun keyCheck(info: ActualKeyInfo): Pair<String, String> {
    val keyId = info.id
    val test = info.test
    if (keyId == null || test == null) throw TandemApiException("encrypted_budget")
    return keyId to test
}

private suspend fun TandemApiClient.acceptsSession(
    main: String,
    probe: ActualServerClient,
): Boolean =
    try {
        withContext(Dispatchers.IO) { answersLikeServer(main, probe.base) && probe.validate() }
    } catch (error: CancellationException) {
        throw error
    } catch (_: Exception) {
        false
    }
