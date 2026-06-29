package com.swordstream.matchcut.server.db

import com.swordstream.matchcut.server.metrics.MetricsReader
import com.swordstream.matchcut.server.metrics.MetricsReport
import com.swordstream.matchcut.server.metrics.RetentionStep
import com.swordstream.matchcut.server.metrics.Totals
import com.swordstream.matchcut.server.metrics.WeekMetrics
import java.time.Instant
import javax.sql.DataSource

/**
 * Reads aggregate engagement metrics (MCG-183) from the existing schema (V1–V5). All
 * three queries are pure aggregates — no row-level PII leaves the database. The
 * canonical SQL is mirrored in `docs/metrics.md` for running by hand.
 *
 * `submission` is one row per (handle, pack) thanks to `submission_one_per_week`, so a
 * weekly-active count is just `count(handle)` per pack, and retention is the overlap of
 * the handle sets of consecutive packs ordered by `opens_at`.
 */
class MetricsRepository(private val dataSource: DataSource) : MetricsReader {

    override fun report(): MetricsReport = dataSource.connection.use { c ->
        val totals = c.prepareStatement(
            """
            SELECT (SELECT count(*) FROM identity)                                  AS registered,
                   (SELECT count(DISTINCT handle) FROM submission)                  AS ever_played,
                   (SELECT count(*) FROM identity WHERE display_name IS NOT NULL)   AS named
            """.trimIndent(),
        ).use { ps ->
            ps.executeQuery().use { rs ->
                rs.next()
                Totals(rs.getInt("registered"), rs.getInt("ever_played"), rs.getInt("named"))
            }
        }

        val weeks = c.prepareStatement(
            """
            SELECT p.pack_id, p.pack_version, p.title, p.opens_at, p.closes_at,
                   count(s.handle)                                       AS players,
                   COALESCE(round(avg(s.server_score)::numeric, 1), 0)   AS avg_score
            FROM pack p
            LEFT JOIN submission s
              ON s.pack_id = p.pack_id AND s.pack_version = p.pack_version
            GROUP BY p.pack_id, p.pack_version, p.title, p.opens_at, p.closes_at
            ORDER BY p.opens_at
            """.trimIndent(),
        ).use { ps ->
            ps.executeQuery().use { rs ->
                val out = ArrayList<WeekMetrics>()
                while (rs.next()) {
                    out += WeekMetrics(
                        packId = rs.getString("pack_id"),
                        packVersion = rs.getInt("pack_version"),
                        title = rs.getString("title"),
                        opensAt = rs.getTimestamp("opens_at").toInstant().toString(),
                        closesAt = rs.getTimestamp("closes_at").toInstant().toString(),
                        activePlayers = rs.getInt("players"),
                        avgScore = rs.getDouble("avg_score"),
                    )
                }
                out
            }
        }

        // Retention is week-over-week, where a "week" is a pack_id. A pack can be
        // re-published as a new pack_version (PK is (pack_id, pack_version)), so we first
        // collapse to one row per pack_id — the canonical latest version — before
        // numbering; otherwise v1→v2 of the same pack would show up as a bogus, near-100%
        // retention step (MCG-186). A handle counts as active that week if it submitted
        // against ANY version of the pack. The pack_id tie-break keeps the numbering
        // deterministic when two packs share an opens_at.
        val retention = c.prepareStatement(
            """
            WITH ordered AS (
                SELECT pack_id, title,
                       row_number() OVER (ORDER BY opens_at, pack_id) AS wk
                FROM (
                    SELECT DISTINCT ON (pack_id) pack_id, title, opens_at
                    FROM pack
                    ORDER BY pack_id, pack_version DESC
                ) canonical
            ),
            played AS (
                SELECT DISTINCT o.wk, s.handle
                FROM submission s
                JOIN ordered o ON o.pack_id = s.pack_id
            )
            SELECT a.pack_id AS from_id, a.title AS from_title, b.pack_id AS to_id,
                   count(DISTINCT pa.handle) AS base,
                   count(DISTINCT pb.handle) AS retained
            FROM ordered a
            JOIN ordered b ON b.wk = a.wk + 1
            LEFT JOIN played pa ON pa.wk = a.wk
            LEFT JOIN played pb ON pb.wk = b.wk AND pb.handle = pa.handle
            GROUP BY a.wk, a.pack_id, a.title, b.pack_id
            ORDER BY a.wk
            """.trimIndent(),
        ).use { ps ->
            ps.executeQuery().use { rs ->
                val out = ArrayList<RetentionStep>()
                while (rs.next()) {
                    val base = rs.getInt("base")
                    val retained = rs.getInt("retained")
                    out += RetentionStep(
                        fromPackId = rs.getString("from_id"),
                        fromTitle = rs.getString("from_title"),
                        toPackId = rs.getString("to_id"),
                        base = base,
                        retained = retained,
                        retentionPct = if (base == 0) 0.0 else Math.round(retained * 1000.0 / base) / 10.0,
                    )
                }
                out
            }
        }

        MetricsReport(
            generatedAt = Instant.now().toString(),
            totals = totals,
            weeks = weeks,
            retention = retention,
        )
    }
}
