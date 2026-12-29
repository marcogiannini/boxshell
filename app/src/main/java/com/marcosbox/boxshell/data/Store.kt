package com.marcosbox.boxshell.data

import android.content.Context
import android.content.SharedPreferences
import android.util.AtomicFile
import com.marcosbox.boxshell.ssh.KnownHostsStore
import com.marcosbox.boxshell.ssh.KnownKey
import com.marcosbox.boxshell.term.Theme
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** Archivio dell'app: un solo file JSON scritto in modo atomico nella memoria privata. */
object Store : KnownHostsStore {
    private lateinit var file: AtomicFile
    private lateinit var prefs: SharedPreferences
    private val hostList = ArrayList<Host>()
    private val keyList = ArrayList<UserKey>()
    private val known = ArrayList<KnownKey>()
    private val snippetList = ArrayList<Snippet>()

    @Synchronized
    fun init(ctx: Context) {
        if (this::file.isInitialized) return
        prefs = ctx.getSharedPreferences("impostazioni", Context.MODE_PRIVATE)
        val f = File(ctx.filesDir, "dati.json")
        file = AtomicFile(f)
        if (!f.exists() && !File(f.path + ".bak").exists()) return
        try {
            load(JSONObject(String(file.readFully())))
        } catch (e: Exception) {
            // Non sovrascrive mai un archivio illeggibile: lo mette da parte.
            hostList.clear(); keyList.clear(); known.clear(); snippetList.clear()
            f.renameTo(File(ctx.filesDir, "dati-illeggibili-${System.currentTimeMillis()}.json"))
        }
    }

    private fun load(o: JSONObject) {
        fun objects(name: String): List<JSONObject> { val a = o.optJSONArray(name) ?: JSONArray(); return (0 until a.length()).map { a.getJSONObject(it) } }
        objects("hosts").mapTo(hostList) { Host.fromJson(it) }
        objects("keys").mapTo(keyList) { UserKey.fromJson(it) }
        objects("known").mapTo(known) { KnownKey(it.getString("host"), it.getString("type"), it.getString("key")) }
        val s = o.optJSONArray("snippets") ?: JSONArray()
        for (i in 0 until s.length()) snippetList.add(Snippet.fromJson(s.get(i)))
    }

    private fun save() {
        val o = JSONObject().put("version", 1)
            .put("hosts", JSONArray().also { a -> hostList.forEach { a.put(it.toJson()) } })
            .put("keys", JSONArray().also { a -> keyList.forEach { a.put(it.toJson()) } })
            .put("known", JSONArray().also { a -> known.forEach { a.put(JSONObject().put("host", it.host).put("type", it.type).put("key", it.key)) } })
            .put("snippets", JSONArray().also { a -> snippetList.forEach { a.put(it.toJson()) } })
        val out = file.startWrite()
        try {
            out.write(o.toString().toByteArray())
            file.finishWrite(out)
        } catch (e: Exception) {
            file.failWrite(out)
            throw e
        }
    }

    @Synchronized fun hosts(): List<Host> = hostList.sortedWith(compareByDescending<Host> { it.lastUsed }.thenBy { it.title.lowercase() })
    @Synchronized fun host(id: String?): Host? = hostList.firstOrNull { it.id == id }
    @Synchronized fun putHost(h: Host) {
        val i = hostList.indexOfFirst { it.id == h.id }
        if (i >= 0) hostList[i] = h else hostList.add(h)
        save()
    }
    @Synchronized fun removeHost(id: String) {
        hostList.removeAll { it.id == id }
        hostList.forEach { if (it.jumpId == id) it.jumpId = "" }
        snippetList.removeAll { it.hostId == id }
        if (autoStart == id) autoStart = ""
        save()
    }

    @Synchronized fun keys(): List<UserKey> = keyList.toList()
    @Synchronized fun key(id: String): UserKey? = keyList.firstOrNull { it.id == id }
    @Synchronized fun putKey(k: UserKey) { keyList.removeAll { it.id == k.id }; keyList.add(k); save() }
    @Synchronized fun removeKey(id: String) {
        keyList.removeAll { it.id == id }
        hostList.forEach { if (it.keyId == id) it.keyId = Host.KEY_AUTO }
        save()
    }

    @Synchronized fun knownHosts(): List<KnownKey> = known.sortedBy { it.host }
    @Synchronized fun removeKnown(k: KnownKey) { known.remove(k); save() }
    @Synchronized override fun find(host: String): List<KnownKey> = known.filter { it.host.equals(host, true) }
    @Synchronized override fun save(key: KnownKey, replace: Boolean) {
        if (replace) known.removeAll { it.host.equals(key.host, true) }
        known.add(key)
        save()
    }

    @Synchronized fun snippets(): List<Snippet> = snippetList.toList()
    @Synchronized fun setSnippets(l: List<Snippet>) { snippetList.clear(); snippetList.addAll(l); save() }

    fun groups(): List<String> = hosts().map { it.group }.filter { it.isNotBlank() }.distinct().sortedBy { it.lowercase() }

    // --- backup ---

