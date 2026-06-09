package com.swordstream.matchcut.server

import com.swordstream.matchcut.protocol.AnswerSubmission
import com.swordstream.matchcut.protocol.ScoreSubmission
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse

/**
 * Proves the server consumes the SAME `:protocol` wire types as the client (MCG-56)
 * and that the soft-board shape holds server-side: a submission carries answers +
 * timing and no score field.
 */
class ProtocolWireTest {

    @Test
    fun server_roundtrips_the_shared_submission_dto() {
        val sub = ScoreSubmission(
            packId = "noir_shadows_2026-w23",
            packVersion = 1,
            answers = listOf(
                AnswerSubmission("q1", "a", 1000),
                AnswerSubmission("q2", "b", 2000),
            ),
        )
        val json = Json.encodeToString(ScoreSubmission.serializer(), sub)
        assertFalse(json.contains("score"), "submission must not carry a client score: $json")
        assertEquals(sub, Json.decodeFromString(ScoreSubmission.serializer(), json))
    }
}
