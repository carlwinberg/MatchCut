package com.swordstream.matchcut.server.db

import com.swordstream.matchcut.protocol.LeaderboardEntry
import javax.sql.DataSource

/**
 * Reads of the weekly leaderboard projection (MCG-59). Ordering — score DESC then
 * fastest total time — is served by `leaderboard_rank_idx`.
 */
class LeaderboardRepository(private val dataSource: DataSource) {

    /** Top [limit] standings for the week, ranked 1..N. */
    fun top(packId: String, packVersion: Int, limit: Int): List<LeaderboardEntry> {
        val sql = """
            SELECT handle, score
            FROM leaderboard_entry
            WHERE pack_id = ? AND pack_version = ?
            ORDER BY score DESC, total_elapsed_ms ASC
            LIMIT ?
        """.trimIndent()
        dataSource.connection.use { c ->
            c.prepareStatement(sql).use { ps ->
                ps.setString(1, packId)
                ps.setInt(2, packVersion)
                ps.setInt(3, limit)
                ps.executeQuery().use { rs ->
                    val out = ArrayList<LeaderboardEntry>(limit)
                    var rank = 0
                    while (rs.next()) {
                        rank++
                        out += LeaderboardEntry(rank = rank, handle = rs.getString("handle"), score = rs.getInt("score"))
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
                "SELECT score, total_elapsed_ms FROM leaderboard_entry WHERE pack_id=? AND pack_version=? AND handle=?",
            ).use { ps ->
                ps.setString(1, packId); ps.setInt(2, packVersion); ps.setString(3, handle)
                ps.executeQuery().use { rs ->
                    if (!rs.next()) return null
                    rs.getInt("score") to rs.getLong("total_elapsed_ms")
                }
            }
            val (score, elapsed) = mine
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
            return LeaderboardEntry(rank = rank, handle = handle, score = score)
        }
    }
}
