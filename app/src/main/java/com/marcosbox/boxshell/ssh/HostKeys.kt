package com.marcosbox.boxshell.ssh

import com.jcraft.jsch.HostKey
import com.jcraft.jsch.HostKeyRepository
import com.jcraft.jsch.UserInfo
import java.security.MessageDigest

/** Una chiave di server accettata: nome host ("host" oppure "[host]:porta"), tipo e chiave in base64. */
data class KnownKey(val host: String, val type: String, val key: String) {
    val fingerprint: String get() = fingerprint(java.util.Base64.getDecoder().decode(key))
}

interface KnownHostsStore {
    fun find(host: String): List<KnownKey>
    /** Salva la chiave. Con [replace] elimina prima quelle già note per lo stesso host. */
    fun save(key: KnownKey, replace: Boolean)
}

fun fingerprint(blob: ByteArray): String =
    "SHA256:" + java.util.Base64.getEncoder().withoutPadding().encodeToString(MessageDigest.getInstance("SHA-256").digest(blob))

fun keyType(blob: ByteArray): String {
    val n = java.nio.ByteBuffer.wrap(blob).int
    require(n in 1..64 && n + 4 <= blob.size)
    return String(blob, 4, n, Charsets.US_ASCII)
}

/**
 * Controllo della chiave del server: chi non è noto viene mostrato all'utente,
 * una chiave cambiata blocca la connessione finché l'utente non la sostituisce di proposito.
 */
internal class HostKeyChecker(private val store: KnownHostsStore, private val prompter: Prompter) : HostKeyRepository {
    @Volatile var rejected = false

    override fun check(host: String, key: ByteArray): Int {
        val k64 = java.util.Base64.getEncoder().encodeToString(key)
        val known = store.find(host)
        if (known.any { it.key == k64 }) return HostKeyRepository.OK
        val type = keyType(key)
        // Un tipo nuovo per un host già noto va trattato come un cambiamento: potrebbe essere un altro server.
        val old = known.firstOrNull { it.type == type } ?: known.firstOrNull()
        if (prompter.hostKey(host, type, fingerprint(key), old?.fingerprint)) {
            store.save(KnownKey(host, type, k64), replace = old != null)
            return HostKeyRepository.OK
        }
        rejected = true
        return if (old != null) HostKeyRepository.CHANGED else HostKeyRepository.NOT_INCLUDED
    }

    override fun add(hostkey: HostKey?, ui: UserInfo?) {}
    override fun remove(host: String?, type: String?) {}
    override fun remove(host: String?, type: String?, key: ByteArray?) {}
    override fun getKnownHostsRepositoryID() = "boxshell"
    override fun getHostKey(): Array<HostKey> = emptyArray()
    override fun getHostKey(host: String?, type: String?): Array<HostKey> {
        if (host == null) return emptyArray()
        return store.find(host).filter { type == null || it.type == type }
            .map { HostKey(it.host, java.util.Base64.getDecoder().decode(it.key)) }.toTypedArray()
    }
}
