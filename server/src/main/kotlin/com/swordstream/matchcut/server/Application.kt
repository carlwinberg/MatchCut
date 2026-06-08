package com.swordstream.matchcut.server

import io.ktor.server.application.Application
import io.ktor.server.engine.embeddedServer
import io.ktor.server.netty.Netty
import io.ktor.server.response.respondText
import io.ktor.server.routing.get
import io.ktor.server.routing.routing

/**
 * Ktor service skeleton (MCG-24) — a buildable health endpoint, no real logic.
 * Score submission / re-scoring / leaderboard are MCG-11; EU infra (Scaleway,
 * Postgres, Terraform) is MCG-9. Match Cut has no infrastructure yet.
 */
fun main() {
    embeddedServer(Netty, port = 8080, host = "0.0.0.0") {
        module()
    }.start(wait = true)
}

fun Application.module() {
    routing {
        get("/health") {
            call.respondText("ok")
        }
    }
}
