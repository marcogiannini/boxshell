package com.marcosbox.boxshell.data

import com.marcosbox.boxshell.App
import com.marcosbox.boxshell.R
import com.marcosbox.boxshell.ssh.Forward
import org.json.JSONArray
import org.json.JSONObject

/** Come ci si collega a un host. */
enum class Protocol(val port: Int) {
    SSH(22),
    /** Accesso via SSH, poi il terminale passa su UDP. */
    MOSH(22),
    TELNET(23),
    /** La shell di Android su questo dispositivo: niente rete, indirizzo o accesso. */
    LOCAL(22),
}

/** Un host salvato: un server oppure la shell di questo dispositivo. */
class Host(
    val id: String = java.util.UUID.randomUUID().toString(),
    var name: String = "",
    var user: String = "",
    var host: String = "",
    var port: Int = 22,
    var color: Int = 0,
    /** [KEY_AUTO], [KEY_NONE] oppure l'identificativo di una chiave. */
    var keyId: String = KEY_AUTO,
    /** Password cifrata con il Keystore, vuota se non salvata. */
    var password: String = "",
    var jumpId: String = "",
    var postLogin: String = "",
    var compression: Boolean = false,
    var agentForwarding: Boolean = false,
    var shell: Boolean = true,
    var reconnect: Boolean = true,
    var forwards: List<Forward> = emptyList(),
    var lastUsed: Long = 0,
    var protocol: Protocol = Protocol.SSH,
    /** Mostra menu e richieste con pulsanti e campi quando li riconosce. */
    var guided: Boolean = protocol == Protocol.TELNET,
    /** Invio dopo la scelta di una voce: [ENTER_AUTO], [ENTER_ALWAYS] o [ENTER_NEVER]. */
    var menuEnter: String = ENTER_AUTO,
    /** Gruppo in cui compare nell'elenco, vuoto se nessuno. */
    var group: String = "",
    /** Come si torna indietro nella vista guidata: [BACK_AUTO], il nome di un tasto o il testo da scrivere. */
    var backKey: String = BACK_AUTO,
) {
    val telnet: Boolean get() = protocol == Protocol.TELNET
    val mosh: Boolean get() = protocol == Protocol.MOSH
    val local: Boolean get() = protocol == Protocol.LOCAL
    /** Ha una connessione SSH, che serve per file, tunnel e host ponte. */
    val overSsh: Boolean get() = protocol == Protocol.SSH || mosh
    val address: String get() = if (local) App.instance.getString(R.string.local_shell) else Address.format(user, host, port, telnet)
    val title: String get() = name.ifBlank { address }

    fun toJson(): JSONObject = JSONObject().put("id", id).put("name", name).put("user", user).put("host", host).put("port", port)
        .put("color", color).put("keyId", keyId).put("password", password).put("jumpId", jumpId).put("postLogin", postLogin)
        .put("compression", compression).put("agentForwarding", agentForwarding).put("shell", shell).put("reconnect", reconnect)
        .put("lastUsed", lastUsed).put("protocol", protocol.name)
        // Fino alla 0.2.3 il protocollo stava in questi due campi: servono a chi ripristina un backup su una versione precedente.
        .put("telnet", telnet).put("mosh", mosh).put("guided", guided).put("menuEnter", menuEnter)
        .put("group", group).put("backKey", backKey)
        .put("forwards", JSONArray().also { a ->
            for (f in forwards) a.put(JSONObject().put("type", f.type.name).put("listen", f.listenPort).put("host", f.destHost).put("port", f.destPort))
        })

    companion object {
        const val KEY_AUTO = "auto"
        const val KEY_NONE = "none"
        const val BACK_AUTO = "auto"
        const val ENTER_AUTO = "auto"
        const val ENTER_ALWAYS = "always"
        const val ENTER_NEVER = "never"

        private fun protocol(o: JSONObject): Protocol = Protocol.entries.firstOrNull { it.name == o.optString("protocol") } ?: when {
            o.optBoolean("telnet") -> Protocol.TELNET
            // Con i soli tunnel Mosh non veniva usato, anche se era attivo.
            o.optBoolean("mosh") && o.optBoolean("shell", true) -> Protocol.MOSH
            else -> Protocol.SSH
        }

        fun fromJson(o: JSONObject): Host {
            val protocol = protocol(o)
            val fw = o.optJSONArray("forwards") ?: JSONArray()
            return Host(
                o.getString("id"), o.optString("name"), o.optString("user"), o.optString("host"), o.optInt("port", 22),
                o.optInt("color"), o.optString("keyId", KEY_AUTO), o.optString("password"), o.optString("jumpId"),
                o.optString("postLogin"), o.optBoolean("compression"), o.optBoolean("agentForwarding"), o.optBoolean("shell", true),
                o.optBoolean("reconnect", true),
                (0 until fw.length()).map { fw.getJSONObject(it) }.map {
                    Forward(Forward.Type.valueOf(it.getString("type")), it.getInt("listen"), it.optString("host"), it.optInt("port"))
                },
                o.optLong("lastUsed"), protocol,
                o.optBoolean("guided", protocol == Protocol.TELNET), o.optString("menuEnter", ENTER_AUTO),
                o.optString("group"), o.optString("backKey", BACK_AUTO),
            )
        }
    }
}

