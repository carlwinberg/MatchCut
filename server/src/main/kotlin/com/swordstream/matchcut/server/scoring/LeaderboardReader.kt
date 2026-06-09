package com.swordstream.matchcut.server.scoring

import com.swordstream.matchcut.protocol.LeaderboardPage
import com.swordstream.matchcut.server.db.LeaderboardRepository

/** Builds a [LeaderboardPage] for the read API (MCG-59). Injected so the route is testable without a DB. */
fun interface LeaderboardReader {
    fun page(packId: String, packVersion: Int, handle: String, limit: Int): LeaderboardPage
}

/** DB-backed reader: top-N + the caller's own standing. */
class DbLeaderboardReader(private val repo: LeaderboardRepository) : LeaderboardReader {
    override fun page(packId: String, packVersion: Int, handle: String, limit: Int): LeaderboardPage =
        LeaderboardPage(
            packId = packId,
            packVersion = packVersion,
            top = repo.top(packId, packVersion, limit),
            you = repo.standing(packId, packVersion, handle),
        )
}
