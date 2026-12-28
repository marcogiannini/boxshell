package com.marcosbox.boxshell

import com.marcosbox.boxshell.data.Host
import com.marcosbox.boxshell.data.Protocol
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HostTest {
    private fun read(json: String) = Host.fromJson(JSONObject(json))

    /** Host salvati fino alla 0.2.3, con telnet e mosh in due campi separati. */
    @Test fun oldHosts() {
        assertEquals(Protocol.SSH, read("""{"id":"a"}""").protocol)
        assertEquals(Protocol.SSH, read("""{"id":"a","telnet":false,"mosh":false}""").protocol)
        assertEquals(Protocol.MOSH, read("""{"id":"a","telnet":false,"mosh":true,"shell":true}""").protocol)
        assertEquals(Protocol.SSH, read("""{"id":"a","mosh":true,"shell":false}""").protocol)
        val t = read("""{"id":"a","telnet":true,"mosh":true,"port":23}""")
        assertEquals(Protocol.TELNET, t.protocol)
        assertTrue(t.guided)
        assertFalse(read("""{"id":"a","telnet":true,"guided":false}""").guided)
    }

    @Test fun roundTrip() {
        for (p in Protocol.entries) {
            val o = Host(id = "a", protocol = p).toJson()
            assertEquals(p, Host.fromJson(JSONObject(o.toString())).protocol)
            // Li legge chi ripristina il backup su una versione precedente.
            assertEquals(p == Protocol.TELNET, o.getBoolean("telnet"))
            assertEquals(p == Protocol.MOSH, o.getBoolean("mosh"))
        }
        assertEquals(Protocol.SSH, read("""{"id":"a","protocol":"FUTURO"}""").protocol)
    }
}
