@file:UseSerializers(Base64Bytes::class)

package app.tandemforactual.watch.link

import app.tandemforactual.watch.WatchQuickAdd
import app.tandemforactual.watch.WatchQuickAddResult
import app.tandemforactual.watch.WatchSummary
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.UseSerializers

@Serializable
internal sealed interface LinkMessage

@Serializable
internal enum class ErrorCode(
    val failure: LinkFailure,
) {
    @SerialName("unknown_link")
    UNKNOWN_LINK(LinkFailure.UNKNOWN_LINK),

    @SerialName("update_phone")
    UPDATE_PHONE(LinkFailure.UPDATE_PHONE),

    @SerialName("update_watch")
    UPDATE_WATCH(LinkFailure.UPDATE_WATCH),

    @SerialName("busy")
    BUSY(LinkFailure.BUSY),
}

@Serializable
@SerialName("pair_hello")
internal class PairHello(
    @SerialName("v") val versions: List<Int>,
    @SerialName("c") val commit: ByteArray,
    @SerialName("m") val method: PairingMethod,
    @SerialName("q") val kemKey: ByteArray,
) : LinkMessage {
    init {
        require(isVersionList(versions) && commit.size == SHA256_BYTES && kemKey.size == KEM_PUBLIC_KEY_BYTES)
    }
}

@Serializable
@SerialName("pair_key")
internal class PairKey(
    @SerialName("v") val version: Int,
    @SerialName("k") val key: ByteArray,
    @SerialName("n") val nonce: ByteArray,
    @SerialName("l") val linkId: String,
    @SerialName("e") val ciphertext: ByteArray,
) : LinkMessage {
    init {
        require(isPublicPoint(key) && nonce.size == NONCE_BYTES && isLinkId(linkId) && ciphertext.size == KEM_CIPHERTEXT_BYTES)
    }
}

@Serializable
@SerialName("pair_reveal")
internal class PairReveal(
    @SerialName("k") val key: ByteArray,
    @SerialName("n") val nonce: ByteArray,
) : LinkMessage {
    init {
        require(isPublicPoint(key) && nonce.size == NONCE_BYTES)
    }
}

@Serializable
@SerialName("pake_1")
internal class PakeRound1(
    @SerialName("x1") val gx1: ByteArray,
    @SerialName("x2") val gx2: ByteArray,
    @SerialName("v1") val gv1: ByteArray,
    @SerialName("r1") val r1: ByteArray,
    @SerialName("v2") val gv2: ByteArray,
    @SerialName("r2") val r2: ByteArray,
) : LinkMessage {
    init {
        require(isPakeNumbers(gx1, gx2, gv1, r1, gv2, r2))
    }
}

@Serializable
@SerialName("pake_2")
internal class PakeRound2(
    @SerialName("a") val a: ByteArray,
    @SerialName("v") val gv: ByteArray,
    @SerialName("r") val r: ByteArray,
) : LinkMessage {
    init {
        require(isPakeNumbers(a, gv, r))
    }
}

@Serializable
@SerialName("pair_confirm")
internal class PairConfirm(
    @SerialName("m") val mac: ByteArray,
) : LinkMessage

@Serializable
@SerialName("hello")
internal class Hello(
    @SerialName("v") val versions: List<Int>,
    @SerialName("l") val linkId: String,
    @SerialName("n") val nonce: ByteArray,
    @SerialName("k") val key: ByteArray,
    @SerialName("q") val kemKey: ByteArray,
) : LinkMessage {
    init {
        require(
            isVersionList(versions) && isLinkId(linkId) && nonce.size == NONCE_BYTES && isPublicPoint(key) &&
                kemKey.size == KEM_PUBLIC_KEY_BYTES,
        )
    }
}

@Serializable
@SerialName("hello_reply")
internal class HelloReply(
    @SerialName("v") val version: Int,
    @SerialName("n") val nonce: ByteArray,
    @SerialName("k") val key: ByteArray,
    @SerialName("e") val ciphertext: ByteArray,
    @SerialName("m") val mac: ByteArray,
) : LinkMessage {
    init {
        require(nonce.size == NONCE_BYTES && isPublicPoint(key) && ciphertext.size == KEM_CIPHERTEXT_BYTES)
    }
}

@Serializable
@SerialName("finished")
internal class Finished(
    @SerialName("m") val mac: ByteArray,
) : LinkMessage

@Serializable
@SerialName("error")
internal class LinkError(
    @SerialName("c") val code: ErrorCode,
) : LinkMessage

@Serializable
@SerialName("summary_request")
internal class SummaryRequest(
    @SerialName("h") val since: ByteArray?,
) : LinkMessage

@Serializable
@SerialName("quick_add")
internal class QuickAdd(
    @SerialName("e") val entry: WatchQuickAdd,
) : LinkMessage

@Serializable
@SerialName("subscribe")
internal class Subscribe(
    @SerialName("h") val since: ByteArray?,
) : LinkMessage

@Serializable
@SerialName("ping")
internal object Ping : LinkMessage

@Serializable
@SerialName("unlink")
internal object Unlink : LinkMessage

@Serializable
@SerialName("summary")
internal class Summary(
    @SerialName("s") val summary: WatchSummary?,
    @SerialName("h") val tag: ByteArray,
) : LinkMessage

@Serializable
@SerialName("not_modified")
internal object NotModified : LinkMessage

@Serializable
@SerialName("quick_add_result")
internal class QuickAddResult(
    @SerialName("r") val result: WatchQuickAddResult,
) : LinkMessage

@Serializable
@SerialName("pong")
internal object Pong : LinkMessage
