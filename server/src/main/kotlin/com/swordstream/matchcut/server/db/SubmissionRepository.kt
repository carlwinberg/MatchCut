package com.swordstream.matchcut.server.db

import java.sql.Connection
import java.sql.Timestamp
import java.time.Instant
import javax.sql.DataSource

/**
 * Persistence for re-scored submissions and the leaderboard projection (MCG-58).
 * Plain JDBC; one submission per (handle, pack, version) — a re-submit replaces.
 *
 * The submit write-path runs through [recordScoredSubmission], which does the audit
 * write, the board projection, and the rank read in a SINGLE transaction on ONE
 * connection (MCG-73), so a crash can't leave the audit row and the board diverged
 * and the returned rank is consistent with the write. The individual public methods
 * remain for other callers (e.g. tests) and each run in their own transaction.
 */
class SubmissionRepository(private val dataSource: DataSource) {

    /** Run [block] on one connection inside a transaction; commit on success, roll back on failure. */
    private fun <T> inTx(block: (Connection) -> T): T = dataSource.connection.use { c ->
        val previousAutoCommit = c.autoCommit
        c.autoCommit = false
        try {
            val result = block(c)
            c.commit()
            result
        } catch (e: Throwable) {
            c.rollback()
            throw e
        } finally {
            c.autoCommit = previousAutoCommit
        }
    }

    /**
     * Record a scored submission atomically (MCG-73): the audit row, the leaderboard
     * projection (joined for a clean run, removed for a withheld one), and the rank
     * read all run in one transaction.
     *
     * @param flagReason null for a clean run (joins the board), non-null when the
     *   integrity layer (MCG-60) withholds it.
     * @return the submitter's rank, or [rankWhenWithheld] when withheld.
     */
    fun recordScoredSubmission(
        handle: String,
        packId: String,
        packVersion: Int,
        answersJson: String,
        serverScore: Int,
        totalElapsedMs: Long,
        submittedAt: Instant,
        flagReason: String?,
        rankWhenWithheld: Int,
    ): Int = inTx { c ->
        upsertSubmission(c, handle, packId, packVersion, answersJson, serverScore, submittedAt, flagReason != null, flagReason)
        if (flagReason == null) {
            upsertLeaderboardEntry(c, packId, packVersion, handle, serverScore, totalElapsedMs, submittedAt)
            rankOf(c, packId, packVersion, serverScore, totalElapsedMs)
        } else {
            deleteLeaderboardEntry(c, packId, packVersion, handle)
            rankWhenWithheld
        }
    }

    /**
     * Upsert the audit row. [answersJson] is bound through an explicit `CAST(? AS
     * jsonb)` — the Postgres write-path type gotcha: a String bound straight to a
     * jsonb column is rejected, so the cast is mandatory.
     */
    fun upsertSubmission(
        handle: String,
        packId: String,
        packVersion: Int,
        answersJson: String,
        serverScore: Int,
        submittedAt: Instant,
        flagged: Boolean = false,
        flagReason: String? = null,
    ) = inTx { c -> upsertSubmission(c, handle, packId, packVersion, answersJson, serverScore, submittedAt, flagged, flagReason) }

    /** Upsert the player's standing in the weekly projection (score + tiebreak time). */
    fun upsertLeaderboardEntry(
        packId: String,
        packVersion: Int,
        handle: String,
        score: Int,
        totalElapsedMs: Long,
        updatedAt: Instant,
    ) = inTx { c -> upsertLeaderboardEntry(c, packId, packVersion, handle, score, totalElapsedMs, updatedAt) }

    /** Remove the player's standing from the weekly board (used by the integrity layer, MCG-60). */
    fun deleteLeaderboardEntry(packId: String, packVersion: Int, handle: String) =
        inTx { c -> deleteLeaderboardEntry(c, packId, packVersion, handle) }

