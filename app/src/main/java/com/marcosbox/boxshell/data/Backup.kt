package com.marcosbox.boxshell.data

import java.nio.ByteBuffer
import java.security.SecureRandom
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * File di backup: AES-256-GCM con una chiave ricavata dalla password (PBKDF2-HMAC-SHA256).
 * Formato: «BOXSHELL», versione (1 byte), giri di PBKDF2 (4), sale (16), nonce (12), dati cifrati.
 */
object Backup {
    class WrongPassword : Exception()
    class NotABackup : Exception()

    private val MAGIC = "BOXSHELL".toByteArray()
    private const val VERSION: Byte = 1
    private const val ROUNDS = 600_000
    private const val HEAD = 8 + 1 + 4 + 16 + 12

    private fun key(password: String, salt: ByteArray, rounds: Int): SecretKeySpec {
        val spec = PBEKeySpec(password.toCharArray(), salt, rounds, 256)
        return SecretKeySpec(SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded, "AES")
    }

    fun seal(data: ByteArray, password: String): ByteArray {
        val r = SecureRandom()
        val salt = ByteArray(16).also { r.nextBytes(it) }
        val nonce = ByteArray(12).also { r.nextBytes(it) }
        val head = ByteBuffer.allocate(HEAD).put(MAGIC).put(VERSION).putInt(ROUNDS).put(salt).put(nonce).array()
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.ENCRYPT_MODE, key(password, salt, ROUNDS), GCMParameterSpec(128, nonce))
        c.updateAAD(head)
        return head + c.doFinal(data)
    }

    fun open(file: ByteArray, password: String): ByteArray {
        if (file.size < HEAD + 16 || !file.copyOf(8).contentEquals(MAGIC) || file[8] != VERSION) throw NotABackup()
        val b = ByteBuffer.wrap(file, 9, HEAD - 9)
        val rounds = b.int
        if (rounds !in 1..10_000_000) throw NotABackup()
        val salt = ByteArray(16).also { b.get(it) }
        val nonce = ByteArray(12).also { b.get(it) }
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.DECRYPT_MODE, key(password, salt, rounds), GCMParameterSpec(128, nonce))
        c.updateAAD(file, 0, HEAD)
        return try { c.doFinal(file, HEAD, file.size - HEAD) } catch (e: AEADBadTagException) { throw WrongPassword() }
    }
}
