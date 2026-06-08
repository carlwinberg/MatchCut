package com.swordstream.matchcut

import com.swordstream.matchcut.data.AppJson
import com.swordstream.matchcut.data.PackManifestEntry
import com.swordstream.matchcut.di.AppInfo
import com.swordstream.matchcut.di.appModule
import org.koin.dsl.koinApplication
import kotlin.test.Test
import kotlin.test.assertEquals

/** Exercises the decided-stack wiring (MCG-22) so CI catches regressions. */
class StackWiringTest {

    @Test
    fun serialization_round_trips() {
        val entry = PackManifestEntry(id = "noir_shadows_2026-w23", version = 1, checksum = "abc123")
        val json = AppJson.encodeToString(PackManifestEntry.serializer(), entry)
        val back = AppJson.decodeFromString(PackManifestEntry.serializer(), json)
        assertEquals(entry, back)
    }

    @Test
    fun koin_resolves_app_info() {
        val koin = koinApplication { modules(appModule) }.koin
        assertEquals("Match Cut", koin.get<AppInfo>().name)
    }
}
