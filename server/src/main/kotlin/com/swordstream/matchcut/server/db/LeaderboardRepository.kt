package com.swordstream.matchcut.server.db

import com.swordstream.matchcut.protocol.LeaderboardEntry
import javax.sql.DataSource

/**
 * Reads of the weekly leaderboard projection (MCG-59). Ordering — score DESC then
 * fastest total time — is served by `leaderboard_rank_idx`.
 */
class LeaderboardRepository(private val dataSource: DataSource) {

    /** Top [limit] standings for the week, ranked 1..N. The display name (MCG-91) is
     *  joined from the identity registry; null when the player hasn't set one. */
    fun top(packId: String, packVersion: Int, limit: Int): List<LeaderboardEntry> {
        // Rank via SQL RANK() — "strictly-better count + 1", so tied (score, time)
        // players share a rank, matching [standing]/SubmissionRepository.rankOf (MCG-72).
        // (A sequential row counter handed ties distinct ranks, disagreeing with those.)
        // The window is the whole week's board (no PARTITION), computed before LIMIT;
        // handle is the final ORDER BY tiebreak so the returned ordering is total + stable.
        val sql = """
            SELECT le.handle, le.score, i.display_name,
                   RANK() OVER (ORDER BY le.score DESC, le.total_elapsed_ms ASC) AS rank
            FROM leaderboard_entry le
            LEFT JOIN identity i ON i.handle = le.handle
            WHERE le.pack_id = ? AND le.pack_version = ?
            ORDER BY le.score DESC, le.total_elapsed_ms ASC, le.handle ASC
            LIMIT ?
        """.trimIndent()
        dataSource.connection.use { c ->
            c.prepareStatement(sql).use { ps ->
                ps.setString(1, packId)
                ps.setInt(2, packVersion)
                ps.setInt(3, limit)
                ps.executeQuery().use { rs ->
                    val out = ArrayList<LeaderboardEntry>(limit)
                    while (rs.next()) {
                        out += LeaderboardEntry(
                            rank = rs.getInt("rank"),
                            handle = rs.getString("handle"),
                            score = rs.getInt("score"),
                            displayName = rs.getString("display_name"),
                        )
                    }
                    return out
                }
            }
        }
    }

    /**
     * The caller's own standing (rank + score), or null if they haven't submitted.
     * Rank = strictly-better count + 1 (same ordering as [top]).
     */
    fun standing(packId: String, packVersion: Int, handle: String): LeaderboardEntry? {
        dataSource.connection.use { c ->
            val mine = c.prepareStatement(
                """
                SELECT le.score, le.total_elapsed_ms, i.display_name
                FROM leaderboard_entry le
                LEFT JOIN identity i ON i.handle = le.handle
                WHERE le.pack_id=? AND le.pack_version=? AND le.handle=?
                """.trimIndent(),
            ).use { ps ->
                ps.setString(1, packId); ps.setInt(2, packVersion); ps.setString(3, handle)
                ps.executeQuery().use { rs ->
                    if (!rs.next()) return null
                    Triple(rs.getInt("score"), rs.getLong("total_elapsed_ms"), rs.getString("display_name"))
                }
            }
            val (score, elapsed, displayName) = mine
            val rank = c.prepareStatement(
                """
                SELECT count(*) + 1 AS rank FROM leaderboard_entry
                WHERE pack_id = ? AND pack_version = ?
                  AND (score > ? OR (score = ? AND total_elapsed_ms < ?))
                """.trimIndent(),
            ).use { ps ->
                ps.setString(1, packId); ps.setInt(2, packVersion)
                ps.setInt(3, score); ps.setInt(4, score); ps.setLong(5, elapsed)
                ps.executeQuery().use { rs -> rs.next(); rs.getInt("rank") }
            }
            return LeaderboardEntry(rank = rank, handle = handle, score = score, displayName = displayName)
        }
    }
}
