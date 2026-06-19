package com.swordstream.matchcut.server.pack

import java.time.Instant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * Reads the answer key + window out of the REAL built fixture pack (the same
 * SQLite the client downloads) — proves the re-scorer input against the actual
 * MCG-26 pack format, not a mock.
 */
class PackKeyReaderTest {

    private fun fixtureBytes(): ByteArray =
        javaClass.getResourceAsStream("/packs/noir_shadows_2026-w23-1.sqlite")!!.readBytes()

    @Test
    fun reads_key_window_and_title_from_the_built_pack() {
        val key = PackKeyReader.read(fixtureBytes())

        assertEquals("noir_shadows_2026-w23", key.packId)
        assertEquals(1, key.packVersion)
        assertEquals("Shadows & Venetian Blinds", key.title)
        assertEquals(mapOf("q1" to "a"), key.correctOptionByQuestion)
        assertEquals(1, key.questionCount)

        // Authored dates -> UTC day boundaries; the window [opens, closes) covers the
        // opens day through the END of the closes day, so closesAt is the next day's
        // start (MCG-88: the authored 2026-06-12 closing day is fully playable).
        assertEquals(Instant.parse("2026-06-05T00:00:00Z"), key.opensAt)
        assertEquals(Instant.parse("2026-06-13T00:00:00Z"), key.closesAt)
    }

    @Test
    fun scores_against_the_key_one_point_per_correct() {
        val key = PackKeyReader.read(fixtureBytes())
        assertEquals(1, key.score(listOf("q1" to "a")))
        assertEquals(0, key.score(listOf("q1" to "b")))
        assertEquals(0, key.score(listOf("q1" to "unknown-option")))
        assertEquals(0, key.score(listOf("unknown-question" to "a")))
    }

    @Test
    fun window_membership() {
        val key = PackKeyReader.read(fixtureBytes())
        assertTrue(key.isOpenAt(Instant.parse("2026-06-05T00:00:00Z")))  // inclusive open
        assertTrue(key.isOpenAt(Instant.parse("2026-06-08T12:00:00Z")))
        assertFalse(key.isOpenAt(Instant.parse("2026-06-04T23:59:59Z"))) // before
        // MCG-88: the whole closing day is open (was rejected at its 00:00 boundary).
        assertTrue(key.isOpenAt(Instant.parse("2026-06-12T00:00:00Z")))  // start of closing day
        assertTrue(key.isOpenAt(Instant.parse("2026-06-12T23:59:59Z")))  // end of closing day
        assertFalse(key.isOpenAt(Instant.parse("2026-06-13T00:00:00Z"))) // day after → closed
    }
}
