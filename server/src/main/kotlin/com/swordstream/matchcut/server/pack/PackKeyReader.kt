package com.swordstream.matchcut.server.pack

import java.nio.file.Files
import java.sql.DriverManager
import java.time.LocalDate
import java.time.ZoneOffset

/**
 * Reads a [PackKey] out of the bytes of a built pack SQLite file (the MCG-26 pack
 * format) — the same file the client downloads. The answer key is `option.is_correct`
 * per `question.id`; the authored window is `pack.leaderboard_opens/closes`.
 */
object PackKeyReader {

    fun read(bytes: ByteArray): PackKey {
        val tmp = Files.createTempFile("matchcut-pack-", ".sqlite")
        try {
            Files.write(tmp, bytes)
            DriverManager.getConnection("jdbc:sqlite:$tmp").use { conn ->
                val (packId, packVersion, title, opens, closes) = readPackRow(conn)
                val correct = readAnswerKey(conn)
                return PackKey(
                    packId = packId,
                    packVersion = packVersion,
                    title = title,
                    correctOptionByQuestion = correct,
                    opensAt = LocalDate.parse(opens).atStartOfDay(ZoneOffset.UTC).toInstant(),
                    // The authored `closes` is the last *playable* day (the client shows
                    // "closes today" and offers play all that day). The window is half-open
                    // [opensAt, closesAt), so closesAt must be the START OF THE NEXT day to
                    // include the whole closing day — otherwise a run submitted on the closing
                    // day is rejected with 409 even though the client offered it (MCG-88).
                    closesAt = LocalDate.parse(closes).plusDays(1).atStartOfDay(ZoneOffset.UTC).toInstant(),
                )
            }
        } finally {
            Files.deleteIfExists(tmp)
        }
    }

    private data class PackRow(
        val id: String,
        val version: Int,
        val title: String,
        val opens: String,
        val closes: String,
    )

    private fun readPackRow(conn: java.sql.Connection): PackRow {
        conn.createStatement().use { st ->
            st.executeQuery(
                "SELECT id, pack_version, title, leaderboard_opens, leaderboard_closes FROM pack LIMIT 1",
            ).use { rs ->
                check(rs.next()) { "pack file has no pack row" }
                return PackRow(
                    id = rs.getString("id"),
                    version = rs.getInt("pack_version"),
                    title = rs.getString("title"),
                    opens = rs.getString("leaderboard_opens"),
                    closes = rs.getString("leaderboard_closes"),
                )
            }
        }
    }

    /** questionId -> correct optionId. Exactly one correct option per question (MCG-13). */
    private fun readAnswerKey(conn: java.sql.Connection): Map<String, String> {
        val key = linkedMapOf<String, String>()
        conn.createStatement().use { st ->
            st.executeQuery("SELECT question_id, id FROM option WHERE is_correct = 1").use { rs ->
                while (rs.next()) {
                    key[rs.getString("question_id")] = rs.getString("id")
                }
            }
        }
        check(key.isNotEmpty()) { "pack file has no correct options" }
        return key
    }
}
