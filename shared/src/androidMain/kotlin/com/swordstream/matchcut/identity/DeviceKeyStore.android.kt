package com.swordstream.matchcut.identity

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.PrivateKey
import java.security.PublicKey
import java.security.Signature
import java.security.spec.ECGenParameterSpec

/**
 * Android Keystore-backed device key (MCG-65): a hardware-backed (where available)
 * EC P-256 signing key, created once on first use and loaded thereafter. The private
 * key never leaves the Keystore.
 */
class AndroidDeviceKeyStore(private val alias: String = DEFAULT_ALIAS) : DeviceKeyStore {

    private val keyStore: KeyStore = KeyStore.getInstance(ANDROID_KEY_STORE).apply { load(null) }

    private fun loadOrCreate(): Pair<PublicKey, PrivateKey> {
        (keyStore.getEntry(alias, null) as? KeyStore.PrivateKeyEntry)?.let {
            return it.certificate.publicKey to it.privateKey
        }
        val generator = KeyPairGenerator.getInstance(KeyProperties.KEY_ALGORITHM_EC, ANDROID_KEY_STORE)
        generator.initialize(
            KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_SIGN)
                .setAlgorithmParameterSpec(ECGenParameterSpec("secp256r1"))
                .setDigests(KeyProperties.DIGEST_SHA256)
                .build(),
        )
        val kp = generator.generateKeyPair()
        return kp.public to kp.private
    }

    override fun publicKey(): ByteArray = loadOrCreate().first.encoded // X.509

    override fun sign(data: ByteArray): ByteArray =
        Signature.getInstance(SIGNATURE_ALGORITHM).run {
            initSign(loadOrCreate().second)
            update(data)
            sign()
        }

    private companion object {
        const val ANDROID_KEY_STORE = "AndroidKeyStore"
        const val SIGNATURE_ALGORITHM = "SHA256withECDSA"
        const val DEFAULT_ALIAS = "matchcut.device.v1"
    }
}

actual fun platformDeviceKeyStore(): DeviceKeyStore = AndroidDeviceKeyStore()
