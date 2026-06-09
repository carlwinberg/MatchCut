package com.swordstream.matchcut.server

import com.swordstream.matchcut.protocol.ScoreSubmission
import com.swordstream.matchcut.server.auth.RejectingScoreAuthVerifier
import com.swordstream.matchcut.server.auth.ScoreAuthVerifier
import com.swordstream.matchcut.server.config.AppConfig
import com.swordstream.matchcut.server.db.PackRepository
import com.swordstream.matchcut.server.db.SubmissionRepository
import com.swordstream.matchcut.server.db.isHealthy
import com.swordstream.matchcut.server.db.toDataSource
import com.swordstream.matchcut.server.pack.PackFetcher
import com.swordstream.matchcut.server.pack.PackKeyProvider
import com.swordstream.matchcut.server.scoring.DbScoreService
import com.swordstream.matchcut.server.scoring.ScoreOutcome
import com.swordstream.matchcut.server.scoring.ScoreService
import io.ktor.http.HttpStatusCode
import io.ktor.serialization.kotlinx.json.json
import io.ktor.server.application.Application
import io.ktor.server.application.install
import io.ktor.server.auth.Authentication
import io.ktor.server.auth.UserIdPrincipal
import io.ktor.server.auth.authenticate
import io.ktor.server.auth.bearer
import io.ktor.server.auth.principal
import io.ktor.server.engine.embeddedServer
import io.ktor.server.netty.Netty
import io.ktor.server.plugins.contentnegotiation.ContentNegotiation
import io.ktor.server.request.receive
import io.ktor.server.response.respond
import io.ktor.server.response.respondText
import io.ktor.server.routing.get
import io.ktor.server.routing.post
import io.ktor.server.routing.routing
import java.time.Instant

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
    // Migrations are NOT run on boot — they're a discrete deploy step (MCG-52/55).
    embeddedServer(Netty, port = config.port, host = "0.0.0.0") {
        module(
            readiness = ReadinessCheck { dataSource.isHealthy() },
            verifier = RejectingScoreAuthVerifier,
            score = scoreService,
        )
    }.start(wait = true)
}

/** A readiness probe — true when the service's dependencies (the DB) are reachable. */
fun interface ReadinessCheck {
    fun isReady(): Boolean
}

/**
 * Wire the service. [readiness], [verifier] and [score] are injected so tests can
 * drive them without a live DB / real identity provider.
 */
fun Application.module(
    readiness: ReadinessCheck = ReadinessCheck { true },
    verifier: ScoreAuthVerifier = RejectingScoreAuthVerifier,
    score: ScoreService = ScoreService { _, _, _ -> error("scoring not configured") },
) {
    install(ContentNegotiation) { json() }

    install(Authentication) {
        // Pluggable bearer auth for the score routes. MCG-10 fills the verifier;
        // an unrecognised/absent token yields null → Ktor responds 401.
        bearer("score") {
            authenticate { credential ->
                verifier.verify(credential.token)?.let { UserIdPrincipal(it.handle) }
            }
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

        // Authenticated score API (MCG-58): submit answers + timing, server re-scores.
        authenticate("score") {
            post("/scores") {
                val handle = call.principal<UserIdPrincipal>()!!.name
                val submission = call.receive<ScoreSubmission>()
                when (val outcome = score.submit(handle, submission, Instant.now())) {
                    is ScoreOutcome.Scored -> call.respond(outcome.result)
                    ScoreOutcome.WindowClosed -> call.respond(HttpStatusCode.Conflict, "leaderboard window is closed")
                    ScoreOutcome.UnknownPack -> call.respond(HttpStatusCode.NotFound, "unknown pack")
                }
            }
        }
    }
}