    private val PREFS = listOf("tema", "tema-app", "testo", "schermo", "attivo", "campanello", "tasti", "backspace", "intero", "suoni", "avvio", "classica", "invio_lettura", "pulsanti_grandi", "voci", "caratteri")
    /** Impostazioni che passano a un altro dispositivo con il QR. */
    private val SHARED = listOf("classica", "intero", "suoni", "invio_lettura", "pulsanti_grandi", "tasti", "voci", "caratteri")

    /** Tutto l'archivio con password e chiavi in chiaro: va solo dentro un file cifrato. */
    @Synchronized
    fun export(): JSONObject {
        fun open(s: String): String = if (s.isEmpty()) "" else Secrets.decrypt(s)?.let { java.util.Base64.getEncoder().encodeToString(it) } ?: ""
        return JSONObject().put("version", 1)
            .put("hosts", JSONArray().also { a -> hostList.forEach { a.put(it.toJson().put("password", open(it.password))) } })
            .put("keys", JSONArray().also { a -> keyList.forEach { k -> open(k.secret).takeIf { it.isNotEmpty() }?.let { a.put(k.toJson().put("secret", it)) } } })
            .put("known", JSONArray().also { a -> known.forEach { a.put(JSONObject().put("host", it.host).put("type", it.type).put("key", it.key)) } })
            .put("snippets", JSONArray().also { a -> snippetList.forEach { a.put(it.toJson()) } })
            .put("settings", JSONObject().also { o -> for ((k, v) in prefs.all) if (k in PREFS) o.put(k, v) })
    }

    class Restored(val hosts: Int, val keys: Int)

    /** Aggiunge il contenuto di un backup. Host e chiavi già presenti vengono sostituiti, gli altri non si toccano. */
    @Synchronized
    fun restore(o: JSONObject): Restored {
        fun objects(name: String): List<JSONObject> { val a = o.optJSONArray(name) ?: JSONArray(); return (0 until a.length()).map { a.getJSONObject(it) } }
        fun seal(s: String): String = if (s.isEmpty()) "" else Secrets.encrypt(java.util.Base64.getDecoder().decode(s))
        // Prima si legge tutto: se il file è danneggiato l'archivio resta com'era.
        val hosts = objects("hosts").map { Host.fromJson(it).apply { password = seal(password) } }
        val keys = objects("keys").map { UserKey.fromJson(it.put("secret", seal(it.getString("secret")))) }
        val seen = objects("known").map { KnownKey(it.getString("host"), it.getString("type"), it.getString("key")) }
        val a = o.optJSONArray("snippets") ?: JSONArray()
        val commands = (0 until a.length()).map { Snippet.fromJson(a.get(it)) }
        hostList.removeAll { h -> hosts.any { it.id == h.id } }; hostList.addAll(hosts)
        keyList.removeAll { k -> keys.any { it.id == k.id } }; keyList.addAll(keys)
        // Una chiave del server accettata su questo telefono è più recente di quella nel backup.
        for (k in seen) if (known.none { it.host.equals(k.host, true) }) known.add(k)
        for (s in commands) if (s !in snippetList) snippetList.add(s)
        save()
        val set = o.optJSONObject("settings") ?: JSONObject()
        val e = prefs.edit()
        for (k in set.keys()) if (k in PREFS) when (val v = set.get(k)) {
            is Boolean -> e.putBoolean(k, v)
            is Number -> e.putFloat(k, v.toFloat())
            is String -> e.putString(k, v)
        }
        e.apply()
        return Restored(hosts.size, keys.size)
    }

    fun shared(): JSONObject = JSONObject().also { o -> for ((k, v) in prefs.all) if (k in SHARED) o.put(k, v) }

    /** Aggiunge la configurazione letta da un QR. Un host già presente tiene password e chiave solo se l'indirizzo non cambia. */
    @Synchronized
    fun import(c: Share.Config) {
        for (h in c.hosts) {
            val old = hostList.firstOrNull { it.id == h.id }
            if (old != null && old.address == h.address && old.protocol == h.protocol) {
                h.password = old.password; h.keyId = old.keyId; h.jumpId = old.jumpId; h.postLogin = old.postLogin
                h.forwards = old.forwards; h.lastUsed = old.lastUsed; h.shell = old.shell
                h.compression = old.compression; h.agentForwarding = old.agentForwarding
            }
            hostList.removeAll { it.id == h.id }
            hostList.add(h)
        }
        save()
        val e = prefs.edit()
        for (k in c.settings.keys()) if (k in SHARED) when (val v = c.settings.get(k)) {
            is Boolean -> if (k != "voci") e.putBoolean(k, v)
            is String -> if (k == "voci") e.putString(k, v)
            is Number -> if (k == "caratteri") e.putFloat(k, v.toFloat())
        }
        e.apply()
    }

    /** Nome e icona scelti per una voce di menu; vuoti se restano quelli automatici. */
    class Entry(val name: String, val icon: String)

