package com.swordstream.matchcut.server.auth

import java.time.Instant
import java.util.concurrent.ConcurrentHashMap

/**
 * Single-use record for device-assertion nonces (MCG-77). The verifier claims a
 * `jti` after proving the signature; a repeat within the freshness window is a
 * replay and is rejected.
 */
fun interface NonceStore {
    /**
     * Atomically claim [jti], remembering it until [expiresAt]. Returns true on the
     * first use (the assertion is fresh) and false if [jti] was already claimed (a
     * replay). Must be safe under concurrent claims of the same [jti] — exactly one
     * caller may win.
     */
    fun claim(jti: String, expiresAt: Instant): Boolean
}

/**
 * In-process [NonceStore] — the verifier's default and the unit-test store. Fine for
 * a single instance; the production wiring uses the Postgres-backed store so the
 * single-use guarantee holds across instances and cold starts (the score container
 * is scale-to-zero / multi-instance). Expired entries are pruned opportunistically.
 */
class InMemoryNonceStore(private val now: () -> Instant = Instant::now) : NonceStore {
    private val seen = ConcurrentHashMap<String, Instant>()

    override fun claim(jti: String, expiresAt: Instant): Boolean {
        val t = now()
        seen.values.removeIf { it.isBefore(t) }
        return seen.putIfAbsent(jti, expiresAt) == null
    }
}
