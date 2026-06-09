package com.swordstream.matchcut.identity

import com.swordstream.matchcut.protocol.DeviceAssertion
import com.swordstream.matchcut.protocol.DeviceAssertionPayload
import com.swordstream.matchcut.protocol.handleFor
import com.swordstream.matchcut.protocol.publicKeyBytes
import java.security.KeyFactory
import java.security.Signature
import java.security.spec.X509EncodedKeySpec
import java.util.Base64
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Proves the device key produces signatures the SERVER's JDK verifier accepts
 * (MCG-63 does exactly this `SHA256withECDSA` + X.509 verify), and that the full
 * MCG-66 mint path yields a self-consistent assertion. Uses the software key store
 * (the Android Keystore one needs a device); the crypto scheme is identical.
 */
class DeviceKeyStoreInteropTest {

    private val store = JvmDeviceKeyStore()

    private fun verify(publicKeyX509: ByteArray, data: ByteArray, signature: ByteArray): Boolean {
        val key = KeyFactory.getInstance("EC").generatePublic(X509EncodedKeySpec(publicKeyX509))
        return Signature.getInstance("SHA256withECDSA").run { initVerify(key); update(data); verify(signature) }
    }

    @Test
    fun signs_a_verifiable_ecdsa_signature() {
        val data = "match-cut".encodeToByteArray()
        assertTrue(verify(store.publicKey(), data, store.sign(data)))
    }

    @Test
    fun minted_device_assertion_verifies_like_the_server_does() {
        // Build the assertion exactly as the client will (MCG-66).
        val pk = Base64.getUrlEncoder().encodeToString(store.publicKey())
        val encoded = DeviceAssertion.encodePayload(
            DeviceAssertionPayload(pk = pk, iat = 1_700_000_000_000, jti = "interop-nonce", aud = DeviceAssertion.AUDIENCE),
        )
        val signature = store.sign(DeviceAssertion.signingInput(encoded))
        val token = DeviceAssertion.token(encoded, signature)

        // Server-side: parse, verify the signature over the signing input, derive the handle.
        val parsed = DeviceAssertion.parse(token)!!
        val pubkey = parsed.payload.publicKeyBytes()!!
        assertTrue(verify(pubkey, DeviceAssertion.signingInput(parsed.encodedPayload), parsed.signature))
        assertEquals(handleFor(store.publicKey()), handleFor(pubkey))
    }
}
