package com.swordstream.matchcut.protocol

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Pure device-assertion encoding + handle derivation (MCG-62). Crypto interop is MCG-63/65. */
class IdentityTest {

    @Test
    fun handle_is_stable_and_pseudonymous() {
        val pk = byteArrayOf(1, 2, 3, 4, 5)
        val h1 = handleFor(pk)
        val h2 = handleFor(byteArrayOf(1, 2, 3, 4, 5))
        assertEquals(h1, h2, "same key → same handle")
        assertTrue(h1.startsWith("mc-"))
        assertEquals(15, h1.length) // "mc-" + 12 hex
        assertTrue(handleFor(byteArrayOf(9, 9, 9)) != h1, "different key → different handle")
    }

    @Test
    fun token_round_trips_payload_and_signature() {
        val payload = DeviceAssertionPayload(
            pk = "AAECAwQF",
            iat = 1_700_000_000_000,
            jti = "nonce-123",
            aud = DeviceAssertion.AUDIENCE,
        )
        val encoded = DeviceAssertion.encodePayload(payload)
        val signature = byteArrayOf(10, 20, 30, 40)
        val token = DeviceAssertion.token(encoded, signature)

        val parsed = DeviceAssertion.parse(token)!!
        assertEquals(encoded, parsed.encodedPayload)
        assertEquals(payload, parsed.payload)
        assertTrue(signature.contentEquals(parsed.signature))
        // The signing input is the payload segment's ASCII — deterministic for both sides.
        assertTrue(DeviceAssertion.signingInput(encoded).contentEquals(encoded.encodeToByteArray()))
    }

    @Test
    fun malformed_tokens_parse_to_null() {
        assertNull(DeviceAssertion.parse("no-dot"))
        assertNull(DeviceAssertion.parse("only.")) // empty signature
        assertNull(DeviceAssertion.parse(".only")) // empty payload
        assertNull(DeviceAssertion.parse("@@@.@@@")) // bad base64
        assertNull(DeviceAssertion.parse("Zm9v.AAEC")) // payload "foo" isn't valid JSON
    }

    @Test
    fun payload_public_key_decodes_back_to_bytes() {
        val raw = byteArrayOf(1, 2, 3, 4, 5)
        val encodedPk = okio.ByteString.of(*raw).base64Url()
        val payload = DeviceAssertionPayload(pk = encodedPk, iat = 1, jti = "n", aud = DeviceAssertion.AUDIENCE)
        assertTrue(raw.contentEquals(payload.publicKeyBytes()!!))
    }
}
