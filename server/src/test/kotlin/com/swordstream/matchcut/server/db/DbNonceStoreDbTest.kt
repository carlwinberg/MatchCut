package com.swordstream.matchcut.server.db

import com.zaxxer.hikari.HikariDataSource
import java.time.Instant
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.junit.Assume.assumeTrue

/** The single-use nonce store (MCG-77) against a real Postgres. */
class DbNonceStoreDbTest {

    private var ds: HikariDataSource? = null
    @AfterTest fun cleanup() { ds?.close() }

    private fun count(): Int =
        ds!!.connection.use { c ->
            c.createStatement().use { st -> st.executeQuery("SELECT count(*) FROM used_nonce").use { it.next(); it.getInt(1) } }
        }

    @Test
    fun first_claim_wins_and_a_replay_is_rejected() {
        assumeTrue(DbTestSupport.available)
        val dbUrl = DbTestSupport.freshDatabase("mcg_nonce")
        Migrations.migrate(dbUrl, DbTestSupport.user, DbTestSupport.password)
        ds = DbTestSupport.dataSource(dbUrl)
        val now = Instant.parse("2026-06-09T12:00:00Z")
        val store = DbNonceStore(ds!!, now = { now })

        val expiry = now.plusSeconds(300)
        assertTrue(store.claim("jti-a", expiry), "first use is fresh")
        assertFalse(store.claim("jti-a", expiry), "same jti again is a replay")
        assertTrue(store.claim("jti-b", expiry), "a different jti is fresh")
    }

    @Test
    fun expired_nonces_are_purged_and_become_claimable_again() {
        assumeTrue(DbTestSupport.available)
        val dbUrl = DbTestSupport.freshDatabase("mcg_nonce_purge")
        Migrations.migrate(dbUrl, DbTestSupport.user, DbTestSupport.password)
        ds = DbTestSupport.dataSource(dbUrl)

        val clock = arrayOf(Instant.parse("2026-06-09T12:00:00Z"))
        val store = DbNonceStore(ds!!, now = { clock[0] }, purgeIntervalMs = 1_000)

        assertTrue(store.claim("jti-a", clock[0].plusSeconds(300)))
        assertFalse(store.claim("jti-a", clock[0].plusSeconds(300)), "replay before expiry is rejected")

        // Advance past jti-a's expiry and the purge throttle; the next claim purges it.
        clock[0] = clock[0].plusSeconds(600)
        assertTrue(store.claim("jti-b", clock[0].plusSeconds(300)), "triggers purge of the expired jti-a")
        assertTrue(count() <= 2)
        assertTrue(store.claim("jti-a", clock[0].plusSeconds(300)), "jti-a was purged, so it is claimable again")
    }
}
