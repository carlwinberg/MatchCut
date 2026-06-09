package com.swordstream.matchcut.identity

/**
 * iOS device key — Keychain + Secure Enclave (MCG-65). Stubbed: iOS is not shipped
 * in v1, so this only has to compile. The real implementation (SecKeyCreateRandomKey
 * with kSecAttrTokenIDSecureEnclave, ECDSA signing via SecKeyCreateSignature) lands
 * when iOS ships.
 */
class IosDeviceKeyStore : DeviceKeyStore {
    override fun publicKey(): ByteArray =
        TODO("iOS Keychain device key — iOS is not shipped in v1 (MCG-10)")

    override fun sign(data: ByteArray): ByteArray =
        TODO("iOS Keychain signing — iOS is not shipped in v1 (MCG-10)")
}

actual fun platformDeviceKeyStore(): DeviceKeyStore = IosDeviceKeyStore()
