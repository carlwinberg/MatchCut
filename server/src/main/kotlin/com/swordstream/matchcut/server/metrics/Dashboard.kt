package com.swordstream.matchcut.server.metrics

import java.util.Locale

/**
 * Server-rendered admin metrics dashboard (MCG-184, epic MCG-182): the same
 * [MetricsReport] the JSON endpoint returns, laid out as a small in-house HTML page so
 * the numbers can be read at a glance instead of as raw JSON. Pure (report → HTML
 * string) so it's unit-testable without a server; the route wires the [ADMIN_TOKEN]
 * gate. No third-party dashboards, no external assets — everything is inline (Splice
 * ink + vermilion), so it stays EU-resident and works behind auth on any host.
 */
fun renderMetricsDashboard(report: MetricsReport): String {
    val t = report.totals
    return buildString {
        append("<!DOCTYPE html>\n")
        append("<html lang=\"en\"><head>")
        append("<meta charset=\"utf-8\">")
        append("<meta name=\"viewport\" content=\"width=device-width, initial-scale=1\">")
        append("<meta name=\"robots\" content=\"noindex,nofollow\">")
        append("<title>Match Cut · Engagement</title>")
        append("<style>$CSS</style>")
        append("</head><body>")

        append("<header><h1>Match Cut <span class=\"dim\">· Engagement</span></h1>")
        append("<p class=\"meta\">Generated ${esc(report.generatedAt)}</p></header>")

        append("<section class=\"tiles\">")
        append(tile("Registered", t.registeredPlayers.toString(), "devices with a play key"))
        append(tile("Ever played", t.everPlayed.toString(), "distinct handles that submitted"))
        append(tile("Named", t.namedPlayers.toString(), "set a leaderboard name"))
        append("</section>")

        append("<section><h2>Conversion funnel</h2>")
        val f = report.funnel
        val top = f.registered
        append("<div class=\"funnel\">")
        append(funnelRow("Registered", f.registered, top, "devices with a play key"))
        append(funnelRow("Ever played", f.everPlayed, top, "submitted ≥1 run"))
        append(funnelRow("Named", f.named, top, "set a leaderboard name"))
        append(funnelPaidRow(f.paid))
        append("</div>")
        append("</section>")

        append("<section><h2>New vs returning <span class=\"dim\">· latest week</span></h2>")
        val co = report.cohorts
        if (co.latestPackId == null || (co.newActive + co.returningActive) == 0) {
            append("<p class=\"empty\">No activity in the latest week yet.</p>")
        } else {
            val total = co.newActive + co.returningActive
            append("<p class=\"meta\">of ${total} active in <span class=\"mono\">${esc(co.latestPackId)}</span></p>")
            append("<div class=\"split\">")
            append(splitPart("New", co.newActive, total, "registered this week"))
            append(splitPart("Returning", co.returningActive, total, "registered earlier"))
            append("</div>")
        }
        append("</section>")

        append("<section><h2>Weekly active players</h2>")
        append(sparkline(report.weeks.map { it.activePlayers }))
        if (report.weeks.isEmpty()) {
            append("<p class=\"empty\">No weekly packs yet.</p>")
        } else {
            append("<table><thead><tr>")
            append("<th>Pack</th><th>Title</th><th class=\"num\">WAP</th><th class=\"num\">Avg score</th><th>Opens</th><th>Closes</th>")
            append("</tr></thead><tbody>")
            for (w in report.weeks) {
                append("<tr>")
                append("<td class=\"mono\">${esc(w.packId)} <span class=\"dim\">v${w.packVersion}</span></td>")
                append("<td>${esc(w.title ?: "—")}</td>")
                append("<td class=\"num\">${w.activePlayers}</td>")
                append("<td class=\"num\">${oneDp(w.avgScore)}</td>")
                append("<td class=\"mono dim\">${esc(shortDate(w.opensAt))}</td>")
                append("<td class=\"mono dim\">${esc(shortDate(w.closesAt))}</td>")
                append("</tr>")
            }
            append("</tbody></table>")
        }
        append("</section>")

        append("<section><h2>Week-over-week retention</h2>")
        if (report.retention.isEmpty()) {
            append("<p class=\"empty\">Needs at least two consecutive weeks.</p>")
        } else {
            append("<table><thead><tr>")
            append("<th>From</th><th>To</th><th class=\"num\">Base</th><th class=\"num\">Retained</th><th class=\"num\">Retention</th>")
            append("</tr></thead><tbody>")
            for (r in report.retention) {
                append("<tr>")
                append("<td>${esc(r.fromTitle ?: r.fromPackId)}</td>")
                append("<td class=\"mono\">${esc(r.toPackId)}</td>")
                append("<td class=\"num\">${r.base}</td>")
                append("<td class=\"num\">${r.retained}</td>")
                append("<td class=\"num\"><strong>${oneDp(r.retentionPct)}%</strong></td>")
                append("</tr>")
            }
            append("</tbody></table>")
        }
        append("</section>")

        append("</body></html>")
    }
}

