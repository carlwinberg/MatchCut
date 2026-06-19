package com.swordstream.matchcut.pack

import app.cash.sqldelight.db.QueryResult
import app.cash.sqldelight.db.SqlCursor
import app.cash.sqldelight.db.SqlDriver

/** The TMDB fact-check anchor, when present (optional per MCG-13). */
data class PackEntity(
    val tmdbId: Long,
    val tmdbType: String,
    val title: String,
    val year: Long,
)

data class PackOption(
    val id: String,
    val text: String,
    val isCorrect: Boolean,
    val ordinal: Int,
)

data class PackQuestion(
    val id: String,
    val type: String,
    val difficulty: Int,
    val prompt: String,
    val explanation: String,
    val source: String,
    val entity: PackEntity?,
    val options: List<PackOption>,
) {
    val correctOptionId: String get() = options.first { it.isCorrect }.id
}

data class Pack(
    val id: String,
    val packVersion: Int,
    val title: String,
    val theme: String,
    val releaseDate: String,
    val leaderboardOpens: String,
    val leaderboardCloses: String,
    val questions: List<PackQuestion>,
)

/**
 * A pack passed the sha256 integrity check (bytes match the manifest) but isn't
 * well-formed content (MCG-75) — e.g. a question with zero or several correct options.
 * Thrown at load time so a bad pack fails fast and visibly here, never deep inside the
 * answer path mid-play.
 */
class MalformedPackException(message: String) : Exception(message)

/**
 * Reads a prebuilt pack (the MCG-26 `pack_format`) from an already-opened SQLite
 * driver — read-only. Obtaining the driver for a downloaded pack file is platform
 * wiring (the file comes from FileSystemPackStore, MCG-34); the read logic here is
 * common and target-agnostic.
 */
class PackReader(private val driver: SqlDriver) {

    fun read(): Pack {
        val meta = queryList(
            "SELECT id, pack_version, title, theme, release_date, leaderboard_opens, leaderboard_closes " +
                "FROM pack LIMIT 1",
        ) { c ->
            Meta(
                id = c.getString(0)!!,
                packVersion = c.getLong(1)!!.toInt(),
                title = c.getString(2)!!,
                theme = c.getString(3)!!,
                releaseDate = c.getString(4)!!,
                opens = c.getString(5)!!,
                closes = c.getString(6)!!,
            )
        }.first()

        val questions = queryList(
            "SELECT id, type, difficulty, prompt, explanation, source, " +
                "entity_tmdb_id, entity_tmdb_type, entity_title, entity_year " +
                "FROM question ORDER BY ordinal",
        ) { c ->
            val entityId = c.getLong(6)
            QRow(
                id = c.getString(0)!!,
                type = c.getString(1)!!,
                difficulty = c.getLong(2)!!.toInt(),
                prompt = c.getString(3)!!,
                explanation = c.getString(4)!!,
                source = c.getString(5)!!,
                entity = if (entityId == null) null else PackEntity(
                    tmdbId = entityId,
                    tmdbType = c.getString(7)!!,
                    title = c.getString(8)!!,
                    year = c.getLong(9)!!,
                ),
            )
        }.map { q ->
            val options = queryList(
                sql = "SELECT id, text, is_correct, ordinal FROM option WHERE question_id = ? ORDER BY ordinal",
                parameters = 1,
                binders = { bindString(0, q.id) },
            ) { c ->
                PackOption(
                    id = c.getString(0)!!,
                    text = c.getString(1)!!,
                    isCorrect = c.getLong(2)!! != 0L,
                    ordinal = c.getLong(3)!!.toInt(),
                )
            }
            PackQuestion(q.id, q.type, q.difficulty, q.prompt, q.explanation, q.source, q.entity, options)
        }

        // Content well-formedness check (MCG-75). The on-device sha256 only proves the
        // bytes match the manifest, not that each question has exactly one correct option;
        // without this a corrupt/mis-built pack would throw deep in the answer path
        // (correctOptionId's first { isCorrect }) and hard-crash the session mid-play.
        // Fail fast at load instead, naming the offending question.
        questions.forEach { q ->
            val correct = q.options.count { it.isCorrect }
            if (correct != 1) {
                throw MalformedPackException(
                    "question '${q.id}' has $correct correct options, expected exactly 1",
                )
            }
        }

        return Pack(
            id = meta.id,
            packVersion = meta.packVersion,
            title = meta.title,
            theme = meta.theme,
            releaseDate = meta.releaseDate,
            leaderboardOpens = meta.opens,
            leaderboardCloses = meta.closes,
            questions = questions,
        )
    }

    private fun <T> queryList(
        sql: String,
        parameters: Int = 0,
        binders: (app.cash.sqldelight.db.SqlPreparedStatement.() -> Unit)? = null,
        row: (SqlCursor) -> T,
    ): List<T> = driver.executeQuery(
        identifier = null,
        sql = sql,
        parameters = parameters,
        binders = binders,
        mapper = { cursor ->
            val out = ArrayList<T>()
            while (cursor.next().value) out.add(row(cursor))
            QueryResult.Value(out)
        },
    ).value

    private data class Meta(
        val id: String, val packVersion: Int, val title: String, val theme: String,
        val releaseDate: String, val opens: String, val closes: String,
    )

    private data class QRow(
        val id: String, val type: String, val difficulty: Int, val prompt: String,
        val explanation: String, val source: String, val entity: PackEntity?,
    )
}
