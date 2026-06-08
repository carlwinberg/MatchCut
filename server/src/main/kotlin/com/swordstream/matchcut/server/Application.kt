package com.swordstream.matchcut.server

import com.swordstream.matchcut.server.auth.RejectingScoreAuthVerifier
import com.swordstream.matchcut.server.auth.ScoreAuthVerifier
import com.swordstream.matchcut.server.config.AppConfig
import com.swordstream.matchcut.server.db.isHealthy
import com.swordstream.matchcut.server.db.toDataSource
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.Application
import io.ktor.server.application.install
import io.ktor.server.auth.Authentication
import io.ktor.server.auth.UserIdPrincipal
import io.ktor.server.auth.authenticate
import io.ktor.server.auth.bearer
import io.ktor.server.engine.embeddedServer
import io.ktor.server.netty.Netty
import io.ktor.server.response.respond
import io.ktor.server.response.respondText
import io.ktor.server.routing.get
import io.ktor.server.routing.post
import io.ktor.server.routing.routing

/**
 * Score-backend service (MCG-54): DB-backed readiness + an authenticated score-API
 * skeleton. The scoring/leaderboard logic itself is MCG-11 — the score routes here
 * are stubs (501); the auth seam and the Postgres pool are real.
 */
fun main() {
    val config = AppConfig.fromEnv()
    val dataSource = config.toDataSource()
    // Migrations are NOT run on boot — they're a discrete deploy step (MCG-52/55).
    embeddedServer(Netty, port = config.port, host = "0.0.0.0") {
        module(
            readiness = ReadinessCheck { dataSource.isHealthy() },
            verifier = RejectingScoreAuthVerifier,
        )
    }.start(wait = true)
}

/** A readiness probe — true when the service's dependencies (the DB) are reachable. */
fun interface ReadinessCheck {
    fun isReady(): Boolean
}

/**
 * Wire the service. [readiness] and [verifier] are injected so tests can drive them
 * without a live DB / real identity provider. Defaults are safe: ready, and reject
 * all auth.
 */
fun Application.module(
    readiness: ReadinessCheck = ReadinessCheck { true },
    verifier: ScoreAuthVerifier = RejectingScoreAuthVerifier,
) {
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

        // Authenticated score API. The seam rejects unauthenticated requests (401);
        // the route bodies are stubs pending MCG-11.
        authenticate("score") {
            post("/scores") {
                call.respond(HttpStatusCode.NotImplemented, "scoring lands in MCG-11")
            }
        }
    }
}
