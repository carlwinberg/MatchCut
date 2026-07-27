package com.swordstream.matchcut.identity

import kotlinx.cinterop.CPointer
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.alloc
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.reinterpret
import kotlinx.cinterop.usePinned
import kotlinx.cinterop.value
import platform.CoreFoundation.CFDataCreate
import platform.CoreFoundation.CFDataGetBytePtr
import platform.CoreFoundation.CFDataGetLength
import platform.CoreFoundation.CFDataRef
import platform.CoreFoundation.CFDictionaryCreateMutable
import platform.CoreFoundation.CFDictionarySetValue
import platform.CoreFoundation.CFErrorRefVar
import platform.CoreFoundation.CFNumberCreate
import platform.CoreFoundation.CFNumberRef
import platform.CoreFoundation.CFRelease
import platform.CoreFoundation.CFTypeRefVar
import platform.CoreFoundation.kCFAllocatorDefault
import platform.CoreFoundation.kCFBooleanTrue
import platform.CoreFoundation.kCFNumberIntType
import platform.Security.SecKeyCopyExternalRepresentation
import platform.Security.SecKeyCopyPublicKey
import platform.Security.SecKeyCreateRandomKey
import platform.Security.SecKeyCreateSignature
import platform.Security.SecKeyRef
import platform.Security.SecItemCopyMatching
import platform.Security.errSecSuccess
import platform.Security.kSecAttrApplicationTag
import platform.Security.kSecAttrIsPermanent
import platform.Security.kSecAttrKeySizeInBits
import platform.Security.kSecAttrKeyType
import platform.Security.kSecAttrKeyTypeECSECPrimeRandom
import platform.Security.kSecAttrTokenID
import platform.Security.kSecAttrTokenIDSecureEnclave
import platform.Security.kSecClass
import platform.Security.kSecClassKey
import platform.Security.kSecKeyAlgorithmECDSASignatureMessageX962SHA256
import platform.Security.kSecPrivateKeyAttrs
import platform.Security.kSecReturnRef
import platform.darwin.OSStatus
import platform.posix.memcpy

/**
 * iOS Keychain-backed device key (MCG-65/204): an EC P-256 signing key, Secure
 * Enclave-backed where available (real devices), falling back to a regular
 * software Keychain key where it isn't (Simulator, or devices without a Secure
 * Enclave) — the same "hardware-backed where available" posture as Android's
 * Keystore actual. Created once on first use and loaded thereafter; the private
 * key never leaves the Keychain/Secure Enclave.
 *
 * Built directly on CoreFoundation (CFDictionary/CFData), not Foundation's
 * NSDictionary/NSData — Security.framework's Kotlin/Native bindings take raw
 * CFDictionaryRef/CFDataRef, and Foundation's Kotlin wrappers don't bridge to
 * those without an explicit reinterpret, so it's simpler to stay in CF.
 *
 * [publicKey] must return true X.509 SubjectPublicKeyInfo DER bytes (matching
 * what Android's `PublicKey.encoded` produces) since the server parses it as
 * such — but `SecKeyCopyExternalRepresentation` only ever returns the *raw*
 * ANSI X9.63 EC point (0x04 || X || Y, 65 bytes for P-256), not an X.509
 * wrapper. [P256_X509_HEADER] is the fixed, standard 26-byte DER prefix for
 * "EC public key, P-256 curve" that turns that raw point into real X.509 SPKI.
 */
@OptIn(ExperimentalForeignApi::class)
class IosDeviceKeyStore(private val tag: String = DEFAULT_TAG) : DeviceKeyStore {

    private var cached: SecKeyRef? = null

    private fun privateKey(): SecKeyRef {
        cached?.let { return it }
        val key = loadPrivateKey() ?: createPrivateKey()
        cached = key
        return key
    }

    override fun publicKey(): ByteArray = memScoped {
        val priv = privateKey()
        val pub = SecKeyCopyPublicKey(priv) ?: error("SecKeyCopyPublicKey failed")
        val errorPtr = alloc<CFErrorRefVar>()
        val data = SecKeyCopyExternalRepresentation(pub, errorPtr.ptr)
            ?: error("SecKeyCopyExternalRepresentation failed: ${errorPtr.value}")
        val rawPoint = data.toByteArray()
        CFRelease(data)
        P256_X509_HEADER + rawPoint
    }

