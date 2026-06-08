package com.swordstream.matchcut.data

import io.ktor.client.HttpClient
import io.ktor.client.engine.HttpClientEngine

/** Platform-provided Ktor engine. Android actual = OkHttp; iOS actual lands in MCG-21. */
expect fun httpClientEngine(): HttpClientEngine

/**
 * No-op Ktor client for the scaffold — proves the client constructs (MCG-22).
 * Real pack sync (MCG-4) and score submission / leaderboard (MCG-11) configure it.
 */
fun createHttpClient(): HttpClient = HttpClient(httpClientEngine())
