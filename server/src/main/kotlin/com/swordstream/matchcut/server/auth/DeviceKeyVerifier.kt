package com.swordstream.matchcut.server.auth

import com.swordstream.matchcut.protocol.DeviceAssertion
import com.swordstream.matchcut.protocol.handleFor
import com.swordstream.matchcut.protocol.publicKeyBytes
import java.security.KeyFactory
import java.security.Signature
import java.security.spec.X509EncodedKeySpec
import java.time.Duration
import java.time.Instant

/**
 * Verifies a device-key assertion (MCG-63), filling the `ScoreAuthVerifier` seam
 * left by MCG-54. The credential carries the public key, the signature proves
 * possession of the private key, and the handle is derived from the public key — no
 * DB lookup to *authenticate*.
 *
 * Accepts iff: the token parses, its [aud][com.swordstream.matchcut.protocol.DeviceAssertionPayload.aud]
 * is this service's audience, the ECDSA (P-256 / SHA256withECDSA) signature over the
 * payload segment verifies under the embedded public key, the issued-at is fresh
 * (within [maxAge] in the past, [maxSkew] in the future), AND the assertion's `jti`
 * is unused — claimed via [nonces] so a captured assertion is single-use and cannot
 * be replayed within the freshness window (MCG-77).
 *
 * The default [nonces] is in-process; the production wiring injects the Postgres
 * store so the single-use guarantee holds across the scale-to-zero / multi-instance
 * fleet.
 */
class DeviceKeyVerifier(
    private val maxAge: Duration = Duration.ofMinutes(5),
    private val maxSkew: Duration = Duration.ofMinutes(1),
    private val now: () -> Instant = Instant::now,
    private val nonces: NonceStore = InMemoryNonceStore(now),
) : ScoreAuthVerifier {

    override fun verify(token: String?): ScorePrincipal? {
        val parsed = DeviceAssertion.parse(token ?: return null) ?: return null
        if (parsed.payload.aud != DeviceAssertion.AUDIENCE) return null
        val publicKey = parsed.payload.publicKeyBytes() ?: return null

        val issuedAt = Instant.ofEpochMilli(parsed.payload.iat)
        val current = now()
        if (issuedAt.isAfter(current.plus(maxSkew))) return null   // too far in the future
        if (issuedAt.isBefore(current.minus(maxAge))) return null  // stale

        val signedBytes = DeviceAssertion.signingInput(parsed.encodedPayload)
        if (!verifySignature(publicKey, signedBytes, parsed.signature)) return null

        // Claim the nonce only after the signature is proven, so only validly-signed
        // assertions touch the store; a replayed jti loses the claim and is rejected.
        if (!nonces.claim(parsed.payload.jti, issuedAt.plus(maxAge))) return null

        return ScorePrincipal(handle = handleFor(publicKey), publicKey = publicKey)
    }

    private fun verifySignature(publicKeyX509: ByteArray, data: ByteArray, signature: ByteArray): Boolean =
        try {
            val key = KeyFactory.getInstance("EC").generatePublic(X509EncodedKeySpec(publicKeyX509))
            Signature.getInstance("SHA256withECDSA").run {
                initVerify(key)
                update(data)
                verify(signature)
            }
        } catch (_: Exception) {
            false
        }
}
