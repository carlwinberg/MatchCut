package com.swordstream.matchcut.server.pack

import kotlinx.serialization.Serializable

// Server-side mirror of the pack-delivery manifest.json (MCG-28). The client has its
// own copy in :shared/data; this is the server re-scorer's view of the SAME file —
// a delivery-format mirror, not the score wire contract (which lives in :protocol).
// Only the fields the re-scorer needs are modelled; unknown keys are ignored.

@Serializable
data class Manifest(
    val manifestVersion: Int,
    val packs: List<ManifestEntry>,
)

@Serializable
data class ManifestEntry(
    val id: String,
    val packVersion: Int,
    val file: String,
    val size: Long,
    val sha256: String,
)
