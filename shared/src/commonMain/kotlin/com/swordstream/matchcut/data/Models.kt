package com.swordstream.matchcut.data

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * The pack-delivery manifest — mirrors the content repo's manifest.json (MCG-28).
 * The client polls this to discover new/updated packs (MCG-33).
 */
@Serializable
data class PackManifest(
    val manifestVersion: Int,
    val packs: List<PackManifestEntry>,
)

@Serializable
data class PackManifestEntry(
    val id: String,
    val packVersion: Int,
    val schemaVersion: String,
    val releaseDate: String,
    val leaderboard: LeaderboardWindow,
    val file: String,
    val size: Long,
    val sha256: String,
)

@Serializable
data class LeaderboardWindow(
    val opens: String,
    val closes: String,
)

/** Shared JSON configuration for the app. */
val AppJson: Json = Json { ignoreUnknownKeys = true }
