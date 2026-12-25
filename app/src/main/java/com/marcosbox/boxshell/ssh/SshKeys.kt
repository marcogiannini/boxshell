package com.marcosbox.boxshell.ssh

import com.jcraft.jsch.JSch
import com.jcraft.jsch.KeyPair
import java.io.ByteArrayOutputStream

/** Generazione e lettura delle chiavi dell'utente. */
object SshKeys {
    enum class Type(val label: String, val jsch: Int, val bits: Int) {
        ED25519("Ed25519", KeyPair.ED25519, 256),
        ECDSA("ECDSA P-256", KeyPair.ECDSA, 256),
        RSA("RSA 4096", KeyPair.RSA, 4096),
    }

    class Info(val type: String, val publicKey: String, val fingerprint: String, val encrypted: Boolean)

    /** Restituisce la chiave privata nel formato OpenSSH, protetta se c'è una passphrase. */
    fun generate(type: Type, comment: String, passphrase: String?): ByteArray {
        val kp = KeyPair.genKeyPair(JSch(), type.jsch, type.bits)
        kp.publicKeyComment = comment
        val out = ByteArrayOutputStream()
        kp.writeOpenSSHv1PrivateKey(out, passphrase?.takeIf { it.isNotEmpty() }?.toByteArray())
        return out.toByteArray()
    }

    /** Con le chiavi PuTTY una passphrase errata produce dati senza senso, e JSch può inciampare invece di dire di no. */
    private fun unlocks(kp: KeyPair, passphrase: String): Boolean = try { kp.decrypt(passphrase) } catch (e: RuntimeException) { false }

    /** true se la passphrase apre la chiave. */
    fun check(privateKey: ByteArray, passphrase: String): Boolean = unlocks(KeyPair.load(JSch(), privateKey, null), passphrase)

    /** Legge una chiave privata. Lancia un'eccezione se non è valida o se la passphrase non va bene. */
    fun inspect(privateKey: ByteArray, comment: String, passphrase: String? = null): Info {
        val kp = KeyPair.load(JSch(), privateKey, null)
        val encrypted = kp.isEncrypted
        if (encrypted && passphrase != null && !unlocks(kp, passphrase)) throw IllegalArgumentException("passphrase")
        val blob = kp.publicKeyBlob ?: throw IllegalArgumentException(if (encrypted) "passphrase" else "key")
        val type = keyType(blob)
        val b64 = java.util.Base64.getEncoder().encodeToString(blob)
        return Info(type, "$type $b64 ${comment.replace(Regex("\\s+"), "-")}".trim(), fingerprint(blob), encrypted)
    }
}
