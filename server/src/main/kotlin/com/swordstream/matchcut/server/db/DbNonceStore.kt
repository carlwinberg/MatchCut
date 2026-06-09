package com.swordstream.matchcut.server.db

import com.swordstream.matchcut.server.auth.NonceStore
import java.sql.Timestamp
import java.time.Instant
import java.util.concurrent.atomic.AtomicLong
import javax.sql.DataSource

/**
 * Postgres-backed single-use nonce store (MCG-77). A `jti` is claimed with an
 * `INSERT … ON CONFLICT DO NOTHING`: the row inserts on first use (claim succeeds)
 * and conflicts on a replay (claim fails). The atomic upsert also settles the race
 * between two concurrent replays — exactly one INSERT affects a row.
 *
 * The score container is scale-to-zero and can run multiple instances, so this
 * shared store is what actually makes assertions single-use across the fleet (an
 * in-process cache would miss a replay that lands on another instance / after a cold
 * start).
 *
 * Rows are transient — once an assertion is past its freshness window the verifier's
 * iat check rejects it anyway, so the nonce can be forgotten. Expired rows are purged
 * here, throttled to at most once per [purgeIntervalMs] so it costs one extra DELETE
 * every few minutes rather than per request. The table thus only ever holds a few
 * minutes of traffic.
 */
class DbNonceStore(
    private val dataSource: DataSource,
    private val now: () -> Instant = Instant::now,
    private val purgeIntervalMs: Long = 60_000,
) : NonceStore {
    private val lastPurgeMs = AtomicLong(0)

    override fun claim(jti: String, expiresAt: Instant): Boolean {
        maybePurge()
        dataSource.connection.use { c ->
            c.prepareStatement(
                "INSERT INTO used_nonce (jti, expires_at) VALUES (?, ?) ON CONFLICT (jti) DO NOTHING",
            ).use { ps ->
                ps.setString(1, jti)
                ps.setTimestamp(2, Timestamp.from(expiresAt))
                return ps.executeUpdate() == 1
            }
        }
    }

    /** Delete expired rows, but at most once per [purgeIntervalMs] across threads. */
    private fun maybePurge() {
        val nowMs = now().toEpochMilli()
        val last = lastPurgeMs.get()
        if (nowMs - last < purgeIntervalMs) return
        if (!lastPurgeMs.compareAndSet(last, nowMs)) return // another thread is purging
        dataSource.connection.use { c ->
            c.prepareStatement("DELETE FROM used_nonce WHERE expires_at < ?").use { ps ->
                ps.setTimestamp(1, Timestamp.from(now()))
                ps.executeUpdate()
            }
        }
    }
}
