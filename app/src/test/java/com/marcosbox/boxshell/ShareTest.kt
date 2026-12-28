package com.marcosbox.boxshell

import com.google.zxing.BarcodeFormat
import com.google.zxing.DecodeHintType
import com.google.zxing.MultiFormatReader
import com.google.zxing.MultiFormatWriter
import com.google.zxing.common.BitMatrix
import com.marcosbox.boxshell.data.Host
import com.marcosbox.boxshell.data.Protocol
import com.marcosbox.boxshell.data.Share
import com.marcosbox.boxshell.data.Snippet
import com.marcosbox.boxshell.ui.Codes
import com.marcosbox.boxshell.ui.Decoder
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ShareTest {
    private val hosts = (1..6).map { Host(name = "Magazzino $it", host = "192.168.1.$it", port = 23, protocol = Protocol.TELNET, group = "Lavoro", password = "SEGRETA", postLogin = "rm -rf x", keyId = "chiave", backKey = "ESC") }

    @Test fun configurazione() {
        val t = Share.encode(hosts, JSONObject().put("classica", true))
        assertTrue("QR troppo grande: ${t.length}", t.length < Share.MAX)
        val c = Share.decode(t)!!
        assertEquals(hosts.map { listOf(it.id, it.name, it.host, it.port, it.protocol, it.group, it.backKey) }, c.hosts.map { listOf(it.id, it.name, it.host, it.port, it.protocol, it.group, it.backKey) })
        assertTrue(c.settings.getBoolean("classica"))
        // Niente segreti e niente comandi, nemmeno se qualcuno li mettesse nel QR.
        assertTrue(c.hosts.all { it.password.isEmpty() && it.postLogin.isEmpty() && it.forwards.isEmpty() && it.keyId == Host.KEY_AUTO })
        assertNull(Share.decode("https://example.com")); assertNull(Share.decode(Share.PREFIX + "abc")); assertNull(Share.decode(t.dropLast(20)))
    }

    /** Un codice disegnato in un fotogramma più grande, con le righe allungate come fa la fotocamera. */
    private fun frame(m: BitMatrix, turn: Boolean): Pair<ByteArray, Int> {
        val w = 800; val h = 600; val stride = 832
        val y = ByteArray(stride * h) { 0xC8.toByte() }
        for (r in 0 until m.height) for (c in 0 until m.width) if (m.get(c, r)) if (turn) y[(c + 40) * stride + r + 100] = 20 else y[(r + 60) * stride + c + 60] = 20
        return y to stride
    }

    @Test fun lettura() {
        val r = MultiFormatReader().apply { setHints(mapOf(DecodeHintType.TRY_HARDER to true)) }  // come nella schermata di lettura
        val text = Share.encode(hosts, JSONObject())
        val qr = frame(MultiFormatWriter().encode(text, BarcodeFormat.QR_CODE, 480, 480), false)
        assertEquals(text, Decoder.decode(r, qr.first, qr.second, 800, 600, false))
        val ean = MultiFormatWriter().encode("8000000043030", BarcodeFormat.EAN_13, 400, 120)
        val dritto = frame(ean, false); val girato = frame(ean, true)
        assertEquals("8000000043030", Decoder.decode(r, dritto.first, dritto.second, 800, 600, false))
        assertEquals("8000000043030", Decoder.decode(r, girato.first, girato.second, 800, 600, true))
    }

    @Test fun codici() {
        assertTrue(Codes.looksLikeCode("8000000043030")); assertTrue(Codes.looksLikeCode("A-12/B"))
        assertFalse(Codes.looksLikeCode("ciao")); assertFalse(Codes.looksLikeCode("12")); assertFalse(Codes.looksLikeCode("a 1234"))
    }

    @Test fun campi() {
        val s = Snippet("", "systemctl restart {servizio} && echo \u0024{HOME} {servizio}")
        assertEquals(listOf("servizio"), s.fields)
        assertEquals("systemctl restart ssh && echo \u0024{HOME} ssh", s.fill(mapOf("servizio" to "ssh")))
        assertEquals("awk '{print}'", Snippet("", "awk '{print}'").fill(mapOf("print" to "")))
        assertTrue(Snippet("", "awk '{print \u00241}' {a,b}").fields.isEmpty())
    }
}
