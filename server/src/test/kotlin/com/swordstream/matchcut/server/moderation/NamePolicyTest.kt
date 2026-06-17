package com.swordstream.matchcut.server.moderation

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

class NamePolicyTest {

    private fun accept(raw: String): String {
        val v = NamePolicy.check(raw)
        assertIs<NameVerdict.Accepted>(v, "expected '$raw' to be accepted")
        return v.name
    }

    private fun reject(raw: String) {
        assertIs<NameVerdict.Rejected>(NamePolicy.check(raw), "expected '$raw' to be rejected")
    }

    @Test
    fun accepts_ordinary_names_and_canonicalises_whitespace() {
        assertEquals("noir_hound_99", accept("noir_hound_99"))
        assertEquals("Billy Wilder", accept("  Billy   Wilder  ")) // trim + collapse runs
        assertEquals("L'Atalante", accept("L'Atalante"))
        assertEquals("réalisateur", accept("réalisateur")) // accented letters are fine
    }

    @Test
    fun rejects_empty_and_overlong() {
        reject("")
        reject("     ")
        reject("x".repeat(NamePolicy.MAX_LENGTH + 1))
        assertEquals("x".repeat(NamePolicy.MAX_LENGTH), accept("x".repeat(NamePolicy.MAX_LENGTH))) // boundary ok
    }

    @Test
    fun rejects_disallowed_characters() {
        reject("tag#1")   // '#' is not in the allowed punctuation set
        reject("emoji 😀") // emoji
        reject("a/b\\c")  // slashes
    }

    @Test
    fun blocks_profanity_including_leetspeak_and_separators() {
        reject("fuck")
        reject("FUCK")
        reject("f u c k")  // separators
        reject("f.u.c.k")
        reject("5h1t")     // leetspeak -> shit
        reject("@sshole")  // leetspeak -> asshole
        reject("a retard") // strong term as a substring of the folded name
        reject("ass")      // milder term as a whole token
    }

    @Test
    fun does_not_flag_innocent_words_that_merely_contain_short_terms() {
        // whole-token matching means these clean names are not caught by "ass"/"spic" etc.
        accept("classic")
        accept("Cassidy")
        accept("auspicious")
        accept("Scorsese")
        accept("grasshopper")
    }
}
