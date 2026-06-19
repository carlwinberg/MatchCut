package com.swordstream.matchcut

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import com.swordstream.matchcut.pack.MalformedPackException
import com.swordstream.matchcut.pack.PackReader
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Reads a pack_format (MCG-26) database with PackReader (MCG-37). */
class PackReaderTest {

    /** A format-conformant in-memory pack: q1 has an entity, q2 has none. */
    private fun packDriver(): JdbcSqliteDriver {
        val d = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
        d.execute(null, "PRAGMA user_version = 1;", 0)
        d.execute(
            null,
            "CREATE TABLE pack (id TEXT NOT NULL PRIMARY KEY, title TEXT NOT NULL, theme TEXT NOT NULL, " +
                "schema_version TEXT NOT NULL, pack_version INTEGER NOT NULL, release_date TEXT NOT NULL, " +
                "leaderboard_opens TEXT NOT NULL, leaderboard_closes TEXT NOT NULL);",
            0,
        )
        d.execute(
            null,
            "CREATE TABLE question (id TEXT NOT NULL PRIMARY KEY, ordinal INTEGER NOT NULL UNIQUE, " +
                "type TEXT NOT NULL, difficulty INTEGER NOT NULL, prompt TEXT NOT NULL, explanation TEXT NOT NULL, " +
                "source TEXT NOT NULL, entity_tmdb_id INTEGER, entity_tmdb_type TEXT, entity_title TEXT, entity_year INTEGER);",
            0,
        )
        d.execute(
            null,
            "CREATE TABLE option (question_id TEXT NOT NULL, id TEXT NOT NULL, ordinal INTEGER NOT NULL, " +
                "text TEXT NOT NULL, is_correct INTEGER NOT NULL DEFAULT 0, PRIMARY KEY (question_id, id));",
            0,
        )
        d.execute(null, "INSERT INTO pack VALUES ('noir_shadows_2026-w23','Shadows','film-noir','1.0.0',1,'2026-06-05','2026-06-05','2026-06-12');", 0)
        d.execute(null, "INSERT INTO question VALUES ('q1',1,'scene',1,'A prompt?','because','src',599,'movie','Sunset Boulevard',1950);", 0)
        d.execute(null, "INSERT INTO option VALUES ('q1','a',1,'Sunset Boulevard',1);", 0)
        d.execute(null, "INSERT INTO option VALUES ('q1','b',2,'Double Indemnity',0);", 0)
        d.execute(null, "INSERT INTO question VALUES ('q2',2,'connection',2,'Link?','why','src2',NULL,NULL,NULL,NULL);", 0)
        d.execute(null, "INSERT INTO option VALUES ('q2','a',1,'Shared DP',0);", 0)
        d.execute(null, "INSERT INTO option VALUES ('q2','b',2,'Shared composer',1);", 0)
        return d
    }

    @Test
    fun reads_questions_options_key_and_entity() {
        val pack = PackReader(packDriver()).read()

        assertEquals("noir_shadows_2026-w23", pack.id)
        assertEquals(1, pack.packVersion)
        assertEquals(listOf("q1", "q2"), pack.questions.map { it.id }) // ordinal order

        val q1 = pack.questions[0]
        assertEquals("scene", q1.type)
        assertEquals(listOf("a", "b"), q1.options.map { it.id })
        assertEquals("a", q1.correctOptionId)
        assertNotNull(q1.entity)
        assertEquals(599L, q1.entity!!.tmdbId)
        assertEquals(1950L, q1.entity!!.year)

        val q2 = pack.questions[1]
        assertNull(q2.entity)            // entity optional
        assertEquals("b", q2.correctOptionId)
    }

    /** Schema + one pack + one question whose two options carry the given correctness flags. */
    private fun driverWithQuestionOptions(aCorrect: Int, bCorrect: Int): JdbcSqliteDriver {
        val d = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
        d.execute(null, "PRAGMA user_version = 1;", 0)
        d.execute(
            null,
            "CREATE TABLE pack (id TEXT NOT NULL PRIMARY KEY, title TEXT NOT NULL, theme TEXT NOT NULL, " +
                "schema_version TEXT NOT NULL, pack_version INTEGER NOT NULL, release_date TEXT NOT NULL, " +
                "leaderboard_opens TEXT NOT NULL, leaderboard_closes TEXT NOT NULL);",
            0,
        )
        d.execute(
            null,
            "CREATE TABLE question (id TEXT NOT NULL PRIMARY KEY, ordinal INTEGER NOT NULL UNIQUE, " +
                "type TEXT NOT NULL, difficulty INTEGER NOT NULL, prompt TEXT NOT NULL, explanation TEXT NOT NULL, " +
                "source TEXT NOT NULL, entity_tmdb_id INTEGER, entity_tmdb_type TEXT, entity_title TEXT, entity_year INTEGER);",
            0,
        )
        d.execute(
            null,
            "CREATE TABLE option (question_id TEXT NOT NULL, id TEXT NOT NULL, ordinal INTEGER NOT NULL, " +
                "text TEXT NOT NULL, is_correct INTEGER NOT NULL DEFAULT 0, PRIMARY KEY (question_id, id));",
            0,
        )
        d.execute(null, "INSERT INTO pack VALUES ('bad_2026-w23','Bad','film-noir','1.0.0',1,'2026-06-05','2026-06-05','2026-06-12');", 0)
        d.execute(null, "INSERT INTO question VALUES ('q1',1,'scene',1,'A prompt?','because','src',NULL,NULL,NULL,NULL);", 0)
        d.execute(null, "INSERT INTO option VALUES ('q1','a',1,'Option A',$aCorrect);", 0)
        d.execute(null, "INSERT INTO option VALUES ('q1','b',2,'Option B',$bCorrect);", 0)
        return d
    }

    @Test
    fun read_fails_fast_when_a_question_has_no_correct_option() {
        // Without the load-time check this only blows up later, deep in the answer path.
        val ex = assertFailsWith<MalformedPackException> { PackReader(driverWithQuestionOptions(0, 0)).read() }
        assertTrue(ex.message!!.contains("q1"))
        assertTrue(ex.message!!.contains("0 correct"))
    }

    @Test
    fun read_fails_fast_when_a_question_has_multiple_correct_options() {
        val ex = assertFailsWith<MalformedPackException> { PackReader(driverWithQuestionOptions(1, 1)).read() }
        assertTrue(ex.message!!.contains("q1"))
        assertTrue(ex.message!!.contains("2 correct"))
    }
}
