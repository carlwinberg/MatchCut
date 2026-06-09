package com.swordstream.matchcut.identity

import java.security.KeyPairGenerator
import java.security.Signature

/**
 * Software EC device key for unit tests (the Android Keystore one can't run off-device).
 * Same interface + the same ECDSA scheme, so it exercises the real sign/encode path.
 */
class JvmDeviceKeyStore : DeviceKeyStore {
    private val keyPair = KeyPairGenerator.getInstance("EC").apply { initialize(256) }.generateKeyPair()

    override fun publicKey(): ByteArray = keyPair.public.encoded

    override fun sign(data: ByteArray): ByteArray =
        Signature.getInstance("SHA256withECDSA").run {
            initSign(keyPair.private)
            update(data)
            sign()
        }
}
