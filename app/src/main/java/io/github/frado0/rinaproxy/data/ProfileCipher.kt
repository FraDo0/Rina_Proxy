package io.github.frado0.rinaproxy.data

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Encrypts proxy profiles (including credentials) at rest with an AES-256-GCM key held in
 * AndroidKeyStore.
 *
 * The key is generated on first use and never leaves the secure hardware (or the TEE-backed
 * software keystore), so a stolen backup or a copied data directory is not enough to read the
 * stored profiles — the ciphertext only decrypts on the device that encrypted it. This is why
 * device-to-device transfer of the datastore can no longer carry working profiles.
 *
 * Stored values use an envelope of `v1:<base64 iv>:<base64 ciphertext>`; anything without the
 * prefix is legacy plaintext from before this layer existed and is migrated on first read.
 */
object ProfileCipher {

    private const val KEY_ALIAS = "rinaproxy_profiles"
    private const val ANDROID_KEYSTORE = "AndroidKeyStore"
    private const val TRANSFORMATION = "AES/GCM/NoPadding"
    private const val GCM_TAG_BITS = 128
    private const val IV_BYTES = 12

    /** Prefix marking a value produced by [encrypt]; anything else is legacy plaintext. */
    private const val ENVELOPE_PREFIX = "v1:"

    fun encrypt(plain: String): String {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
        val iv = cipher.iv
        val ciphertext = cipher.doFinal(plain.toByteArray(Charsets.UTF_8))
        return ENVELOPE_PREFIX +
            Base64.encodeToString(iv, Base64.NO_WRAP) + ":" +
            Base64.encodeToString(ciphertext, Base64.NO_WRAP)
    }

    /**
     * Returns null when [stored] is legacy plaintext (not produced by [encrypt]) or when it
     * cannot be decrypted — e.g. a datastore moved to another device, whose keystore lacks the
     * generating key. Callers treat null as "start over with defaults".
     */
    fun decrypt(stored: String): String? {
        if (!stored.startsWith(ENVELOPE_PREFIX)) return null
        return runCatching {
            val parts = stored.removePrefix(ENVELOPE_PREFIX).split(':')
            if (parts.size != 2) return null
            val iv = Base64.decode(parts[0], Base64.NO_WRAP)
            if (iv.size != IV_BYTES) return null
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(GCM_TAG_BITS, iv))
            String(cipher.doFinal(Base64.decode(parts[1], Base64.NO_WRAP)), Charsets.UTF_8)
        }.getOrNull()
    }

    @Synchronized
    private fun getOrCreateKey(): SecretKey {
        val store = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        (store.getKey(KEY_ALIAS, null) as? SecretKey)?.let { return it }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        generator.init(
            KeyGenParameterSpec.Builder(
                KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build(),
        )
        return generator.generateKey()
    }
}
