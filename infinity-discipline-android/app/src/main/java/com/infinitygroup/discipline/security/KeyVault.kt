package com.infinitygroup.discipline.security

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.io.File
import java.security.KeyStore
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** Wraps small secrets with an AES key that never leaves the Android Keystore. */
class KeyVault(context: Context) {
    private val keyFile = File(context.noBackupFilesDir, "db.key")

    private fun masterKey(): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (store.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        val spec = KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").run {
            init(spec)
            generateKey()
        }
    }

    fun seal(plain: ByteArray): ByteArray {
        val cipher = Cipher.getInstance(TRANSFORMATION).apply { init(Cipher.ENCRYPT_MODE, masterKey()) }
        return cipher.iv + cipher.doFinal(plain)
    }

    fun open(sealed: ByteArray): ByteArray {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, masterKey(), GCMParameterSpec(128, sealed, 0, IV_BYTES))
        return cipher.doFinal(sealed, IV_BYTES, sealed.size - IV_BYTES)
    }

    /** Random 256-bit database key in SQLCipher's raw key form. */
    @Synchronized
    fun databaseKey(): ByteArray {
        val raw = if (keyFile.exists()) open(keyFile.readBytes()) else {
            ByteArray(32).also(SecureRandom()::nextBytes).also { key ->
                val temp = File(keyFile.path + ".tmp")
                temp.writeBytes(seal(key))
                check(temp.renameTo(keyFile)) { "Could not store the database key" }
            }
        }
        return ("x'" + raw.joinToString("") { "%02x".format(it) } + "'").toByteArray()
    }

    fun destroy() {
        keyFile.delete()
    }

    private companion object {
        const val ALIAS = "infinity_master"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val IV_BYTES = 12
    }
}
