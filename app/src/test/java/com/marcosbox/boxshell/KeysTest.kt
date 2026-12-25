package com.marcosbox.boxshell

import com.marcosbox.boxshell.ssh.SshKeys
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/** Chiavi PuTTY versione 2 e 3, con e senza passphrase, con gli a capo di Linux e di Windows. */
class KeysTest {
    private fun file(name: String, crlf: Boolean): ByteArray {
        val t = javaClass.getResource("/chiavi/$name")!!.readText().replace("\r", "")
        return (if (crlf) t.replace("\n", "\r\n") else t).toByteArray()
    }

    @Test fun putty() {
        for (v in 2..3) for ((n, type) in listOf("ed25519" to "ssh-ed25519", "rsa" to "ssh-rsa")) for (crlf in listOf(false, true)) {
            val plain = SshKeys.inspect(file("putty$v-$n.ppk", crlf), "prova")
            assertEquals(type, plain.type); assertFalse(plain.encrypted)
            val locked = file("putty$v-$n-cifrata.ppk", crlf)
            val i = SshKeys.inspect(locked, "prova", "segreta")
            assertTrue(i.encrypted); assertEquals(plain.publicKey, i.publicKey)
            try { SshKeys.inspect(locked, "prova", "errata"); fail("passphrase errata accettata") }
            catch (e: IllegalArgumentException) { assertEquals("passphrase", e.message) }
        }
    }
}
