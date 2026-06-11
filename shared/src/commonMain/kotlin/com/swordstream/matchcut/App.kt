package com.swordstream.matchcut

import com.swordstream.matchcut.data.LeaderboardWindow
import com.swordstream.matchcut.data.PackManifestEntry
import com.swordstream.matchcut.pack.Pack
import com.swordstream.matchcut.pack.PackEntity
import com.swordstream.matchcut.pack.PackOption
import com.swordstream.matchcut.pack.PackQuestion

/**
 * Base URL of the deployed score backend — the stable custom domain (MCG-69) fronting
 * the live Scaleway Serverless Container, so the shipped client is not pinned to the
 * auto-assigned function URL (whose namespace prefix changes if the container is
 * recreated). The client's submit / leaderboard / register calls target this.
 */
const val SCORE_API_BASE_URL = "https://api.matchcutgame.app/"

/**
 * Base URL of the static pack-delivery bucket (MCG-31/85) — the manifest lives at
 * `${PACKS_BASE_URL}manifest.json` and pack files alongside it. Read-only, public,
 * separate from the authenticated score API.
 */
const val PACKS_BASE_URL = "https://matchcut-packs.s3.fr-par.scw.cloud/"

/** Demo manifest entry for this week's pack (cadence dates) until the real fetch is wired. */
fun sampleManifestEntry(): PackManifestEntry = PackManifestEntry(
    id = "noir_shadows_2026-w23",
    packVersion = 1,
    schemaVersion = "1.0.0",
    releaseDate = "2026-06-05",
    leaderboard = LeaderboardWindow(opens = "2026-06-05", closes = "2026-06-12"),
    file = "noir_shadows_2026-w23-1.sqlite",
    size = 32768,
    sha256 = "",
)

/**
 * A sample in-code pack so the app is playable now. The real pack source
 * (download → open → PackReader) is wired during integration (MCG-7).
 */
fun samplePack(): Pack = Pack(
    id = "noir_shadows_2026-w23",
    packVersion = 1,
    title = "Shadows & Venetian Blinds",
    theme = "film-noir",
    releaseDate = "2026-06-05",
    leaderboardOpens = "2026-06-05",
    leaderboardCloses = "2026-06-12",
    questions = listOf(
        PackQuestion(
            id = "q1", type = "scene", difficulty = 1,
            prompt = "Which 1950 Wilder film narrates its own story from a dead man floating in a swimming pool?",
            explanation = "Joe Gillis tells it all from the pool — Wilder's gambit of letting the corpse narrate. " +
                "The studio shot a morgue framing device first, then cut it.",
            source = "Wilder/Brackett screenplay",
            entity = PackEntity(599, "movie", "Sunset Boulevard", 1950),
            options = listOf(
                PackOption("a", "Sunset Boulevard", true, 1),
                PackOption("b", "Double Indemnity", false, 2),
                PackOption("c", "Ace in the Hole", false, 3),
                PackOption("d", "The Lost Weekend", false, 4),
            ),
        ),
        PackQuestion(
            id = "q2", type = "connection", difficulty = 2,
            prompt = "Double Indemnity, Sunset Boulevard, and Ace in the Hole share which director?",
            explanation = "All Billy Wilder — three of his sourest looks at ambition, written with Charles Brackett " +
                "(and Walter Newman on Ace).",
            source = "Directorial credits",
            entity = null,
            options = listOf(
                PackOption("a", "Otto Preminger", false, 1),
                PackOption("b", "Billy Wilder", true, 2),
                PackOption("c", "Fritz Lang", false, 3),
                PackOption("d", "John Huston", false, 4),
            ),
        ),
        PackQuestion(
            id = "q3", type = "quote", difficulty = 2,
            prompt = "\"I killed him for money and a woman. I didn't get the money and I didn't get the woman.\" Which film?",
            explanation = "Walter Neff's confession into a dictaphone — Double Indemnity's whole arc in one line.",
            source = "Wilder/Chandler screenplay",
            entity = PackEntity(996, "movie", "Double Indemnity", 1944),
            options = listOf(
                PackOption("a", "Out of the Past", false, 1),
                PackOption("b", "The Killers", false, 2),
                PackOption("c", "Double Indemnity", true, 3),
                PackOption("d", "Detour", false, 4),
            ),
        ),
    ),
)
