package com.infinitygroup.discipline.security

import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/** Password-based protection for the PIN and for backup files. No Android dependencies. */
object PasswordCrypto {
    private const val SALT = 16
    private const val IV = 12
    const val PIN_ITERATIONS = 150_000
    const val BACKUP_ITERATIONS = 310_000
    private val MAGIC = "INFINITY-BACKUP-1".toByteArray()

    private fun derive(password: CharArray, salt: ByteArray, iterations: Int): ByteArray {
        val spec = PBEKeySpec(password, salt, iterations, 256)
        return try {
            SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
    }

    private fun random(size: Int) = ByteArray(size).also(SecureRandom()::nextBytes)

    /** Salt followed by the derived hash. */
    fun hashPin(pin: String, iterations: Int = PIN_ITERATIONS): ByteArray {
        val salt = random(SALT)
        return salt + derive(pin.toCharArray(), salt, iterations)
    }

    fun verifyPin(pin: String, record: ByteArray, iterations: Int = PIN_ITERATIONS): Boolean {
        val salt = record.copyOfRange(0, SALT)
        return MessageDigest.isEqual(derive(pin.toCharArray(), salt, iterations), record.copyOfRange(SALT, record.size))
    }

    fun encrypt(plain: ByteArray, password: String, iterations: Int = BACKUP_ITERATIONS): ByteArray {
        val salt = random(SALT)
        val iv = random(IV)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(derive(password.toCharArray(), salt, iterations), "AES"), GCMParameterSpec(128, iv))
        cipher.updateAAD(MAGIC)
        return MAGIC + salt + iv + cipher.doFinal(plain)
    }

    class NotABackup : Exception()

    /** Throws [NotABackup] for foreign files and AEADBadTagException for a wrong password or damaged file. */
    fun decrypt(file: ByteArray, password: String, iterations: Int = BACKUP_ITERATIONS): ByteArray {
        val header = MAGIC.size + SALT + IV
        if (file.size <= header || !file.copyOfRange(0, MAGIC.size).contentEquals(MAGIC)) throw NotABackup()
        val salt = file.copyOfRange(MAGIC.size, MAGIC.size + SALT)
        val iv = file.copyOfRange(MAGIC.size + SALT, header)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(derive(password.toCharArray(), salt, iterations), "AES"), GCMParameterSpec(128, iv))
        cipher.updateAAD(MAGIC)
        return cipher.doFinal(file, header, file.size - header)
    }
}
