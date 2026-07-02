package com.swordstream.matchcut.server

import com.swordstream.matchcut.protocol.NameError
import com.swordstream.matchcut.protocol.NameView
import com.swordstream.matchcut.protocol.ScoreSubmission
import com.swordstream.matchcut.protocol.SetNameRequest
import com.swordstream.matchcut.server.auth.DeviceKeyVerifier
import com.swordstream.matchcut.server.auth.RejectingScoreAuthVerifier
import com.swordstream.matchcut.server.auth.ScoreAuthVerifier
import com.swordstream.matchcut.server.auth.ScorePrincipal
import com.swordstream.matchcut.server.config.AppConfig
import com.swordstream.matchcut.server.moderation.NamePolicy
import com.swordstream.matchcut.server.moderation.NameVerdict
import com.swordstream.matchcut.server.db.DbNonceStore
import com.swordstream.matchcut.server.db.IdentityRepository
import com.swordstream.matchcut.server.db.Migrations
import com.swordstream.matchcut.server.db.PackRepository
import com.swordstream.matchcut.server.db.SubmissionRepository
import com.swordstream.matchcut.server.db.isHealthy
import com.swordstream.matchcut.server.db.toDataSource
import com.swordstream.matchcut.server.pack.PackFetcher
import com.swordstream.matchcut.server.pack.PackKeyProvider
import com.swordstream.matchcut.server.db.LeaderboardRepository
import com.swordstream.matchcut.server.db.MetricsRepository
import com.swordstream.matchcut.server.metrics.MetricsReader
import com.swordstream.matchcut.server.metrics.renderMetricsDashboard
import com.swordstream.matchcut.server.scoring.DbLeaderboardReader
import com.swordstream.matchcut.server.scoring.DbScoreService
import com.swordstream.matchcut.server.scoring.LeaderboardReader
import com.swordstream.matchcut.server.scoring.ScoreOutcome
import com.swordstream.matchcut.server.scoring.ScoreService
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.serialization.kotlinx.json.json
import io.ktor.server.application.Application
import io.ktor.server.application.install
import io.ktor.server.auth.Authentication
import io.ktor.server.auth.UserIdPrincipal
import io.ktor.server.auth.authenticate
import io.ktor.server.auth.basic
import io.ktor.server.auth.bearer
import io.ktor.server.auth.principal
import io.ktor.server.engine.embeddedServer
import io.ktor.server.netty.Netty
import io.ktor.server.plugins.contentnegotiation.ContentNegotiation
import io.ktor.server.plugins.ratelimit.RateLimit
import io.ktor.server.plugins.ratelimit.RateLimitName
import io.ktor.server.plugins.ratelimit.rateLimit
import io.ktor.server.request.receive
import io.ktor.server.response.respond
import io.ktor.server.response.respondText
import io.ktor.server.routing.get
import io.ktor.server.routing.post
import io.ktor.server.routing.put
import io.ktor.server.routing.routing
import java.security.MessageDigest
import java.time.Instant
import java.util.Base64
import kotlin.time.Duration.Companion.seconds

/** Records a device-key registration (MCG-64). Injected so the route is testable without a DB. */
fun interface IdentityRegistrar {
    fun register(handle: String, publicKey: ByteArray)
}

/**
 * Reads/writes the device's chosen leaderboard name (MCG-91), keyed by the same
 * base64url public key the registrar uses. Injected so the name routes are testable
 * without a DB; the default is an inert store (name always unset).
 */
interface DisplayNameStore {
    fun get(publicKeyBase64: String): String?
    fun set(publicKeyBase64: String, handle: String, name: String)

    companion object {
        val Inert = object : DisplayNameStore {
            override fun get(publicKeyBase64: String): String? = null
            override fun set(publicKeyBase64: String, handle: String, name: String) {}
        }
    }
}

/**
 * Score-backend service. DB-backed readiness, an authenticated score API, and the
 * soft-board re-scoring engine (MCG-58). Leaderboard read is MCG-59; identity that
 * fills the auth seam is MCG-10.
 */
