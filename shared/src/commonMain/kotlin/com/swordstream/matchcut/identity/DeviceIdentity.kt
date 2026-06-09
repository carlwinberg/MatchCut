package com.swordstream.matchcut.identity

import com.swordstream.matchcut.data.TokenProvider
import com.swordstream.matchcut.protocol.DeviceAssertion
import com.swordstream.matchcut.protocol.DeviceAssertionPayload
import com.swordstream.matchcut.protocol.handleFor
import okio.ByteString.Companion.toByteString

/**
 * The device's pseudonymous identity (MCG-66): derives the stable handle from the
 * device public key and mints fresh self-signed assertions for the score API. The
 * private key never leaves the [DeviceKeyStore]; there is no account, no PII.
 */
class DeviceIdentity(
    private val keyStore: DeviceKeyStore,
    private val now: () -> Long,
) {
    /** The pseudonymous handle — the public key is the identity. */
    val handle: String get() = handleFor(keyStore.publicKey())

    /** Mint a fresh assertion proving possession of the device private key. */
    fun mintAssertion(): String {
        val pk = keyStore.publicKey().toByteString().base64Url()
        val encoded = DeviceAssertion.encodePayload(DeviceAssertionPayload(pk = pk, iat = now()))
        val signature = keyStore.sign(DeviceAssertion.signingInput(encoded))
        return DeviceAssertion.token(encoded, signature)
    }

    /** A [TokenProvider] that mints a fresh assertion per request. */
    fun asTokenProvider(): TokenProvider = TokenProvider { mintAssertion() }
}
