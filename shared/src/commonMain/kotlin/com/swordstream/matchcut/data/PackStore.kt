package com.swordstream.matchcut.data

import kotlinx.serialization.Serializable
import okio.FileSystem
import okio.Path

/** Local store of downloaded packs + the registry of what's synced (MCG-34). */
interface PackStore {
    /** Packs currently available locally (drives the next diff and play). */
    fun synced(): List<SyncedPack>

    /** Persist a verified pack's bytes and register it (replacing any prior version). */
    fun save(entry: PackManifestEntry, bytes: ByteArray)

    /** Absolute path of a stored pack file (id + version), or null if not present. */
    fun pathFor(id: String, version: Int): Path?

    /** Cache the last-fetched manifest so cadence works offline (MCG-84). */
    fun saveManifest(manifest: PackManifest)

    /** The last cached manifest, or null if none has been fetched yet (MCG-84). */
    fun cachedManifest(): PackManifest?
}

@Serializable
private data class Registry(val packs: List<SyncedPack> = emptyList())

/**
 * okio-backed [PackStore]: pack files live under [dir]; the registry is a small
 * `synced.json` alongside them. Multiplatform — the platform supplies [dir]
 * (Android filesDir / iOS documents); tests use a FakeFileSystem.
 */
class FileSystemPackStore(
    private val fs: FileSystem,
    private val dir: Path,
) : PackStore {
    private val registryPath: Path get() = dir / "synced.json"
    private val manifestPath: Path get() = dir / "manifest.json"

    override fun synced(): List<SyncedPack> {
        if (!fs.exists(registryPath)) return emptyList()
        val json = fs.read(registryPath) { readUtf8() }
        return AppJson.decodeFromString(Registry.serializer(), json).packs
    }

    override fun save(entry: PackManifestEntry, bytes: ByteArray) {
        fs.createDirectories(dir)
        fs.write(dir / entry.file) { write(bytes) }
        val updated = synced().filterNot { it.id == entry.id } +
            SyncedPack(entry.id, entry.packVersion, entry.sha256, entry.file)
        fs.write(registryPath) {
            writeUtf8(AppJson.encodeToString(Registry.serializer(), Registry(updated)))
        }
    }

    override fun pathFor(id: String, version: Int): Path? {
        val pack = synced().firstOrNull { it.id == id && it.packVersion == version } ?: return null
        return dir / pack.file
    }

    override fun saveManifest(manifest: PackManifest) {
        fs.createDirectories(dir)
        fs.write(manifestPath) {
            writeUtf8(AppJson.encodeToString(PackManifest.serializer(), manifest))
        }
    }

    override fun cachedManifest(): PackManifest? {
        if (!fs.exists(manifestPath)) return null
        val json = fs.read(manifestPath) { readUtf8() }
        return AppJson.decodeFromString(PackManifest.serializer(), json)
    }
}
