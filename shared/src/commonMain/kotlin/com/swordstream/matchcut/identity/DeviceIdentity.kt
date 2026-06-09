package com.swordstream.matchcut.identity

import com.swordstream.matchcut.data.TokenProvider
import com.swordstream.matchcut.protocol.DeviceAssertion
import com.swordstream.matchcut.protocol.DeviceAssertionPayload
import com.swordstream.matchcut.protocol.handleFor
import okio.ByteString.Companion.toByteString
import kotlin.random.Random

/**
 * The device's pseudonymous identity (MCG-66): derives the stable handle from the
 * device public key and mints fresh self-signed assertions for the score API. The
 * private key never leaves the [DeviceKeyStore]; there is no account, no PII.
 *
 * Each assertion carries a unique nonce ([nonce]) and the score-service audience so
 * the server can reject replays and off-audience tokens (MCG-77). [nonce] is injected
 * for deterministic tests; the default is a fresh 128-bit random value per mint.
 */
class DeviceIdentity(
    private val keyStore: DeviceKeyStore,
    private val now: () -> Long,
    private val nonce: () -> String = ::randomNonce,
) {
    /** The pseudonymous handle — the public key is the identity. */
    val handle: String get() = handleFor(keyStore.publicKey())

    /** Mint a fresh assertion proving possession of the device private key. */
    fun mintAssertion(): String {
        val pk = keyStore.publicKey().toByteString().base64Url()
        val payload = DeviceAssertionPayload(
            pk = pk,
            iat = now(),
            jti = nonce(),
            aud = DeviceAssertion.AUDIENCE,
        )
        val encoded = DeviceAssertion.encodePayload(payload)
        val signature = keyStore.sign(DeviceAssertion.signingInput(encoded))
        return DeviceAssertion.token(encoded, signature)
    }

    /** A [TokenProvider] that mints a fresh assertion per request. */
    fun asTokenProvider(): TokenProvider = TokenProvider { mintAssertion() }
}

/** A fresh 128-bit random nonce (base64url), unique per assertion. */
private fun randomNonce(): String = Random.nextBytes(16).toByteString().base64Url()