fun main() {
    val config = AppConfig.fromEnv()
    val dataSource = config.toDataSource()
    val packKeys = PackKeyProvider(PackFetcher(config.packBaseUrl), PackRepository(dataSource))
    val scoreService = DbScoreService(packKeys, SubmissionRepository(dataSource))
    val leaderboard = DbLeaderboardReader(LeaderboardRepository(dataSource))
    val identities = IdentityRepository(dataSource)
    val metrics = MetricsRepository(dataSource)
    // Postgres-backed single-use nonce store so assertion replay protection (MCG-77)
    // holds across the scale-to-zero / multi-instance fleet, not just per process.
    val nonces = DbNonceStore(dataSource)
    // Migrations normally run as a discrete deploy step (MCG-52/55). But the Serverless
    // SQL endpoint is only reachable from inside Scaleway, so a deploy host can't run
    // them — when MIGRATE_ON_START is set, the container self-migrates on boot
    // (idempotent: Flyway is a no-op once the schema is current).
    if (System.getenv("MIGRATE_ON_START").toBoolean()) {
        Migrations.migrate(config.databaseUrl, config.databaseUser, config.databasePassword)
    }
    embeddedServer(Netty, port = config.port, host = "0.0.0.0") {
        module(
            // Real device-key identity (MCG-63) now fills the seam left reject-all by MCG-54.
            readiness = ReadinessCheck { dataSource.isHealthy() },
            verifier = DeviceKeyVerifier(nonces = nonces),
            score = scoreService,
            leaderboard = leaderboard,
            registrar = IdentityRegistrar { handle, publicKey ->
                identities.upsert(Base64.getUrlEncoder().encodeToString(publicKey), handle)
            },
            names = object : DisplayNameStore {
                override fun get(publicKeyBase64: String) = identities.displayName(publicKeyBase64)
                override fun set(publicKeyBase64: String, handle: String, name: String) =
                    identities.setDisplayName(publicKeyBase64, handle, name)
            },
            metrics = metrics,
            adminToken = config.adminToken,
        )
    }.start(wait = true)
}

/** A readiness probe — true when the service's dependencies (the DB) are reachable. */
fun interface ReadinessCheck {
    fun isReady(): Boolean
}

/**
 * Rate-limit ceilings for the score API (MCG-78), per refill window of one minute.
 * [apiPerMinute] is a single global bucket across the whole API surface (a coarse
 * DoS / cost-amplification ceiling that an attacker can't sidestep by rotating
 * device identities or IPs); [perHandlePerMinute] bounds a single authenticated
 * device. Both default well above any honest weekly-board usage; injected so tests
 * can drive them low.
 */
data class RateLimits(
    val apiPerMinute: Int = 1_200,
    val perHandlePerMinute: Int = 60,
)

/**
 * Wire the service. [readiness], [verifier] and [score] are injected so tests can
 * drive them without a live DB / real identity provider.
 */
