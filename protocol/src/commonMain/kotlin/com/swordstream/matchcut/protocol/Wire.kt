package com.swordstream.matchcut.protocol

import kotlinx.serialization.Serializable

// The score wire contract — the single source of truth shared by the client
// (:shared) and the server (:server), per ADR-0001. The "soft board" rule lives
// in the shapes themselves: the request carries answers + timing and has **no
// score field**, so a client-posted score is structurally impossible — the server
// re-scores against the pack key and is the only source of the authoritative score.

/** One answer in a submitted run: which option was chosen and how long it took. */
@Serializable
data class AnswerSubmission(
    val questionId: String,
    val chosenOptionId: String,
    val elapsedMs: Long,
)

/**
 * What the client POSTs to the score API: the ordered answers + timing, and
 * **never a score**. The server re-scores against the pack key (MCG-58).
 */
@Serializable
data class ScoreSubmission(
    val packId: String,
    val packVersion: Int,
    val answers: List<AnswerSubmission>,
)

/**
 * The server's authoritative re-score, returned from `POST /scores`. The client
 * reconciles its provisional local score to [score] (SessionScore.Confirmed).
 */
@Serializable
data class ScoreResult(
    val packId: String,
    val packVersion: Int,
    /** Authoritative, server-computed score — the only score the board trusts. */
    val score: Int,
    /** Number of questions in the pack (so the client can show score/total). */
    val total: Int,
    /**
     * The submitter's weekly rank after this submission, or 0 = unranked when the
     * run was withheld from the public board by the integrity layer (the player
     * still keeps their score + reveal).
     */
    val rank: Int,
)

/** One standing on the weekly board. */
@Serializable
data class LeaderboardEntry(
    val rank: Int,
    val handle: String,
    val score: Int,
    /**
     * The player's chosen display name (MCG-91), or null if they haven't set one —
     * in which case the client falls back to showing the [handle]. The name is a
     * mutable label; [handle] remains the stable identity used to match "you".
     */
    val displayName: String? = null,
)

/**
 * The current device's chosen leaderboard name (`GET /identity/name`, MCG-91).
 * [displayName] is null when the player hasn't set one yet.
 */
@Serializable
data class NameView(val displayName: String? = null)

/** Set the device's leaderboard name (`PUT /identity/name`, MCG-91). */
@Serializable
data class SetNameRequest(val name: String)

/** Why a proposed name was rejected (`422` from `PUT /identity/name`, MCG-91). */
@Serializable
data class NameError(val reason: String)

/**
 * A weekly leaderboard read (`GET /leaderboard`): the top-N plus the caller's own
 * standing. [you] is null when the caller hasn't submitted (or is withheld from
 * the public ranking by the integrity layer, MCG-60).
 */
@Serializable
data class LeaderboardPage(
    val packId: String,
    val packVersion: Int,
    val top: List<LeaderboardEntry>,
    val you: LeaderboardEntry? = null,
)
