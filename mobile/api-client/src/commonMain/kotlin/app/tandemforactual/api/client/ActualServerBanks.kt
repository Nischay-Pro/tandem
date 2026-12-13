package app.tandemforactual.api.client

import app.tandemforactual.data.actual.LinkedAccount
import app.tandemforactual.data.regions.global.bank.BankInstitution
import app.tandemforactual.data.regions.global.bank.BankProvider
import app.tandemforactual.data.regions.global.bank.BankProviderAccount
import app.tandemforactual.data.regions.global.bank.BankProviders
import app.tandemforactual.data.regions.global.bank.BankRequest
import app.tandemforactual.data.regions.global.bank.BrowserBankProvider
import app.tandemforactual.data.regions.global.bank.BrowserLink
import app.tandemforactual.data.regions.global.bank.BrowserLinkStatus
import io.ktor.client.request.delete
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.Url
import io.ktor.http.contentType
import io.ktor.http.hostWithPortIfSpecified
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put

/** Whether the provider is set up for the budget and whose credentials it uses, through its standard `status` route. */
suspend fun ActualServerClient.bankStatus(
    provider: BankProvider,
    fileId: String,
): BankProviderStatus {
    val data = bankPost(provider.statusRoute, "{}", fileId)
    val configured = (data["configured"] as? JsonPrimitive)?.content == "true"
    val source =
        when (data.serverText("source")) {
            "per-budget-file" -> BankCredentialSource.BUDGET
            "global" -> BankCredentialSource.SERVER
            else -> BankCredentialSource.SERVER.takeIf { configured }
        }
    return BankProviderStatus(configured, source)
}

/** The provider's accounts the budget can see, through its standard `accounts` route. */
suspend fun ActualServerClient.bankAccounts(
    provider: BankProvider,
    fileId: String,
): List<BankProviderAccount> = provider.parseAccounts(bankPost(provider.accountsRoute, "{}", fileId))

/** Stores a bank provider secret for one budget, or for the whole server when [fileId] is null, like Actual's `secret-set`. */
suspend fun ActualServerClient.setSecret(
    name: String,
    value: String,
    fileId: String?,
) {
    json(
        http.post("$base/secret") {
            auth()
            fileId?.let { header("x-actual-file-id", it) }
            contentType(ContentType.Application.Json)
            setBody(
                buildJsonObject {
                    put("name", name)
                    put("value", value)
                }.toString(),
            )
        },
    )
}

suspend fun ActualServerClient.removeSecret(
    name: String,
    fileId: String?,
) {
    json(
        http.delete("$base/secret/$name") {
            auth()
            fileId?.let { header("x-actual-file-id", it) }
        },
    )
}

/** Asks the Actual server for an account's transactions from its bank provider; the server holds the provider secrets. */
suspend fun ActualServerClient.bankTransactions(
    account: LinkedAccount,
    fileId: String,
): JsonObject {
    val provider = BankProviders.forSource(account.source)
    return bankPost(provider.transactionsRoute, provider.transactionsRequest(account).toString(), fileId)
}

/** A country's banks the provider can link, through its bank-list route. */
suspend fun ActualServerClient.bankInstitutions(
    provider: BrowserBankProvider,
    country: String,
): List<BankInstitution> {
    val response = browserPost(provider.institutionsRequest(country))
    val data = response["data"] ?: JsonObject(emptyMap())
    (data as? JsonObject)?.let { failure ->
        failure.serverText("error_code")?.let { throw ActualServerException("bank-sync-${it.lowercase()}") }
        failure.serverText("error")?.let { throw ActualServerException("bank-link-failed") }
    }
    return provider.parseInstitutions(data, country)
}

/** Starts a bank sign-in; the bank sends the person back to this server, which finishes the link. */
suspend fun ActualServerClient.startBankLink(
    provider: BrowserBankProvider,
    institution: BankInstitution,
): BrowserLink {
    val response = browserPost(provider.startRequest(institution, base))
    return provider.parseStart(response) ?: throw ActualServerException(
        (response["data"] as? JsonObject)?.serverText("error_code")?.let { "bank-sync-${it.lowercase()}" } ?: "bank-link-failed",
    )
}

suspend fun ActualServerClient.bankLinkStatus(
    provider: BrowserBankProvider,
    handle: String,
): BrowserLinkStatus = provider.parseStatus(browserPost(provider.statusRequest(handle)), handle)

/** Sends the server's own address as the origin, which GoCardless uses to build the page the bank returns to. */
private suspend fun ActualServerClient.browserPost(request: BankRequest): JsonObject =
    json(
        http.post("$base/${request.route}") {
            auth()
            header("Origin", Url(base).let { "${it.protocol.name}://${it.hostWithPortIfSpecified}" })
            contentType(ContentType.Application.Json)
            setBody(request.body.toString())
        },
    )

private suspend fun ActualServerClient.bankPost(
    route: String,
    body: String,
    fileId: String,
): JsonObject {
    val data =
        json(
            http.post("$base/$route") {
                auth()
                header("x-actual-file-id", fileId)
                contentType(ContentType.Application.Json)
                setBody(body)
            },
        )["data"]?.jsonObject ?: JsonObject(emptyMap())
    (data["error_code"] as? JsonPrimitive)?.let { throw ActualServerException("bank-sync-${it.content.lowercase()}") }
    return data
}
