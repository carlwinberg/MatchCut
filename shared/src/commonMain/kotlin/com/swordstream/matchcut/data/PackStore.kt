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
}
