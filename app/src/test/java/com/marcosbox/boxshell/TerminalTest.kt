package com.marcosbox.boxshell

import com.marcosbox.boxshell.data.Address
import com.marcosbox.boxshell.term.CharWidth
import com.marcosbox.boxshell.term.Frame
import com.marcosbox.boxshell.term.GuidedScreen
import com.marcosbox.boxshell.term.Key
import com.marcosbox.boxshell.term.Keys
import com.marcosbox.boxshell.term.ScreenReader
import com.marcosbox.boxshell.term.Style
import com.marcosbox.boxshell.term.Terminal
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TerminalTest {
    private val esc = "\u001b"

    private fun row(t: Terminal, r: Int) = t.screenText()[r].trimEnd()
    private fun all(t: Terminal) = t.lineRange().let { t.text(it.first, 0, it.last, 9999) }.trimEnd()

    @Test fun testoEAcapo() {
        val t = Terminal(10, 3)
        t.feed("0123456789ab\r\nfine")
        assertEquals("0123456789", row(t, 0)); assertEquals("ab", row(t, 1)); assertEquals("fine", row(t, 2))
    }

    @Test fun utf8SpezzatoTraDueBlocchi() {
        val t = Terminal(10, 2)
        val b = "però 世".toByteArray()
        for (x in b) t.feed(byteArrayOf(x), 0, 1)
        assertEquals("però 世", row(t, 0))
        assertEquals(7, t.cursorX)
    }

    @Test fun colori() {
        val t = Terminal(10, 1)
        t.feed("$esc[1;31mA$esc[38;5;200mB$esc[38;2;1;2;3mC$esc[38:2::4:5:6mD$esc[0mE")
        val f = Frame(); t.snapshot(f, 0)
        assertEquals(1, Style.fg(f.st[0])); assertTrue(f.st[0] and Style.BOLD != 0L)
        assertEquals(200, Style.fg(f.st[1]))
        assertEquals(Style.RGB or 0x010203, Style.fg(f.st[2])); assertEquals(Style.RGB or 0x040506, Style.fg(f.st[3]))
        assertEquals(Style.DEFAULT, f.st[4])
    }

    @Test fun ridimensionareNonPerdeTesto() {
        val t = Terminal(40, 6)
        for (i in 0 until 40) t.feed("riga$i " + "x".repeat(i * 3) + "世界\r\n")
        t.feed("prompt$ ")
        val before = all(t)
        for ((c, r) in listOf(23 to 6, 80 to 20, 17 to 3, 40 to 6)) { t.resize(c, r); assertEquals(before, all(t)) }
    }

    @Test fun aprireLaTastieraDopoClearNonRiportaIlVecchioTesto() {
        val t = Terminal(20, 20)
        for (i in 0 until 50) t.feed("l$i\r\n")
        t.feed("$esc[H$esc[2J$ ")
        t.resize(20, 9); t.resize(20, 20)
        assertEquals("$", row(t, 0))
    }

    @Test fun schermoAlternativo() {
        val t = Terminal(10, 3)
        t.feed("shell$esc[?1049h$esc[Hvim")
        assertTrue(t.altScreen); assertEquals("vim", row(t, 0))
        t.feed("$esc[?1049l")
        assertFalse(t.altScreen); assertEquals("shell", row(t, 0)); assertEquals(5, t.cursorX)
    }

    @Test fun risposte() {
        val t = Terminal(10, 5)
        val out = StringBuilder()
        t.listener = object : Terminal.Listener { override fun reply(data: ByteArray) { out.append(String(data)) } }
        t.feed("$esc[3;4H$esc[6n")
        assertEquals("$esc[3;4R", out.toString())
    }

    @Test fun incollaNonPuoUscireDallaProtezione() {
        val s = String(Keys.paste("a$esc[201~\nrm", true))
        assertEquals("$esc[200~a[201~\rrm$esc[201~", s)
    }

    @Test fun tasti() {
        assertArrayEquals("${esc}OA".toByteArray(), Keys.encode(Key.UP, false, false, false, true))
        assertArrayEquals("$esc[1;5D".toByteArray(), Keys.encode(Key.LEFT, true, false, false, false))
        assertArrayEquals(byteArrayOf(3), Keys.text("c", ctrl = true, alt = false))
        assertArrayEquals(byteArrayOf(27, 'f'.code.toByte()), Keys.text("f", ctrl = false, alt = true))
    }

    private fun screen(vararg l: String) = Terminal(40, 16).also { it.feed(l.joinToString("\r\n")) }.guided()

    @Test fun riconosceIlMenuDelGestionale() {
        val s = screen("FONDEDIL S.R.L.", "", "1 MAGAZZINO", "2 SPEDIZIONE", "4 SPED DIRETTA", "5 ACCETTAZIONE", "6 INVENTARIO",
            "7 UTILITY", "8 CAMBIO OPERATORE", "", "SCELTA:")!!
        assertEquals("FONDEDIL S.R.L.", s.title); assertEquals("SCELTA", s.prompt); assertEquals("", s.value)
        assertEquals(listOf("1", "2", "4", "5", "6", "7", "8"), s.options.map { it.key })
        assertEquals("Sped diretta", ScreenReader.readable(s.options[2].label)); assertTrue(s.lines.isEmpty())
    }

    @Test fun riconosceUnaRichiestaConDati() {
        val s = screen("PRELIEVO", "ARTICOLO: AB-123 VITE 5X40", "12 PEZZI DISPONIBILI", "ERRORE QUANTITA", "F3=ESCI  F5=CONFERMA TUTTO", "QUANTITA: 7")!!
        assertTrue(s.options.isEmpty()); assertEquals("QUANTITA", s.prompt); assertEquals("7", s.value)
        assertEquals(GuidedScreen.Line("ARTICOLO", "AB-123 VITE 5X40"), s.lines[0]); assertEquals("12 PEZZI DISPONIBILI", s.lines[1].text)
        assertEquals(listOf(GuidedScreen.Option("F3", "ESCI"), GuidedScreen.Option("F5", "CONFERMA TUTTO")), s.functionKeys)
    }

    @Test fun trovaIlTastoPerTornareIndietro() {
        assertEquals("F3", ScreenReader.back(screen("PRELIEVO", "F3=ESCI  F5=CONFERMA", "QUANTITA:")!!))
        assertEquals("F4", ScreenReader.back(screen("PRELIEVO", "F3=ESCI  F4=INDIETRO", "QUANTITA:")!!))
        assertEquals("0", ScreenReader.back(screen("MENU", "1. Carico", "2. Scarico", "0. Uscita", "Scelta:")!!))
        assertEquals("0", ScreenReader.back(screen("CARICO", "0=ESCI", "ARTICOLO:")!!))
        assertEquals("ESC", ScreenReader.back(screen("CARICO", "ARTICOLO: ab", "QUANTITA:")!!))
    }

    @Test fun menuSuDueColonneEConZeroInFondo() {
        val s = screen("MENU", "1. Carico     2. Scarico", "3. Trasferimento", "0. Uscita", "Scelta: 3")!!
        assertEquals(listOf("1", "2", "3", "0"), s.options.map { it.key }); assertEquals("Scarico", s.options[1].label); assertEquals("3", s.value)
    }

    @Test fun laShellRestaTerminale() {
        assertNull(screen("marco@server:~$ ")); assertNull(screen("marco@server:~$ ls", "1 file", "12 altri", "marco@server:~$ "))
        assertNull(screen("root@router:/# ls -la")); assertNull(screen("router> "))
    }

    @Test fun larghezze() {
        assertEquals(1, CharWidth.of('à'.code)); assertEquals(2, CharWidth.of(0x4E16)); assertEquals(2, CharWidth.of(0x1F600)); assertEquals(0, CharWidth.of(0x301))
    }

    @Test fun indirizzi() {
        val a = Address.parse("marco@server.it:2222")!!
        assertEquals("marco", a.user); assertEquals("server.it", a.host); assertEquals(2222, a.port)
        assertEquals("fe80::1", Address.parse("ssh root@[fe80::1]:22")!!.host)
        assertEquals("fe80::1", Address.parse("root@fe80::1")!!.host)
        assertEquals(2200, Address.parse("ssh root@host -p 2200")!!.port)
        assertNull(Address.parse("solo-host")); assertNull(Address.parse("a@b:99999")); assertNull(Address.parse("a@"))
        val n = Address.parse("telnet 192.168.1.1")!!
        assertTrue(n.telnet); assertEquals("192.168.1.1", n.host); assertEquals(23, n.port)
        assertEquals(2323, Address.parse("telnet router 2323")!!.port); assertEquals(22, Address.parse("telnet://router:22")!!.port)
        assertEquals("fe80::1", Address.parse("telnet fe80::1")!!.host); assertEquals(23, Address.parse("telnet fe80::1")!!.port)
        assertEquals(2323, Address.parse("telnet://[::1]:2323")!!.port); assertEquals("telnet://[::1]", Address.format("", "::1", 23, true))
        assertNull(Address.parse("telnet a b")); assertNull(Address.parse("telnet a 70000"))
        assertEquals("u@[::1]:2222", Address.format("u", "::1", 2222))
    }
}
