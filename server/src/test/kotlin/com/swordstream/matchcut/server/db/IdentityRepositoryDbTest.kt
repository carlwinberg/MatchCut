package com.swordstream.matchcut.server.db

import com.zaxxer.hikari.HikariDataSource
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.junit.Assume.assumeTrue

/** The device-key pseudonym registry (MCG-64) against a real Postgres. */
class IdentityRepositoryDbTest {

    private var ds: HikariDataSource? = null
    @AfterTest fun cleanup() { ds?.close() }

    private fun count(): Int =
        ds!!.connection.use { c -> c.createStatement().use { st -> st.executeQuery("SELECT count(*) FROM identity").use { it.next(); it.getInt(1) } } }

    @Test
    fun upsert_is_idempotent_per_public_key() {
        assumeTrue(DbTestSupport.available)
        val dbUrl = DbTestSupport.freshDatabase("mcg_id")
        Migrations.migrate(dbUrl, DbTestSupport.user, DbTestSupport.password)
        ds = DbTestSupport.dataSource(dbUrl)
        val repo = IdentityRepository(ds!!)

        assertFalse(repo.exists("pk-aaa"))
        repo.upsert("pk-aaa", "mc-aaa")
        repo.upsert("pk-aaa", "mc-aaa") // first-seen wins; no duplicate
        assertTrue(repo.exists("pk-aaa"))
        assertEquals(1, count())

        repo.upsert("pk-bbb", "mc-bbb") // a different key is a distinct row
        assertEquals(2, count())
    }
}
