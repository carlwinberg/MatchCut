package com.swordstream.matchcut.server.pack

import com.sun.net.httpserver.HttpServer
import java.net.InetSocketAddress
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

/**
 * Serves the real fixture manifest + pack from an in-process HTTP server and proves
 * PackFetcher downloads, finds the entry, and verifies integrity — and FAILS CLOSED
 * when the manifest's sha256 doesn't match the bytes.
 */
class PackFetcherTest {

    private lateinit var server: HttpServer
    private lateinit var baseUrl: String
    private val packBytes = res("/packs/noir_shadows_2026-w23-1.sqlite")

    private fun res(path: String) = javaClass.getResourceAsStream(path)!!.readBytes()

    private fun start(manifest: ByteArray) {
        server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/manifest.json") { ex ->
            ex.sendResponseHeaders(200, manifest.size.toLong())
            ex.responseBody.use { it.write(manifest) }
        }
        server.createContext("/noir_shadows_2026-w23-1.sqlite") { ex ->
            ex.sendResponseHeaders(200, packBytes.size.toLong())
            ex.responseBody.use { it.write(packBytes) }
        }
        server.start()
        baseUrl = "http://127.0.0.1:${server.address.port}/"
    }

    @AfterTest fun stop() { if (::server.isInitialized) server.stop(0) }

    @Test
    fun fetches_and_verifies_the_pack() {
        start(res("/packs/manifest.json"))
        val bytes = PackFetcher(baseUrl).fetchVerifiedPack("noir_shadows_2026-w23", 1)
        assertEquals(packBytes.toList(), bytes.toList())
    }

    @Test
    fun fails_closed_on_sha256_mismatch() {
        // A manifest claiming a bogus checksum for the (real) pack bytes.
        val tampered = """
            {"manifestVersion":1,"packs":[{"id":"noir_shadows_2026-w23","packVersion":1,
            "file":"noir_shadows_2026-w23-1.sqlite","size":${packBytes.size},
            "sha256":"0000000000000000000000000000000000000000000000000000000000000000"}]}
        """.trimIndent().toByteArray()
        start(tampered)
        assertFailsWith<IllegalArgumentException> {
            PackFetcher(baseUrl).fetchVerifiedPack("noir_shadows_2026-w23", 1)
        }
    }
}
