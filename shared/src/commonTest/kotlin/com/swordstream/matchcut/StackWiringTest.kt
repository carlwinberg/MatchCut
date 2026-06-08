package com.swordstream.matchcut

import com.swordstream.matchcut.data.AppJson
import com.swordstream.matchcut.data.LeaderboardWindow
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
        val entry = PackManifestEntry(
            id = "noir_shadows_2026-w23",
            packVersion = 1,
            schemaVersion = "1.0.0",
            releaseDate = "2026-06-05",
            leaderboard = LeaderboardWindow(opens = "2026-06-05", closes = "2026-06-12"),
            file = "noir_shadows_2026-w23-1.sqlite",
            size = 32768,
            sha256 = "abc123",
        )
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
