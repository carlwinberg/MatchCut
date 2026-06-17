package com.swordstream.matchcut.server.moderation

import java.text.Normalizer

/** The outcome of moderating a proposed leaderboard name (MCG-91). */
sealed interface NameVerdict {
    /** Accepted — [name] is the cleaned, canonical form to store/display. */
    data class Accepted(val name: String) : NameVerdict

    /** Rejected — [reason] is a short, player-facing explanation. */
    data class Rejected(val reason: String) : NameVerdict
}

/**
 * Server-side moderation for player-chosen leaderboard names (MCG-91). The board is
 * public, so this is the authoritative gate — the client mirrors it only for instant
 * feedback. Rules, in order: normalise whitespace, bound the length, restrict to a
 * sane character set, then a profanity check that folds common obfuscation (leetspeak
 * `5h1t`, separators `f.u.c.k`) before matching.
 *
 * Matching is deliberately split to limit false positives: a short list of strong
 * terms is matched as a substring of the whole folded name (catches obfuscation),
 * while a broader list of milder terms is matched only as a whole word/token (so
 * "class" isn't flagged for "ass"). It's a pragmatic starter blocklist, meant to be
 * extended; it errs slightly strict, which for an arcade name is the safer side.
 */
object NamePolicy {
    const val MAX_LENGTH = 20
    private val ALLOWED_PUNCTUATION = "_-.'! ?".toSet()

    // Strong terms — blocked even as a substring of the folded name (so separators or
    // leetspeak can't sneak them through). Kept to terms that essentially never occur
    // inside innocent words.
    private val HARD_BLOCKED = setOf(
        "fuck", "motherfucker", "cunt", "nigger", "nigga", "faggot", "retard",
        "chink", "kike", "wetback", "tranny", "asshole", "cocksucker", "dumbass",
        "bollocks", "wanker", "bastard", "douchebag", "pedophile", "paedophile",
        "molester", "kkk",
    ).map(::fold).toSet()

    // Milder terms — blocked only as a whole token, so they don't trip on substrings
    // of ordinary words/names (e.g. "ass" in "class", "spic" in "auspicious").
    private val WORD_BLOCKED = setOf(
        "ass", "arse", "damn", "hell", "crap", "shit", "piss", "dick", "cock",
        "prick", "cum", "jizz", "rape", "rapist", "fag", "coon", "spic", "gook",
        "paki", "homo", "queer", "slut", "whore", "skank", "bitch", "douche",
        "wank", "knob", "twat", "pussy", "nazi", "hitler",
    ).map(::fold).toSet()

    fun check(raw: String): NameVerdict {
        val name = Normalizer.normalize(raw, Normalizer.Form.NFC)
            .trim()
            .replace(Regex("\\s+"), " ")

        if (name.isEmpty()) return NameVerdict.Rejected("Enter a name.")
        if (name.length > MAX_LENGTH) {
            return NameVerdict.Rejected("Keep it to $MAX_LENGTH characters or fewer.")
        }
        if (name.any { !it.isLetterOrDigit() && it !in ALLOWED_PUNCTUATION }) {
            return NameVerdict.Rejected("Use letters, numbers, spaces, and simple punctuation.")
        }
        if (isProfane(name)) return NameVerdict.Rejected("Please pick a cleaner name.")

        return NameVerdict.Accepted(name)
    }

    private fun isProfane(name: String): Boolean {
        val whole = fold(name)
        if (HARD_BLOCKED.any { whole.contains(it) }) return true
        val tokens = name.split(Regex("[^\\p{L}\\p{N}]+")).filter { it.isNotEmpty() }.map(::fold)
        return tokens.any { it in WORD_BLOCKED }
    }

    /** Lowercase, map common leetspeak to letters, and keep only a–z (drops spaces,
     *  punctuation, and un-mapped digits) so obfuscation collapses to a comparable form. */
    private fun fold(s: String): String {
        val sb = StringBuilder(s.length)
        for (ch in s.lowercase()) {
            val m = when (ch) {
                '0' -> 'o'; '1' -> 'i'; '3' -> 'e'; '4' -> 'a'; '5' -> 's'
                '7' -> 't'; '8' -> 'b'; '@' -> 'a'; '$' -> 's'; '+' -> 't'
                else -> ch
            }
            if (m in 'a'..'z') sb.append(m)
        }
        return sb.toString()
    }
}