    /**
     * The 1-based rank of (score, totalElapsedMs) on the weekly board = the number
     * of strictly-better standings + 1. Better = higher score, or equal score with a
     * faster total time. Index-served by `leaderboard_rank_idx`.
     */
    fun rankOf(packId: String, packVersion: Int, score: Int, totalElapsedMs: Long): Int =
        inTx { c -> rankOf(c, packId, packVersion, score, totalElapsedMs) }

    // --- connection-bound implementations (composed inside one transaction above) ---

    private fun upsertSubmission(
        c: Connection,
        handle: String,
        packId: String,
        packVersion: Int,
        answersJson: String,
        serverScore: Int,
        submittedAt: Instant,
        flagged: Boolean,
        flagReason: String?,
    ) {
        val sql = """
            INSERT INTO submission (handle, pack_id, pack_version, answers, server_score, submitted_at, flagged, flag_reason)
            VALUES (?, ?, ?, CAST(? AS jsonb), ?, ?, ?, ?)
            ON CONFLICT (handle, pack_id, pack_version)
            DO UPDATE SET answers = EXCLUDED.answers,
                          server_score = EXCLUDED.server_score,
                          submitted_at = EXCLUDED.submitted_at,
                          flagged = EXCLUDED.flagged,
                          flag_reason = EXCLUDED.flag_reason
        """.trimIndent()
        c.prepareStatement(sql).use { ps ->
            ps.setString(1, handle)
            ps.setString(2, packId)
            ps.setInt(3, packVersion)
            ps.setString(4, answersJson)
            ps.setInt(5, serverScore)
            ps.setTimestamp(6, Timestamp.from(submittedAt))
            ps.setBoolean(7, flagged)
            ps.setString(8, flagReason)
            ps.executeUpdate()
        }
    }

    private fun upsertLeaderboardEntry(
        c: Connection,
        packId: String,
        packVersion: Int,
        handle: String,
        score: Int,
        totalElapsedMs: Long,
        updatedAt: Instant,
    ) {
        val sql = """
            INSERT INTO leaderboard_entry (pack_id, pack_version, handle, score, total_elapsed_ms, updated_at)
            VALUES (?, ?, ?, ?, ?, ?)
            ON CONFLICT (pack_id, pack_version, handle)
            DO UPDATE SET score = EXCLUDED.score,
                          total_elapsed_ms = EXCLUDED.total_elapsed_ms,
                          updated_at = EXCLUDED.updated_at
        """.trimIndent()
        c.prepareStatement(sql).use { ps ->
            ps.setString(1, packId)
            ps.setInt(2, packVersion)
            ps.setString(3, handle)
            ps.setInt(4, score)
            ps.setLong(5, totalElapsedMs)
            ps.setTimestamp(6, Timestamp.from(updatedAt))
            ps.executeUpdate()
        }
    }

    private fun deleteLeaderboardEntry(c: Connection, packId: String, packVersion: Int, handle: String) {
        c.prepareStatement(
            "DELETE FROM leaderboard_entry WHERE pack_id = ? AND pack_version = ? AND handle = ?",
        ).use { ps ->
            ps.setString(1, packId)
            ps.setInt(2, packVersion)
            ps.setString(3, handle)
            ps.executeUpdate()
        }
    }

    private fun rankOf(c: Connection, packId: String, packVersion: Int, score: Int, totalElapsedMs: Long): Int {
        val sql = """
            SELECT count(*) + 1 AS rank
            FROM leaderboard_entry
            WHERE pack_id = ? AND pack_version = ?
              AND (score > ? OR (score = ? AND total_elapsed_ms < ?))
        """.trimIndent()
        c.prepareStatement(sql).use { ps ->
            ps.setString(1, packId)
            ps.setInt(2, packVersion)
            ps.setInt(3, score)
            ps.setInt(4, score)
            ps.setLong(5, totalElapsedMs)
            ps.executeQuery().use { rs ->
                rs.next()
                return rs.getInt("rank")
            }
        }
    }
}
