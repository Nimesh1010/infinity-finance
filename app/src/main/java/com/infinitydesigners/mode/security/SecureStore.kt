package com.infinitydesigners.mode.security

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/** Small secrets (database passphrase, PIN hash) encrypted with an AES-GCM key in the Android Keystore. */
class SecureStore(context: Context) {
    private val prefs = context.getSharedPreferences("mode_secure_store", Context.MODE_PRIVATE)
    private val alias = "mode_master_key"

    private fun key(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getEntry(alias, null) as? KeyStore.SecretKeyEntry)?.let { return it.secretKey }
        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        gen.init(
            KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build()
        )
        return gen.generateKey()
    }

    fun put(name: String, value: String?) {
        if (value == null) { prefs.edit().remove(name).commit(); return }
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.ENCRYPT_MODE, key())
        val enc = c.doFinal(value.toByteArray(Charsets.UTF_8))
        val packed = Base64.encodeToString(c.iv, Base64.NO_WRAP) + ":" + Base64.encodeToString(enc, Base64.NO_WRAP)
        prefs.edit().putString(name, packed).commit()
    }

    fun get(name: String): String? {
        val packed = prefs.getString(name, null) ?: return null
        return try {
            val parts = packed.split(":")
            val iv = Base64.decode(parts[0], Base64.NO_WRAP)
            val data = Base64.decode(parts[1], Base64.NO_WRAP)
            val c = Cipher.getInstance("AES/GCM/NoPadding")
            c.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, iv))
            String(c.doFinal(data), Charsets.UTF_8)
        } catch (e: Exception) {
            null
        }
    }

    /** Returns the database passphrase, creating a random 32-byte one on first use. */
    fun databasePassphrase(): ByteArray {
        val existing = get(DB_KEY)
        if (existing != null) return Base64.decode(existing, Base64.NO_WRAP)
        val bytes = ByteArray(32).also { SecureRandom().nextBytes(it) }
        put(DB_KEY, Base64.encodeToString(bytes, Base64.NO_WRAP))
        return bytes
    }

    fun hasPin(): Boolean = get(PIN) != null

    fun setPin(pin: String?) {
        if (pin == null) { put(PIN, null); return }
        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
        put(PIN, Base64.encodeToString(salt, Base64.NO_WRAP) + "$" + hash(salt, pin))
    }

    fun checkPin(pin: String): Boolean {
        val stored = get(PIN) ?: return false
        val parts = stored.split("$")
        if (parts.size != 2) return false
        val salt = Base64.decode(parts[0], Base64.NO_WRAP)
        return MessageDigest.isEqual(hash(salt, pin).toByteArray(), parts[1].toByteArray())
    }

    private fun hash(salt: ByteArray, pin: String): String {
        val spec = PBEKeySpec(pin.toCharArray(), salt, 60_000, 256)
        val bytes = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        return Base64.encodeToString(bytes, Base64.NO_WRAP)
    }

    companion object {
        private const val PIN = "pin_hash"
        private const val DB_KEY = "db_passphrase"
    }
}

/** Password-based encryption for exported backups (PBKDF2 + AES-256-GCM). */
object BackupCrypto {
    private const val ITER = 120_000

    fun derive(password: String, salt: ByteArray): SecretKeySpec {
        val spec = PBEKeySpec(password.toCharArray(), salt, ITER, 256)
        val bytes = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        return SecretKeySpec(bytes, "AES")
    }

    /** Returns salt, iv, ciphertext (Base64). */
    fun encrypt(password: String, plain: String): Triple<String, String, String> {
        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
        val iv = ByteArray(12).also { SecureRandom().nextBytes(it) }
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.ENCRYPT_MODE, derive(password, salt), GCMParameterSpec(128, iv))
        val enc = c.doFinal(plain.toByteArray(Charsets.UTF_8))
        val b = { x: ByteArray -> Base64.encodeToString(x, Base64.NO_WRAP) }
        return Triple(b(salt), b(iv), b(enc))
    }

    /** Throws if the password is wrong or the data was altered. */
    fun decrypt(password: String, salt: String, iv: String, data: String): String {
        val d = { x: String -> Base64.decode(x, Base64.NO_WRAP) }
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.DECRYPT_MODE, derive(password, d(salt)), GCMParameterSpec(128, d(iv)))
        return String(c.doFinal(d(data)), Charsets.UTF_8)
    }
}