/** Comando pronto da eseguire. Con [hostId] vuoto compare in tutti i terminali. */
data class Snippet(val name: String, val text: String, val hostId: String = "") {
    val title: String get() = name.ifBlank { text.lineSequence().first() }
    fun toJson(): JSONObject = JSONObject().put("name", name).put("text", text).put("host", hostId)

    /** Nomi fra graffe da chiedere prima di eseguire, come {servizio}. Le variabili della shell, che hanno il dollaro davanti, non contano. */
    val fields: List<String> get() = FIELD.findAll(text).map { it.groupValues[1] }.distinct().toList()
    /** Un campo lasciato vuoto resta com'è scritto: poteva non essere un campo. */
    fun fill(values: Map<String, String>): String = FIELD.replace(text) { m -> values[m.groupValues[1]]?.ifEmpty { null } ?: m.value }

    companion object {
        private val FIELD = Regex("(?<![$\\\\])\\{(\\p{L}[\\p{L}\\p{N} _-]{0,30})\\}")

        /** Fino alla 0.1.2 un comando era una semplice stringa. */
        fun fromJson(o: Any): Snippet = if (o is JSONObject) Snippet(o.optString("name"), o.getString("text"), o.optString("host")) else Snippet("", o.toString())
    }
}

/** Chiave dell'utente: la parte privata è cifrata con il Keystore di Android. */
class UserKey(val id: String, var name: String, val type: String, val publicKey: String, val fingerprint: String,
              val hasPassphrase: Boolean, val secret: String) {
    fun toJson(): JSONObject = JSONObject().put("id", id).put("name", name).put("type", type).put("publicKey", publicKey)
        .put("fingerprint", fingerprint).put("hasPassphrase", hasPassphrase).put("secret", secret)

    companion object {
        fun fromJson(o: JSONObject) = UserKey(o.getString("id"), o.optString("name"), o.optString("type"), o.optString("publicKey"),
            o.optString("fingerprint"), o.optBoolean("hasPassphrase"), o.getString("secret"))
    }
}

/** Indirizzi nella forma utente@host:porta, con gli IPv6 tra parentesi quadre. */
object Address {
    class Parsed(val user: String, val host: String, val port: Int, val telnet: Boolean = false)

    fun format(user: String, host: String, port: Int, telnet: Boolean = false): String {
        if (telnet) return "telnet://" + (if (':' in host) "[$host]" else host) + if (port != 23) ":$port" else ""
        val h = if (port != 22 && ':' in host) "[$host]" else host
        return (if (user.isEmpty()) "" else "$user@") + h + if (port != 22) ":$port" else ""
    }

    /** Per SSH serve l'utente; per Telnet basta «telnet host», «telnet host porta» o telnet://host:porta. */
    fun parse(text: String): Parsed? {
        val raw = text.trim()
        if (raw.startsWith("telnet://", true) || raw.startsWith("telnet ", true)) {
            val rest = raw.substring(7).trim().removePrefix("//").trim().trimEnd('/').substringAfterLast('@').split(Regex("\\s+"))
            // Il resto segue le stesse regole di SSH: si presta un utente e si tiene conto della porta 23.
            val a = parse("x@" + rest[0]) ?: return null
            val explicit = rest[0].substringAfterLast(']').let { if ('[' in rest[0]) ':' in it else it.count { c -> c == ':' } == 1 }
            val port = when (rest.size) { 1 -> if (explicit) a.port else 23; 2 -> rest[1].toIntOrNull() ?: return null; else -> return null }
            return if (port in 1..65535) Parsed("", a.host, port, true) else null
        }
        var t = text.trim().removePrefix("ssh://").removePrefix("ssh ").trim().trimEnd('/')
        var port = 22
        Regex("""\s+-p\s*(\d+)$""").find(t)?.let { port = it.groupValues[1].toIntOrNull() ?: return null; t = t.substring(0, it.range.first) }
        val at = t.lastIndexOf('@')
        if (at <= 0) return null
        val user = t.substring(0, at)
        var host = t.substring(at + 1)
        if (host.startsWith("[")) {
            val e = host.indexOf(']')
            if (e < 0) return null
            val rest = host.substring(e + 1)
            if (rest.isNotEmpty()) port = rest.removePrefix(":").toIntOrNull() ?: return null
            host = host.substring(1, e)
        } else if (host.count { it == ':' } == 1) {
            port = host.substringAfter(':').toIntOrNull() ?: return null
            host = host.substringBefore(':')
        }
        if (host.isEmpty() || user.any { it.isWhitespace() } || host.any { it.isWhitespace() } || port !in 1..65535) return null
        return Parsed(user, host, port)
    }
}
