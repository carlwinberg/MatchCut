package com.swordstream.matchcut.protocol

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okio.ByteString.Companion.decodeBase64
import okio.ByteString.Companion.encodeUtf8
import okio.ByteString.Companion.toByteString

// Anonymous device-key identity (MCG-10 / MCG-62). The public key IS the pseudonymous
// handle; there is no account, no profile, no third-party IdP. The client proves
// possession of the device private key with a self-signed assertion; the server
// verifies the signature (MCG-63) and derives the same handle from the public key.

/** The signed claims of a device assertion. */
@Serializable
data class DeviceAssertionPayload(
    /** base64url of the X.509 SubjectPublicKeyInfo (the device EC public key). */
    val pk: String,
    /** issued-at, epoch millis — the server bounds its freshness to limit replay. */
    val iat: Long,
    /**
     * Unique per assertion (a nonce). The server records each accepted [jti] and
     * rejects a repeat within the freshness window, so a captured assertion is
     * single-use and can't be replayed (MCG-77). Required: a token without one
     * fails to parse and is rejected.
     */
    val jti: String,
    /**
     * Intended audience — pins the assertion to the score service so a token signed
     * for another purpose can't be presented here (MCG-77). The server accepts only
     * [DeviceAssertion.AUDIENCE].
     */
    val aud: String,
)

/**
 * The self-signed bearer credential. Token form (mini-JWT):
 *   `<base64url(payloadJson)>.<base64url(signature)>`
 * The bytes that get signed are the ASCII of the payload segment, so client and
 * server agree on the signing input without re-serialising JSON.
 */
object DeviceAssertion {
    private val json = Json

    /** The only audience the score service accepts in a device assertion (MCG-77). */
    const val AUDIENCE = "matchcut-score"

    // Padding is stripped from both segments (MCG-86): the token is sent as an HTTP
    // `Authorization: Bearer` credential, and the RFC 6750 bearer `b64token` grammar
    // only permits `=` as trailing padding — a `=` mid-token (the payload segment's
    // padding, before the `.`) makes Ktor's bearer parser reject the whole header
    // (401) before the verifier ever runs. okio's base64Url() pads, so strip it; the
    // decoder (parse) accepts unpadded base64url fine.
    fun encodePayload(payload: DeviceAssertionPayload): String =
        json.encodeToString(DeviceAssertionPayload.serializer(), payload).encodeUtf8().base64Url().trimEnd('=')

    /** The exact bytes the device signs / the server verifies. */
    fun signingInput(encodedPayload: String): ByteArray = encodedPayload.encodeToByteArray()

    fun token(encodedPayload: String, signature: ByteArray): String =
        "$encodedPayload.${signature.toByteString().base64Url().trimEnd('=')}"

    /** Parse a token into its payload + raw signature, or null if malformed. */
    fun parse(token: String): Parsed? {
        val parts = token.split(".")
        if (parts.size != 2 || parts[0].isEmpty() || parts[1].isEmpty()) return null
        val signature = parts[1].decodeBase64() ?: return null
        val payloadJson = parts[0].decodeBase64()?.utf8() ?: return null
        val payload = try {
            json.decodeFromString(DeviceAssertionPayload.serializer(), payloadJson)
        } catch (_: Exception) {
            return null
        }
        return Parsed(encodedPayload = parts[0], payload = payload, signature = signature.toByteArray())
    }

    data class Parsed(
        val encodedPayload: String,
        val payload: DeviceAssertionPayload,
        val signature: ByteArray,
    )
}

/** Decode the base64url public key from a payload back to its X.509 bytes. */
fun DeviceAssertionPayload.publicKeyBytes(): ByteArray? = pk.decodeBase64()?.toByteArray()

/**
 * The stable pseudonymous handle for a device — the public key is the identity.
 * A truncated SHA-256 of the X.509 public key: short and readable, collision-safe
 * at the scale of a weekly board.
 */
fun handleFor(publicKeyBytes: ByteArray): String =
    "mc-" + publicKeyBytes.toByteString().sha256().hex().substring(0, 12)