    private fun entries(): JSONObject = try { JSONObject(prefs.getString("voci", null) ?: "{}") } catch (e: org.json.JSONException) { JSONObject() }
    fun entry(label: String): Entry? = entries().optJSONObject(label.trim().uppercase())?.let { Entry(it.optString("n"), it.optString("i")) }
    fun setEntry(label: String, e: Entry?) {
        val o = entries()
        val k = label.trim().uppercase()
        if (e == null || e.name.isBlank() && e.icon.isBlank()) o.remove(k) else o.put(k, JSONObject().put("n", e.name.trim()).put("i", e.icon))
        prefs.edit().putString("voci", o.toString()).apply()
    }

    // --- impostazioni ---
    var theme: Theme
        get() = Theme.byId(prefs.getString("tema", null))
        set(v) = prefs.edit().putString("tema", v.id).apply()
    const val THEME_DARK = "scuro"
    const val THEME_LIGHT = "chiaro"
    const val THEME_SYSTEM = "sistema"
    /** Tema dell'app: scuro di default, come BoxSentry. */
    var appTheme: String
        get() = prefs.getString("tema-app", null) ?: THEME_DARK
        set(v) = prefs.edit().putString("tema-app", v).apply()
    /** Ingrandimento di tutti i testi dell'app, tranne quello del terminale che ha la sua misura. */
    val TEXT_SCALES = listOf(1f, 1.15f, 1.3f, 1.5f)
    var textScale: Float
        get() { val v = prefs.getFloat("caratteri", 1.15f); return TEXT_SCALES.minByOrNull { Math.abs(it - v) }!! }
        set(v) = prefs.edit().putFloat("caratteri", v).apply()
    /** Dimensione del testo del terminale in sp. */
    var fontSize: Float
        get() = prefs.getFloat("testo", 13f)
        set(v) = prefs.edit().putFloat("testo", v).apply()
    var keepScreenOn: Boolean
        get() = prefs.getBoolean("schermo", false)
        set(v) = prefs.edit().putBoolean("schermo", v).apply()
    var keepAwake: Boolean
        get() = prefs.getBoolean("attivo", true)
        set(v) = prefs.edit().putBoolean("attivo", v).apply()
    var bell: Boolean
        get() = prefs.getBoolean("campanello", true)
        set(v) = prefs.edit().putBoolean("campanello", v).apply()
    var keyBar: Boolean
        get() = prefs.getBoolean("tasti", true)
        set(v) = prefs.edit().putBoolean("tasti", v).apply()
    var backspaceDel: Boolean
        get() = prefs.getBoolean("backspace", true)
        set(v) = prefs.edit().putBoolean("backspace", v).apply()
    /** Chiede impronta o PIN quando si torna nell'app. */
    var lock: Boolean
        get() = prefs.getBoolean("blocco", false)
        set(v) = prefs.edit().putBoolean("blocco", v).apply()
    /** Schermo nascosto nelle app recenti. */
    var hideScreen: Boolean
        get() = prefs.getBoolean("nascondi", false)
        set(v) = prefs.edit().putBoolean("nascondi", v).apply()
    /** Vista classica: solo terminale, anche negli host che userebbero la vista guidata. */
    var classic: Boolean
        get() = prefs.getBoolean("classica", false)
        set(v) = prefs.edit().putBoolean("classica", v).apply()
    /** Terminale su tutto lo schermo, senza barre né schede. */
    var fullscreen: Boolean
        get() = prefs.getBoolean("intero", false)
        set(v) = prefs.edit().putBoolean("intero", v).apply()
    /** Già spiegato come si esce dal tutto schermo. */
    var fullHint: Boolean
        get() = prefs.getBoolean("intero_spiegato", false)
        set(v) = prefs.edit().putBoolean("intero_spiegato", v).apply()
    /** Suono e vibrazione dopo l'invio nella vista guidata. */
    var sounds: Boolean
        get() = prefs.getBoolean("suoni", false)
        set(v) = prefs.edit().putBoolean("suoni", v).apply()
    /** Invio da solo dopo la lettura di un codice. Spento di partenza: a volte il codice va completato a mano. */
    var autoEnter: Boolean
        get() = prefs.getBoolean("invio_lettura", false)
        set(v) = prefs.edit().putBoolean("invio_lettura", v).apply()
    /** Pulsanti e testi più grandi nella vista guidata, comodi con i guanti. */
    var bigButtons: Boolean
        get() = prefs.getBoolean("pulsanti_grandi", false)
        set(v) = prefs.edit().putBoolean("pulsanti_grandi", v).apply()
    /** Host da aprire all'avvio, vuoto se nessuno. */
    var autoStart: String
        get() = prefs.getString("avvio", null) ?: ""
        set(v) = prefs.edit().putString("avvio", v).apply()
    /** Gruppo mostrato nella home, vuoto per tutti. */
    var group: String
        get() = prefs.getString("gruppo", null) ?: ""
        set(v) = prefs.edit().putString("gruppo", v).apply()
    var askedNotifications: Boolean
        get() = prefs.getBoolean("notifiche", false)
        set(v) = prefs.edit().putBoolean("notifiche", v).apply()
}
