package com.swordstream.matchcut.server.auth

import com.swordstream.matchcut.protocol.DeviceAssertion
import com.swordstream.matchcut.protocol.DeviceAssertionPayload
import com.swordstream.matchcut.protocol.handleFor
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.Signature
import java.time.Duration
import java.time.Instant
import java.util.Base64
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

/**
 * Device-key auth verification (MCG-63) — mints assertions with a software EC key
 * the same way the client will (MCG-65) and checks accept/reject paths.
 */
class DeviceKeyVerifierTest {

    private val now = Instant.parse("2026-06-09T12:00:00Z")
    private val verifier = DeviceKeyVerifier(
        maxAge = Duration.ofMinutes(5),
        maxSkew = Duration.ofMinutes(1),
        now = { now },
    )

    private fun ecKeyPair(): KeyPair =
        KeyPairGenerator.getInstance("EC").apply { initialize(256) }.generateKeyPair()

    private fun mintToken(
        kp: KeyPair,
        iat: Instant,
        jti: String = UUID.randomUUID().toString(),
        aud: String = DeviceAssertion.AUDIENCE,
    ): String {
        val pk = Base64.getUrlEncoder().encodeToString(kp.public.encoded)
        val encoded = DeviceAssertion.encodePayload(
            DeviceAssertionPayload(pk = pk, iat = iat.toEpochMilli(), jti = jti, aud = aud),
        )
        val sig = Signature.getInstance("SHA256withECDSA").run {
            initSign(kp.private); update(DeviceAssertion.signingInput(encoded)); sign()
        }
        return DeviceAssertion.token(encoded, sig)
    }

    @Test
    fun valid_assertion_yields_the_derived_handle() {
        val kp = ecKeyPair()
        val principal = verifier.verify(mintToken(kp, now))
        assertEquals(handleFor(kp.public.encoded), principal?.handle)
    }

    @Test
    fun null_or_malformed_token_is_rejected() {
        assertNull(verifier.verify(null))
        assertNull(verifier.verify("garbage"))
        assertNull(verifier.verify("a.b.c"))
    }

    @Test
    fun tampered_payload_is_rejected() {
        val kp = ecKeyPair()
        val token = mintToken(kp, now)
        // Flip a character in the payload segment → signature no longer matches.
        val (payloadSeg, sigSeg) = token.split(".")
        val mutated = payloadSeg.dropLast(1) + (if (payloadSeg.last() == 'A') 'B' else 'A')
        assertNull(verifier.verify("$mutated.$sigSeg"))
    }

    @Test
    fun signature_from_a_different_key_is_rejected() {
        val signer = ecKeyPair()
        val other = ecKeyPair()
        // Payload advertises `other`'s public key, but the signature is `signer`'s.
        val pk = Base64.getUrlEncoder().encodeToString(other.public.encoded)
        val encoded = DeviceAssertion.encodePayload(
            DeviceAssertionPayload(pk = pk, iat = now.toEpochMilli(), jti = "n", aud = DeviceAssertion.AUDIENCE),
        )
        val sig = Signature.getInstance("SHA256withECDSA").run {
            initSign(signer.private); update(DeviceAssertion.signingInput(encoded)); sign()
        }
        assertNull(verifier.verify(DeviceAssertion.token(encoded, sig)))
    }

    @Test
    fun replayed_assertion_is_rejected() {
        val kp = ecKeyPair()
        val token = mintToken(kp, now) // a fixed token (single jti)
        assertNotNull(verifier.verify(token), "first presentation is accepted")
        assertNull(verifier.verify(token), "the same assertion presented again is a replay")
    }

    @Test
    fun wrong_audience_is_rejected() {
        val kp = ecKeyPair()
        assertNull(verifier.verify(mintToken(kp, now, aud = "some-other-service")))
    }

    @Test
    fun stale_or_future_assertions_are_rejected() {
        val kp = ecKeyPair()
        assertNull(verifier.verify(mintToken(kp, now.minus(Duration.ofMinutes(10))))) // stale
        assertNull(verifier.verify(mintToken(kp, now.plus(Duration.ofMinutes(5)))))   // future
        // Within tolerance is fine.
        assertEquals(
            handleFor(kp.public.encoded),
            verifier.verify(mintToken(kp, now.minus(Duration.ofMinutes(2))))?.handle,
        )
    }
}