fun Application.module(
    readiness: ReadinessCheck = ReadinessCheck { true },
    verifier: ScoreAuthVerifier = RejectingScoreAuthVerifier,
    score: ScoreService = ScoreService { _, _, _ -> error("scoring not configured") },
    leaderboard: LeaderboardReader = LeaderboardReader { _, _, _, _ -> error("leaderboard not configured") },
    registrar: IdentityRegistrar = IdentityRegistrar { _, _ -> },
    names: DisplayNameStore = DisplayNameStore.Inert,
    metrics: MetricsReader = MetricsReader { error("metrics not configured") },
    adminToken: String? = null,
    rateLimits: RateLimits = RateLimits(),
) {
    install(ContentNegotiation) { json() }

    install(Authentication) {
        // Pluggable bearer auth for the score routes. The device-key verifier (MCG-63)
        // returns a ScorePrincipal (handle + public key); an unrecognised/absent token
        // yields null → Ktor responds 401.
        bearer("score") {
            authenticate { credential -> verifier.verify(credential.token) }
        }
        // Separate admin bearer for the metrics endpoint (MCG-183), only when a token
        // is configured. Constant-time compare so the token can't be probed by timing.
        if (adminToken != null) {
            bearer("admin") {
                authenticate { credential ->
                    if (tokensMatch(credential.token, adminToken)) AdminPrincipal else null
                }
            }
            // Browser-facing gate for the HTML dashboard (MCG-184): the same ADMIN_TOKEN,
            // but over HTTP Basic so a browser prompts natively (a bearer header can't be
            // set on a plain navigation). Username is ignored; the password is the token,
            // constant-time compared. HTTPS keeps it confidential in transit.
            basic("admin-web") {
                realm = "Match Cut metrics"
                validate { creds ->
                    if (tokensMatch(creds.password, adminToken)) UserIdPrincipal("admin") else null
                }
            }
        }
    }

    // Rate limiting on the API (MCG-78). Two limiters, both scoped to the API routes
    // only — /health and /ready are deliberately left unlimited so abuse can never
    // starve the platform's health probes and cycle the container.
    install(RateLimit) {
        // Global throughput ceiling: ONE bucket (constant key) across the whole API,
        // so aggregate authenticated traffic is capped even when an attacker rotates
        // device identities (which per-handle limiting alone can't stop). Keyed by a
        // constant rather than client IP because behind Scaleway's proxy the IP either
        // collapses to the proxy or is a spoofable X-Forwarded-For — a single bucket is
        // the non-spoofable cost/DoS guard. (Unauthenticated requests 401 at the auth
        // layer before this counts them; that path is cheap and does no DB work.)
        register(RateLimitName("api")) {
            rateLimiter(limit = rateLimits.apiPerMinute, refillPeriod = 60.seconds)
            requestKey { "global" }
        }
        // Per-device ceiling, keyed by the authenticated handle.
        register(RateLimitName("perHandle")) {
            rateLimiter(limit = rateLimits.perHandlePerMinute, refillPeriod = 60.seconds)
            requestKey { call -> call.principal<ScorePrincipal>()?.handle ?: "anonymous" }
        }
    }

    routing {
        // Liveness — static, no dependencies (MCG-24).
        get("/health") {
            call.respondText("ok")
        }

        // Readiness — verifies the managed Postgres is reachable (MCG-54).
        get("/ready") {
            if (readiness.isReady()) {
                call.respondText("ready")
            } else {
                call.respond(HttpStatusCode.ServiceUnavailable, "db unavailable")
            }
        }

        // Authenticated API (device-key identity, MCG-10), rate-limited (MCG-78):
        // the global "api" ceiling caps aggregate authenticated throughput (across all
        // devices), and "perHandle" bounds each individual device.
        rateLimit(RateLimitName("api")) {
            authenticate("score") {
                rateLimit(RateLimitName("perHandle")) {
                    // Register the device pseudonym (MCG-64). Idempotent; best-effort record.
                    post("/identity") {
                        val principal = call.principal<ScorePrincipal>()!!
                        val publicKey = principal.publicKey
                            ?: return@post call.respond(HttpStatusCode.BadRequest, "no device key on principal")
                        registrar.register(principal.handle, publicKey)
                        call.respond(HttpStatusCode.NoContent)
                    }

                    // The device's current leaderboard name (MCG-91); null when unset.
                    get("/identity/name") {
                        val principal = call.principal<ScorePrincipal>()!!
                        val publicKey = principal.publicKey
                            ?: return@get call.respond(HttpStatusCode.BadRequest, "no device key on principal")
                        val pk = Base64.getUrlEncoder().encodeToString(publicKey)
                        call.respond(NameView(displayName = names.get(pk)))
                    }

                    // Set/change the leaderboard name (MCG-91). The server is the
                    // authoritative moderation gate since the board is public: a clean
                    // name is stored + echoed back canonical; a rejected one is a 422.
                    put("/identity/name") {
                        val principal = call.principal<ScorePrincipal>()!!
                        val publicKey = principal.publicKey
                            ?: return@put call.respond(HttpStatusCode.BadRequest, "no device key on principal")
                        val requested = call.receive<SetNameRequest>().name
                        when (val verdict = NamePolicy.check(requested)) {
                            is NameVerdict.Accepted -> {
                                names.set(Base64.getUrlEncoder().encodeToString(publicKey), principal.handle, verdict.name)
                                call.respond(NameView(displayName = verdict.name))
                            }
                            is NameVerdict.Rejected ->
                                call.respond(HttpStatusCode.UnprocessableEntity, NameError(verdict.reason))
                        }
                    }

                    // Submit answers + timing, server re-scores (MCG-58).
                    post("/scores") {
                        val handle = call.principal<ScorePrincipal>()!!.handle
                        val submission = call.receive<ScoreSubmission>()
                        when (val outcome = score.submit(handle, submission, Instant.now())) {
                            is ScoreOutcome.Scored -> call.respond(outcome.result)
                            is ScoreOutcome.Invalid -> call.respond(HttpStatusCode.BadRequest, outcome.reason)
                            ScoreOutcome.WindowClosed -> call.respond(HttpStatusCode.Conflict, "leaderboard window is closed")
                            ScoreOutcome.UnknownPack -> call.respond(HttpStatusCode.NotFound, "unknown pack")
                        }
                    }

                    // Weekly ranking read (MCG-59): top-N + the caller's own rank.
                    get("/leaderboard") {
                        val handle = call.principal<ScorePrincipal>()!!.handle
                        val packId = call.request.queryParameters["pack"]
                        val version = call.request.queryParameters["version"]?.toIntOrNull()
                        if (packId == null || version == null) {
                            call.respond(HttpStatusCode.BadRequest, "query params 'pack' and 'version' are required")
                            return@get
                        }
                        val limit = call.request.queryParameters["limit"]?.toIntOrNull()?.coerceIn(1, MAX_LEADERBOARD_LIMIT)
                            ?: DEFAULT_LEADERBOARD_LIMIT
                        call.respond(leaderboard.page(packId, version, handle, limit))
                    }
                }
            }
        }

        // Admin-only engagement metrics (MCG-183, epic MCG-182). Installed only when
        // ADMIN_TOKEN is set, so it can never leak by default. Not rate-limited — admin
        // traffic is negligible and shouldn't share the public API's budget.
        if (adminToken != null) {
            authenticate("admin") {
                get("/admin/metrics") {
                    call.respond(metrics.report())
                }
            }
            // The same numbers as a server-rendered HTML page (MCG-184), Basic-gated so
            // it's viewable in a browser. In-house render, no third-party dashboard.
            authenticate("admin-web") {
                get("/admin/dashboard") {
                    call.respondText(renderMetricsDashboard(metrics.report()), ContentType.Text.Html)
                }
            }
        }
    }
}

private object AdminPrincipal

/** Constant-time comparison so the admin token can't be recovered by timing probes. */
private fun tokensMatch(provided: String, expected: String): Boolean =
    MessageDigest.isEqual(provided.toByteArray(), expected.toByteArray())

private const val DEFAULT_LEADERBOARD_LIMIT = 20
private const val MAX_LEADERBOARD_LIMIT = 100
