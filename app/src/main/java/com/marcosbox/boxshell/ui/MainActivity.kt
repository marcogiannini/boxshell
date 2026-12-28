package com.marcosbox.boxshell.ui

import android.app.AlertDialog
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.text.format.DateUtils
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.PopupMenu
import com.marcosbox.boxshell.App
import com.marcosbox.boxshell.R
import com.marcosbox.boxshell.data.Address
import com.marcosbox.boxshell.data.Host
import com.marcosbox.boxshell.data.Protocol
import com.marcosbox.boxshell.data.Store
import com.marcosbox.boxshell.session.Sessions
import com.marcosbox.boxshell.session.State

/** Elenco degli host e delle sessioni aperte. */
class MainActivity : BaseActivity() {
    private lateinit var ui: Ui
    private lateinit var list: LinearLayout
    private lateinit var search: EditText
    private val refresh = { build() }

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        ui = Ui(this)
        search = ui.field("", "", InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS,
            getString(R.string.search_hint)).let { f -> f.view.removeView(f.edit); f.edit }
        search.contentDescription = getString(R.string.search_hint)
        search.imeOptions = EditorInfo.IME_ACTION_GO
        search.setOnEditorActionListener { _, _, _ -> go(); true }
        search.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun afterTextChanged(s: Editable?) = build()
        })
        val head = ui.row(
            ui.text(getString(R.string.app_name), 24f, bold = true).apply { layoutParams = ui.lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f, l = 20) },
            ui.icon(R.drawable.ic_key, R.string.keys) { startActivity(Intent(this, KeysActivity::class.java)) },
            ui.icon(R.drawable.ic_settings, R.string.settings) { startActivity(Intent(this, SettingsActivity::class.java)) },
        ).apply { setPadding(0, ui.dp(8), ui.dp(4), ui.dp(4)) }
        val add = ui.button(getString(R.string.add_host), primary = true) { edit(null) }.apply { layoutParams = ui.lp(l = 16, t = 8, r = 16, b = 12) }
        val body = ui.page(ui.column(head, search.apply { layoutParams = ui.lp(l = 16, r = 16, b = 4) }), add)
        list = ui.column()
        body.addView(list)
        // La tastiera non deve aprirsi da sola all'avvio.
        body.isFocusableInTouchMode = true
        body.requestFocus()
        showCrash()
        if (b == null) {
            handle(intent)
            // Avvio normale dall'icona, senza sessioni già aperte: parte l'host scelto.
            if (intent.action == Intent.ACTION_MAIN && Sessions.all.isEmpty()) toOpen = toOpen ?: Store.host(Store.autoStart)
        }
    }

    /** Host da aprire appena l'app è sbloccata. */
    private var toOpen: Host? = null

    override fun onUnlocked() {
        val h = toOpen ?: return
        toOpen = null
        val s = Sessions.all.firstOrNull { it.host.id == h.id && it.state != State.CLOSED }
        if (s != null) { Sessions.current = s; showTerminal() } else connect(h)
    }

    override fun onNewIntent(i: Intent?) { super.onNewIntent(i); handle(i) }

    /** Collegamenti ssh:// e telnet:// aperti da altre app: riempiono il campo, senza collegarsi da soli. */
    private fun handle(i: Intent?) {
        if (i?.action == Shortcuts.OPEN) { toOpen = Store.host(i.getStringExtra("id")); return }
        if (i?.action == Intent.ACTION_VIEW && (i.data?.scheme == "ssh" || i.data?.scheme == "telnet")) {
            search.setText((if (i.data?.scheme == "telnet") "telnet://" else "") + Uri.decode(i.data?.encodedAuthority ?: ""))
            search.setSelection(search.length())
        }
    }

    override fun onStart() { super.onStart(); Sessions.observe(refresh); build(); Shortcuts.update(this) }
    override fun onStop() { super.onStop(); Sessions.unobserve(refresh) }

    private fun showCrash() {
        val f = App.crashFile(this)
        if (!f.exists()) return
        val t = try { f.readText() } catch (e: java.io.IOException) { "" }
        f.delete()
        if (t.isEmpty()) return
        AlertDialog.Builder(this).setTitle(R.string.crash_title).setMessage(getString(R.string.crash_text))
            .setPositiveButton(R.string.copy) { _, _ -> ui.copy(t) }.setNegativeButton(R.string.close, null).show()
    }

    private fun matches(h: Host, q: String) = q.isEmpty() || h.title.contains(q, true) || h.address.contains(q, true) || h.group.contains(q, true)

    private fun build() {
        list.removeAllViews()
        val q = search.text.toString().trim()
        val hosts = Store.hosts()
        val quick = Address.parse(q)
        if (quick != null) list.addView(ui.button(getString(R.string.connect_to, Address.format(quick.user, quick.host, quick.port, quick.telnet)), primary = true) { go() }
            .apply { layoutParams = ui.lp(t = 8) })

        val open = Sessions.all
        if (open.isNotEmpty() && q.isEmpty()) {
            list.addView(ui.section(R.string.open_now))
            for (s in open) {
                val st = when {
                    s.prompt != null -> getString(R.string.st_asking)
                    s.state == State.CONNECTED -> s.title.ifBlank { getString(R.string.st_connected) }
                    s.state == State.CLOSED -> s.reason
                    else -> getString(R.string.st_connecting)
                }
                val dot = View(this).apply { background = ui.shape(if (s.state == State.CONNECTED) ui.live else if (s.state == State.CLOSED) ui.danger else 0xFFF5A524.toInt(), 5); layoutParams = ui.lp(ui.dp(10), ui.dp(10), r = 14) }
                val texts = ui.column(ui.oneLine(ui.text(s.host.title, 16f, bold = true)), ui.oneLine(ui.text(st, 14f, ui.muted)))
                    .apply { layoutParams = ui.lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f) }
                list.addView(ui.row(dot, texts, ui.icon(R.drawable.ic_close, R.string.disconnect, ui.muted) { Sessions.remove(s) }).apply {
                    background = ui.ripple(ui.shape(ui.surface, 12, ui.line))
                    setPadding(ui.dp(16), ui.dp(8), ui.dp(4), ui.dp(8))
                    layoutParams = ui.lp(b = 8)
                    setOnClickListener { Sessions.current = s; showTerminal() }
                })
            }
        }

        val shown = hosts.filter { matches(it, q) }
        if (hosts.isEmpty()) {
            list.addView(ui.column(
                ui.text(getString(R.string.empty_title), 20f, bold = true),
                ui.text(getString(R.string.empty_text), 16f, ui.muted).apply { layoutParams = ui.lp(t = 8) },
            ).apply { layoutParams = ui.lp(l = 4, t = 40, r = 4) })
            return
        }
        if (shown.isEmpty()) { list.addView(ui.section(R.string.hosts)); list.addView(ui.note(getString(R.string.nothing_found, q))); return }
        val free = shown.filter { it.group.isBlank() }
        if (free.isNotEmpty()) list.addView(ui.section(R.string.hosts))
        for (h in free) list.addView(hostRow(h))
        val closed = Store.closedGroups
        for ((g, hs) in shown.filter { it.group.isNotBlank() }.groupBy { it.group }.toSortedMap(String.CASE_INSENSITIVE_ORDER)) {
            // Mentre si cerca i gruppi si mostrano sempre aperti.
            val hide = q.isEmpty() && g in closed
            list.addView(ui.text((if (hide) "▸  " else "▾  ") + g + "  (${hs.size})", 14f, ui.accent, bold = true).apply {
                gravity = Gravity.CENTER_VERTICAL
                minHeight = ui.dp(48)
                background = ui.ripple(null, 8)
                layoutParams = ui.lp(t = 12)
                setPadding(ui.dp(4), 0, ui.dp(4), 0)
                contentDescription = getString(if (hide) R.string.group_closed else R.string.group_open, g, hs.size)
                setOnClickListener { Store.closedGroups = if (hide) closed - g else closed + g; build() }
            })
            if (!hide) for (h in hs) list.addView(hostRow(h))
        }
    }

    private fun hostRow(h: Host): View {
        // Iniziale colorata: distingue a colpo d'occhio gli host che si chiamano in modo simile.
        val badge = ui.text(h.title.trim().take(1).uppercase(), 18f, -1, bold = true).apply {
            gravity = Gravity.CENTER
            background = ui.shape(Ui.tag(h.color), 10)
            layoutParams = ui.lp(ui.dp(42), ui.dp(42), r = 14)
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        }
        val last = if (h.lastUsed == 0L) "" else " · " + DateUtils.getRelativeTimeSpanString(h.lastUsed, System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS)
        val texts = ui.column(ui.oneLine(ui.text(h.title, 16f, bold = true)), ui.oneLine(ui.text((if (h.name.isBlank()) "" else h.address) + last.let { if (h.name.isBlank()) it.removePrefix(" · ") else it }, 14f, ui.muted)))
            .apply {
                layoutParams = ui.lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                // Senza nome e mai usato non c'è una seconda riga da mostrare.
                if (h.name.isBlank() && last.isEmpty()) getChildAt(1).visibility = View.GONE
            }
        lateinit var more: View
        more = ui.icon(R.drawable.ic_more, R.string.menu, ui.muted) { hostMenu(h, more) }
        return ui.row(badge, texts, more).apply {
            background = ui.ripple(ui.shape(ui.surface, 12, ui.line))
            setPadding(ui.dp(12), ui.dp(10), ui.dp(4), ui.dp(10))
            layoutParams = ui.lp(b = 8)
            setOnClickListener { connect(h) }
            setOnLongClickListener { hostMenu(h, more); true }
        }
    }

    private fun hostMenu(h: Host, anchor: View) {
        val m = PopupMenu(this, anchor)
        fun item(label: Int, f: () -> Unit) = m.menu.add(label).setOnMenuItemClickListener { f(); true }
        item(R.string.connect) { connect(h) }
        item(R.string.edit) { edit(h.id) }
        item(R.string.duplicate) {
            val o = h.toJson().put("id", java.util.UUID.randomUUID().toString()).put("name", getString(R.string.copy_of, h.title)).put("lastUsed", 0)
            Store.putHost(Host.fromJson(o)); build()
        }
        item(R.string.delete) {
            ui.confirm(getString(R.string.delete_host_title, h.title), getString(R.string.delete_host_text), R.string.delete) { Store.removeHost(h.id); build() }
        }
        m.show()
    }

    private fun edit(id: String?) = startActivity(Intent(this, HostActivity::class.java).putExtra("id", id))

    private fun connect(h: Host) { Sessions.open(h); showTerminal() }

    private fun showTerminal() {
        (getSystemService(INPUT_METHOD_SERVICE) as android.view.inputmethod.InputMethodManager).hideSoftInputFromWindow(search.windowToken, 0)
        startActivity(Intent(this, TerminalActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP))
    }

    /** Collegamento rapido: se l'indirizzo è già salvato usa l'host salvato. */
    private fun go() {
        val q = search.text.toString().trim()
        val a = Address.parse(q)
        val h = if (a != null) Store.hosts().firstOrNull { !it.local && it.telnet == a.telnet && it.user == a.user && it.host.equals(a.host, true) && it.port == a.port } ?: Host(user = a.user, host = a.host, port = a.port, protocol = if (a.telnet) Protocol.TELNET else Protocol.SSH)
            else Store.hosts().filter { q.isNotEmpty() && matches(it, q) }.singleOrNull()
        if (h == null) { search.error = getString(R.string.quick_format); return }
        search.setText("")
        connect(h)
    }
}
