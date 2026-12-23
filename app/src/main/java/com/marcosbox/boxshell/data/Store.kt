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
    private val snippetList = ArrayList<String>()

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
        for (i in 0 until s.length()) snippetList.add(s.getString(i))
    }

    private fun save() {
        val o = JSONObject().put("version", 1)
            .put("hosts", JSONArray().also { a -> hostList.forEach { a.put(it.toJson()) } })
            .put("keys", JSONArray().also { a -> keyList.forEach { a.put(it.toJson()) } })
            .put("known", JSONArray().also { a -> known.forEach { a.put(JSONObject().put("host", it.host).put("type", it.type).put("key", it.key)) } })
            .put("snippets", JSONArray().also { a -> snippetList.forEach { a.put(it) } })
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

    @Synchronized fun snippets(): List<String> = snippetList.toList()
    @Synchronized fun setSnippets(l: List<String>) { snippetList.clear(); snippetList.addAll(l); save() }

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
    /** Dimensione del testo in sp. */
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
    var askedNotifications: Boolean
        get() = prefs.getBoolean("notifiche", false)
        set(v) = prefs.edit().putBoolean("notifiche", v).apply()
}
