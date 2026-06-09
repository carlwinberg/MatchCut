package com.swordstream.matchcut.server.db

import com.swordstream.matchcut.server.pack.PackKey
import java.sql.Timestamp
import javax.sql.DataSource

/**
 * Persists the pack/week reference row (MCG-57) — the window the submission endpoint
 * (MCG-58) enforces. Idempotent upsert keyed by (pack_id, pack_version).
 */
class PackRepository(private val dataSource: DataSource) {

    fun upsert(key: PackKey) {
        val sql = """
            INSERT INTO pack (pack_id, pack_version, title, opens_at, closes_at)
            VALUES (?, ?, ?, ?, ?)
            ON CONFLICT (pack_id, pack_version)
            DO UPDATE SET title = EXCLUDED.title,
                          opens_at = EXCLUDED.opens_at,
                          closes_at = EXCLUDED.closes_at
        """.trimIndent()
        dataSource.connection.use { conn ->
            conn.prepareStatement(sql).use { ps ->
                ps.setString(1, key.packId)
                ps.setInt(2, key.packVersion)
                ps.setString(3, key.title)
                ps.setTimestamp(4, Timestamp.from(key.opensAt))
                ps.setTimestamp(5, Timestamp.from(key.closesAt))
                ps.executeUpdate()
            }
        }
    }
}
