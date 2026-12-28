package com.marcosbox.boxshell.data

import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.util.Base64
import java.util.zip.Deflater
import java.util.zip.Inflater

/**
 * Configurazione da passare a un altro dispositivo con un codice QR.
 * Il QR si vede e si fotografa: niente password, chiavi, comandi dopo l'accesso o tunnel.
 */
object Share {
    const val PREFIX = "boxshell://config?d="
    /** Oltre questa misura il QR diventa troppo fitto per essere letto da uno schermo. */
    const val MAX = 1400

    class Config(val hosts: List<Host>, val settings: JSONObject)

    fun encode(hosts: List<Host>, settings: JSONObject): String {
        val o = JSONObject().put("v", 1).put("s", settings).put("h", JSONArray().also { a -> hosts.forEach { h ->
            val j = JSONObject().put("id", h.id).put("protocol", h.protocol.name)
            // Si scrive solo quello che non è già il valore di partenza: il QR resta più piccolo.
            if (h.name.isNotEmpty()) j.put("name", h.name)
            if (h.user.isNotEmpty()) j.put("user", h.user)
            if (h.host.isNotEmpty()) j.put("host", h.host)
            if (h.port != h.protocol.port) j.put("port", h.port)
            if (h.color != 0) j.put("color", h.color)
            if (h.group.isNotEmpty()) j.put("group", h.group)
            j.put("guided", h.guided)
            if (h.menuEnter != Host.ENTER_AUTO) j.put("menuEnter", h.menuEnter)
            if (h.backKey != Host.BACK_AUTO) j.put("backKey", h.backKey)
            if (!h.reconnect) j.put("reconnect", false)
            a.put(j)
        } })
        val d = Deflater(9, true).apply { setInput(o.toString().toByteArray()); finish() }
        val out = ByteArrayOutputStream()
        val buf = ByteArray(1024)
        while (!d.finished()) out.write(buf, 0, d.deflate(buf))
        d.end()
        return PREFIX + Base64.getUrlEncoder().withoutPadding().encodeToString(out.toByteArray())
    }

    /** Null se il testo non è una configurazione di BoxShell. */
    fun decode(text: String): Config? = try {
        val t = text.trim()
        if (!t.startsWith(PREFIX, true)) null else {
            val inf = Inflater(true).apply { setInput(Base64.getUrlDecoder().decode(t.substring(PREFIX.length)) + 0) }
            val out = ByteArrayOutputStream()
            val buf = ByteArray(4096)
            while (!inf.finished()) {
                val n = inf.inflate(buf)
                if (n == 0 && (inf.needsInput() || inf.needsDictionary()) || out.size() > 200_000) throw IllegalArgumentException()
                out.write(buf, 0, n)
            }
            inf.end()
            val o = JSONObject(String(out.toByteArray()))
            val a = o.getJSONArray("h")
            val hosts = (0 until a.length()).map { a.getJSONObject(it) }.map { j ->
                val p = Protocol.valueOf(j.getString("protocol"))
                // Si leggono solo i campi previsti: un QR estraneo non può far eseguire comandi o aprire tunnel.
                Host(id = j.getString("id"), name = j.optString("name"), user = j.optString("user"), host = j.optString("host"),
                    port = j.optInt("port", p.port).takeIf { it in 1..65535 } ?: p.port, color = j.optInt("color"), protocol = p,
                    guided = j.optBoolean("guided", p == Protocol.TELNET), menuEnter = j.optString("menuEnter", Host.ENTER_AUTO),
                    group = j.optString("group"), backKey = j.optString("backKey", Host.BACK_AUTO), reconnect = j.optBoolean("reconnect", true))
            }.filter { it.local || it.host.isNotBlank() }
            Config(hosts, o.optJSONObject("s") ?: JSONObject())
        }
    } catch (e: Exception) { null }
}
