package com.swordstream.matchcut.data

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * Sample serializable model proving kotlinx.serialization is wired (MCG-22).
 * The real pack manifest model lands with pack sync (MCG-4).
 */
@Serializable
data class PackManifestEntry(
    val id: String,
    val version: Int,
    val checksum: String,
)

/** Shared JSON configuration for the app. */
val AppJson: Json = Json { ignoreUnknownKeys = true }
