package com.swordstream.matchcut.data

import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.statement.bodyAsText
import kotlinx.serialization.Serializable

/** A pack the client already has synced locally (diff input + registry record). */
@Serializable
data class SyncedPack(
    val id: String,
    val packVersion: Int,
    val sha256: String,
    val file: String,
)

/** Fetches + parses the pack manifest over Ktor (MCG-33). */
class PackManifestClient(
    private val httpClient: HttpClient,
    private val manifestUrl: String,
) {
    suspend fun fetchManifest(): PackManifest {
        val body = httpClient.get(manifestUrl).bodyAsText()
        return AppJson.decodeFromString(PackManifest.serializer(), body)
    }
}

/**
 * Pure diff: which remote packs need downloading, given what's already local.
 * A pack is (re)downloaded when it is new, its packVersion increased, or its
 * sha256 changed. No network, no I/O — trivially testable.
 */
fun packsToDownload(
    remote: PackManifest,
    local: List<SyncedPack>,
): List<PackManifestEntry> {
    val localById = local.associateBy { it.id }
    return remote.packs.filter { entry ->
        val have = localById[entry.id]
        have == null || have.packVersion < entry.packVersion || have.sha256 != entry.sha256
    }
}