private fun tile(label: String, value: String, note: String): String =
    "<div class=\"tile\"><div class=\"value\">${esc(value)}</div>" +
        "<div class=\"label\">${esc(label)}</div><div class=\"note\">${esc(note)}</div></div>"

/** One funnel stage: a labelled bar whose width is [count]/[top], with the share as text. */
private fun funnelRow(label: String, count: Int, top: Int, note: String): String {
    val pct = if (top <= 0) 0.0 else count * 100.0 / top
    return "<div class=\"frow\">" +
        "<div class=\"fhead\"><span class=\"flabel\">${esc(label)}</span>" +
        "<span class=\"fval\">${count} <span class=\"dim\">· ${oneDp(pct)}%</span></span></div>" +
        "<div class=\"bar\"><div class=\"fill\" style=\"width:${oneDp(pct)}%\"></div></div>" +
        "<div class=\"note\">${esc(note)}</div></div>"
}

/** The blocked free→paid stage — shown explicitly so the seam is visible, not omitted. */
private fun funnelPaidRow(paid: Int?): String =
    if (paid != null) {
        funnelRow("Paid", paid, paid, "subscribed")
    } else {
        "<div class=\"frow blocked\"><div class=\"fhead\"><span class=\"flabel\">Paid</span>" +
            "<span class=\"fval dim\">—</span></div>" +
            "<div class=\"bar\"><div class=\"fill blocked\"></div></div>" +
            "<div class=\"note\">blocked — awaiting a paid tier + Play purchase signal</div></div>"
    }

private fun splitPart(label: String, count: Int, total: Int, note: String): String {
    val pct = if (total <= 0) 0.0 else count * 100.0 / total
    return "<div class=\"tile\"><div class=\"value\">${count} <span class=\"dim\" style=\"font-size:16px\">${oneDp(pct)}%</span></div>" +
        "<div class=\"label\">${esc(label)}</div><div class=\"note\">${esc(note)}</div></div>"
}

/**
 * A dependency-free inline-SVG sparkline of the weekly-active trend. Values are plotted
 * left→old to right→recent, scaled to the series max. Fewer than two points has no line
 * to draw, so it's omitted.
 */
private fun sparkline(values: List<Int>): String {
    if (values.size < 2) return ""
    val w = 480.0
    val h = 64.0
    val pad = 6.0
    val max = (values.max()).coerceAtLeast(1)
    val stepX = if (values.size == 1) 0.0 else (w - 2 * pad) / (values.size - 1)
    val points = values.mapIndexed { i, v ->
        val x = pad + i * stepX
        val y = h - pad - (v.toDouble() / max) * (h - 2 * pad)
        "${oneDp(x)},${oneDp(y)}"
    }.joinToString(" ")
    val last = points.substringAfterLast(' ')
    return buildString {
        append("<svg class=\"spark\" viewBox=\"0 0 ${oneDp(w)} ${oneDp(h)}\" preserveAspectRatio=\"none\" role=\"img\" aria-label=\"Weekly active players trend\">")
        append("<polyline fill=\"none\" stroke=\"#F0512E\" stroke-width=\"2\" points=\"$points\"/>")
        append("<circle cx=\"${last.substringBefore(',')}\" cy=\"${last.substringAfter(',')}\" r=\"3\" fill=\"#F0512E\"/>")
        append("</svg>")
    }
}