    override fun sign(data: ByteArray): ByteArray = memScoped {
        val priv = privateKey()
        val errorPtr = alloc<CFErrorRefVar>()
        val cfData = data.toCFData()
        val signature = SecKeyCreateSignature(
            priv,
            kSecKeyAlgorithmECDSASignatureMessageX962SHA256,
            cfData,
            errorPtr.ptr,
        ) ?: error("SecKeyCreateSignature failed: ${errorPtr.value}")
        CFRelease(cfData)
        val result = signature.toByteArray()
        CFRelease(signature)
        result
    }

    private fun loadPrivateKey(): SecKeyRef? = memScoped {
        val tagData = tag.encodeToByteArray().toCFData()
        val query = CFDictionaryCreateMutable(null, 4, null, null)
        CFDictionarySetValue(query, kSecClass, kSecClassKey)
        CFDictionarySetValue(query, kSecAttrApplicationTag, tagData)
        CFDictionarySetValue(query, kSecAttrKeyType, kSecAttrKeyTypeECSECPrimeRandom)
        CFDictionarySetValue(query, kSecReturnRef, kCFBooleanTrue)

        val result = alloc<CFTypeRefVar>()
        val status: OSStatus = SecItemCopyMatching(query, result.ptr)
        CFRelease(tagData)
        CFRelease(query)
        if (status == errSecSuccess) result.value as SecKeyRef? else null
    }

    private fun createPrivateKey(): SecKeyRef {
        // Try Secure Enclave first (real devices); fall back to a software key —
        // the Simulator (and some older devices) has no Secure Enclave at all.
        createPrivateKey(secureEnclave = true)?.let { return it }
        return createPrivateKey(secureEnclave = false)
            ?: error("Failed to generate a device key even without Secure Enclave")
    }

    private fun createPrivateKey(secureEnclave: Boolean): SecKeyRef? = memScoped {
        val tagData = tag.encodeToByteArray().toCFData()
        val privateAttrs = CFDictionaryCreateMutable(null, 2, null, null)
        CFDictionarySetValue(privateAttrs, kSecAttrIsPermanent, kCFBooleanTrue)
        CFDictionarySetValue(privateAttrs, kSecAttrApplicationTag, tagData)

        val keySizeValue = alloc<kotlinx.cinterop.IntVar>()
        keySizeValue.value = 256
        val keySizeNumber: CFNumberRef? = CFNumberCreate(null, kCFNumberIntType, keySizeValue.ptr)

        val attrs = CFDictionaryCreateMutable(null, 4, null, null)
        CFDictionarySetValue(attrs, kSecAttrKeyType, kSecAttrKeyTypeECSECPrimeRandom)
        CFDictionarySetValue(attrs, kSecAttrKeySizeInBits, keySizeNumber)
        CFDictionarySetValue(attrs, kSecPrivateKeyAttrs, privateAttrs)
        if (secureEnclave) {
            CFDictionarySetValue(attrs, kSecAttrTokenID, kSecAttrTokenIDSecureEnclave)
        }

        val errorPtr = alloc<CFErrorRefVar>()
        val key = SecKeyCreateRandomKey(attrs, errorPtr.ptr)

        CFRelease(attrs)
        CFRelease(privateAttrs)
        CFRelease(tagData)
        keySizeNumber?.let { CFRelease(it) }

        key
    }

    private companion object {
        const val DEFAULT_TAG = "com.swordstream.matchcut.device.v1"

        // SEQUENCE { SEQUENCE { OID id-ecPublicKey, OID prime256v1 }, BIT STRING(65-byte point) }
        val P256_X509_HEADER = byteArrayOf(
            0x30, 0x59, 0x30, 0x13,
            0x06, 0x07, 0x2a.toByte(), 0x86.toByte(), 0x48.toByte(), 0xce.toByte(), 0x3d, 0x02, 0x01,
            0x06, 0x08, 0x2a.toByte(), 0x86.toByte(), 0x48.toByte(), 0xce.toByte(), 0x3d, 0x03, 0x01, 0x07,
            0x03, 0x42, 0x00,
        )
    }
}

actual fun platformDeviceKeyStore(): DeviceKeyStore = IosDeviceKeyStore()

@OptIn(ExperimentalForeignApi::class)
private fun ByteArray.toCFData(): CFDataRef = usePinned {
    CFDataCreate(kCFAllocatorDefault, it.addressOf(0).reinterpret(), this.size.toLong())!!
}

@OptIn(ExperimentalForeignApi::class)
private fun CFDataRef.toByteArray(): ByteArray {
    val length = CFDataGetLength(this).toInt()
    val bytePtr = CFDataGetBytePtr(this)
    val result = ByteArray(length)
    if (length > 0 && bytePtr != null) {
        result.usePinned {
            memcpy(it.addressOf(0), bytePtr, length.toULong())
        }
    }
    return result
}
