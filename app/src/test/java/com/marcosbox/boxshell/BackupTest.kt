package com.marcosbox.boxshell

import com.marcosbox.boxshell.data.Backup
import com.marcosbox.boxshell.term.Terminal
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class BackupTest {
    @Test fun sealed() {
        val data = "host e chiavi àè".toByteArray()
        val f = Backup.seal(data, "una password")
        assertArrayEquals(data, Backup.open(f, "una password"))
        assertThrows(Backup.WrongPassword::class.java) { Backup.open(f, "un'altra") }
        f[f.size - 1] = (f.last() + 1).toByte()
        assertThrows(Backup.WrongPassword::class.java) { Backup.open(f, "una password") }
        assertThrows(Backup.NotABackup::class.java) { Backup.open("ciao".toByteArray(), "x") }
    }

    @Test fun search() {
        val t = Terminal(10, 4)
        t.feed("Errore uno\r\nabcdefghERRORE due\r\n漢字errore\r\n1\r\n2\r\n3\r\n4\r\n")
        val h = t.search("errore")
        assertEquals(listOf(0L, 1L, 3L), h.map { it.line1 })
        assertEquals(2L, h[1].line2) // a cavallo di due righe
        assertEquals(4, h[2].col1) // dopo due caratteri larghi
    }
}