/** `2026-06-01T00:00:00Z` → `2026-06-01`; leaves anything unexpected untouched. */
private fun shortDate(iso: String): String = iso.substringBefore('T')

private fun oneDp(d: Double): String = String.format(Locale.US, "%.1f", d)

/** Minimal HTML-attribute/text escaping — titles and pack ids are data, not markup. */
private fun esc(s: String): String = buildString(s.length) {
    for (c in s) when (c) {
        '&' -> append("&amp;")
        '<' -> append("&lt;")
        '>' -> append("&gt;")
        '"' -> append("&quot;")
        '\'' -> append("&#39;")
        else -> append(c)
    }
}

private const val CSS = """
:root { color-scheme: dark; }
* { box-sizing: border-box; }
body { margin: 0; padding: 32px 20px 64px; background: #161310; color: #EDE7DF;
  font: 15px/1.5 -apple-system, BlinkMacSystemFont, "Segoe UI", Roboto, sans-serif; }
header { max-width: 860px; margin: 0 auto 28px; }
h1 { font-size: 26px; font-weight: 700; margin: 0; letter-spacing: -0.01em; }
h2 { font-size: 13px; text-transform: uppercase; letter-spacing: 0.12em; color: #A89F92;
  margin: 36px 0 12px; font-weight: 600; }
.dim { color: #8A8175; }
.meta { color: #8A8175; margin: 6px 0 0; font-size: 13px; }
section { max-width: 860px; margin: 0 auto; }
.tiles { display: flex; gap: 14px; flex-wrap: wrap; }
.tile { flex: 1 1 160px; background: #1F1A15; border: 1px solid #2C2620; border-radius: 10px; padding: 16px 18px; }
.tile .value { font-size: 30px; font-weight: 700; color: #F0512E; line-height: 1; }
.tile .label { margin-top: 8px; font-size: 13px; font-weight: 600; }
.tile .note { color: #8A8175; font-size: 12px; margin-top: 2px; }
.spark { width: 100%; height: 64px; display: block; margin-bottom: 12px; }
.funnel { display: flex; flex-direction: column; gap: 14px; }
.frow .fhead { display: flex; justify-content: space-between; align-items: baseline; margin-bottom: 5px; }
.frow .flabel { font-size: 13px; font-weight: 600; }
.frow .fval { font-variant-numeric: tabular-nums; font-weight: 600; }
.bar { height: 12px; background: #1F1A15; border: 1px solid #2C2620; border-radius: 6px; overflow: hidden; }
.bar .fill { height: 100%; background: #F0512E; border-radius: 6px 0 0 6px; }
.frow.blocked .flabel { color: #8A8175; }
.bar .fill.blocked { width: 100%; background: repeating-linear-gradient(45deg, #241E18, #241E18 6px, #1F1A15 6px, #1F1A15 12px); }
.frow .note { color: #8A8175; font-size: 12px; margin-top: 3px; }
.split { display: flex; gap: 14px; }
table { width: 100%; border-collapse: collapse; font-size: 14px; }
th, td { text-align: left; padding: 9px 10px; border-bottom: 1px solid #2C2620; }
th { color: #A89F92; font-size: 12px; text-transform: uppercase; letter-spacing: 0.06em; font-weight: 600; }
td.num, th.num { text-align: right; font-variant-numeric: tabular-nums; }
.mono { font-family: ui-monospace, SFMono-Regular, Menlo, monospace; font-size: 13px; }
.empty { color: #8A8175; font-style: italic; }
"""
