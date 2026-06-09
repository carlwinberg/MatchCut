package com.swordstream.matchcut.identity

/**
 * An anonymous device signing key in platform secure storage (MCG-65). First use
 * creates an EC (P-256) keypair; later uses load it. The public key is the
 * pseudonymous identity; there is no sign-in and no PII.
 *
 * - Android: Android Keystore (hardware-backed where available).
 * - iOS: Keychain (stubbed — iOS is not shipped in v1).
 */
interface DeviceKeyStore {
    /** The device public key as X.509 SubjectPublicKeyInfo bytes (load-or-create). */
    fun publicKey(): ByteArray

    /** Sign [data] with the device private key — ECDSA (SHA256withECDSA), DER-encoded. */
    fun sign(data: ByteArray): ByteArray
}

/** The platform-backed device key store (Android Keystore / iOS Keychain). */
expect fun platformDeviceKeyStore(): DeviceKeyStore
