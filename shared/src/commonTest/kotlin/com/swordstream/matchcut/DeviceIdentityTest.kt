package com.swordstream.matchcut

import com.swordstream.matchcut.data.ScoreApiClient
import com.swordstream.matchcut.identity.DeviceIdentity
import com.swordstream.matchcut.identity.DeviceKeyStore
import com.swordstream.matchcut.protocol.DeviceAssertion
import com.swordstream.matchcut.protocol.handleFor
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.test.runTest
import okio.ByteString.Companion.toByteString
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Fake key store — fixed bytes, no real crypto (the stub server doesn't verify). */
private class FakeKeyStore(
    val pub: ByteArray = byteArrayOf(1, 2, 3, 4, 5, 6),
    val sig: ByteArray = byteArrayOf(7, 7, 7, 7),
) : DeviceKeyStore {
    override fun publicKey() = pub
    override fun sign(data: ByteArray) = sig
}

class DeviceIdentityTest {

    private val store = FakeKeyStore()
    // Fixed nonce so two mints are byte-identical (the bearer-credential test below
    // compares against a freshly minted token); production uses a random nonce.
    private val identity = DeviceIdentity(store, now = { 1_700_000_000_000 }, nonce = { "fixed-nonce" })

    @Test
    fun handle_is_derived_from_the_device_public_key() {
        assertEquals(handleFor(store.pub), identity.handle)
    }

    @Test
    fun mints_an_assertion_carrying_the_public_key_and_signature() {
        val parsed = DeviceAssertion.parse(identity.mintAssertion())!!
        assertEquals(store.pub.toByteString().base64Url(), parsed.payload.pk)
        assertEquals(1_700_000_000_000, parsed.payload.iat)
        assertEquals("fixed-nonce", parsed.payload.jti)
        assertEquals(DeviceAssertion.AUDIENCE, parsed.payload.aud)
        assertTrue(store.sig.contentEquals(parsed.signature))
    }

    @Test
    fun token_provider_attaches_the_assertion_as_a_bearer_credential() = runTest {
        var seenAuth: String? = null
        val engine = MockEngine { request ->
            seenAuth = request.headers[HttpHeaders.Authorization]
            respond("", HttpStatusCode.NoContent, headersOf(HttpHeaders.ContentType, "application/json"))
        }
        val api = ScoreApiClient(HttpClient(engine), "https://api.test/", identity.asTokenProvider())
        assertTrue(api.register())
        assertEquals("Bearer ${identity.mintAssertion()}", seenAuth)
    }
}

class RegisterTest {

    private fun client(status: HttpStatusCode, token: String?) =
        ScoreApiClient(
            HttpClient(MockEngine { respond("", status, headersOf(HttpHeaders.ContentType, "application/json")) }),
            "https://api.test/",
            { token },
        )

    @Test
    fun register_is_true_on_success() = runTest {
        assertTrue(client(HttpStatusCode.NoContent, "tok").register())
    }

    @Test
    fun register_is_false_without_a_token_or_on_error() = runTest {
        assertFalse(client(HttpStatusCode.NoContent, null).register())
        assertFalse(client(HttpStatusCode.InternalServerError, "tok").register())
    }
}
