package com.swordstream.matchcut.server.db

import javax.sql.DataSource

/**
 * The device-key pseudonym registry (MCG-64). Idempotent first-seen insert keyed by
 * the public key — the handle is derived from it, so it never changes.
 */
class IdentityRepository(private val dataSource: DataSource) {

    fun upsert(publicKeyBase64: String, handle: String) {
        val sql = """
            INSERT INTO identity (public_key, handle)
            VALUES (?, ?)
            ON CONFLICT (public_key) DO NOTHING
        """.trimIndent()
        dataSource.connection.use { c ->
            c.prepareStatement(sql).use { ps ->
                ps.setString(1, publicKeyBase64)
                ps.setString(2, handle)
                ps.executeUpdate()
            }
        }
    }

    /**
     * Set (or change) the device's chosen leaderboard name (MCG-91). Upserts so it
     * works whether or not [register] has run first — the name lands on the same
     * identity row, keyed by the public key; the handle is carried for the insert path.
     */
    fun setDisplayName(publicKeyBase64: String, handle: String, displayName: String) {
        val sql = """
            INSERT INTO identity (public_key, handle, display_name)
            VALUES (?, ?, ?)
            ON CONFLICT (public_key) DO UPDATE SET display_name = excluded.display_name
        """.trimIndent()
        dataSource.connection.use { c ->
            c.prepareStatement(sql).use { ps ->
                ps.setString(1, publicKeyBase64)
                ps.setString(2, handle)
                ps.setString(3, displayName)
                ps.executeUpdate()
            }
        }
    }

    /** The device's current display name, or null if it isn't registered / unset (MCG-91). */
    fun displayName(publicKeyBase64: String): String? {
        dataSource.connection.use { c ->
            c.prepareStatement("SELECT display_name FROM identity WHERE public_key = ?").use { ps ->
                ps.setString(1, publicKeyBase64)
                ps.executeQuery().use { rs -> return if (rs.next()) rs.getString("display_name") else null }
            }
        }
    }

    /** Count of registered identities for a public key (0 or 1) — for tests. */
    fun exists(publicKeyBase64: String): Boolean {
        dataSource.connection.use { c ->
            c.prepareStatement("SELECT 1 FROM identity WHERE public_key = ?").use { ps ->
                ps.setString(1, publicKeyBase64)
                ps.executeQuery().use { rs -> return rs.next() }
            }
        }
    }
}
