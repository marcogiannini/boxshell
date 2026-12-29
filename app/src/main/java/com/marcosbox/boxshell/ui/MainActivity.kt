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
import com.marcosbox.boxshell.term.Style
import com.marcosbox.boxshell.session.TermSession
import android.widget.TextView
import android.widget.ImageView
import android.widget.HorizontalScrollView
import android.content.res.ColorStateList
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
        val add = ui.icon(R.drawable.ic_add, R.string.add_host, ui.onAccent) { edit(null) }.apply { background = ui.ripple(ui.shape(ui.accent, 14), 14) }
        val head = ui.titleBar(getString(R.string.app_name), add)
        search.background = ui.shape(ui.surface, 14)
        val body = ui.page(ui.column(head, search.apply { minHeight = ui.dp(52); layoutParams = ui.lp(l = 16, t = 4, r = 16, b = 4) }), ui.nav(Tab.HOSTS))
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

    /** Configurazione letta da un QR con un'altra app: si chiede conferma appena l'app è sbloccata. */
    private var toImport: String? = null

    override fun onUnlocked() {
        toImport?.let { t -> toImport = null; Sharing.import(ui, t) { build() } }
        val h = toOpen ?: return
        toOpen = null
        val s = Sessions.all.firstOrNull { it.host.id == h.id && it.state != State.CLOSED }
        if (s != null) { Sessions.current = s; showTerminal() } else connect(h)
    }

    override fun onNewIntent(i: Intent?) { super.onNewIntent(i); handle(i) }

    /** Collegamenti ssh:// e telnet:// aperti da altre app: riempiono il campo, senza collegarsi da soli. */
    private fun handle(i: Intent?) {
        if (i?.action == Shortcuts.OPEN) { toOpen = Store.host(i.getStringExtra("id")); return }
        if (i?.action == Intent.ACTION_VIEW && i.data?.scheme == "boxshell") { toImport = i.dataString; return }
        if (i?.action == Intent.ACTION_VIEW && (i.data?.scheme == "ssh" || i.data?.scheme == "telnet")) {
            search.setText((if (i.data?.scheme == "telnet") "telnet://" else "") + Uri.decode(i.data?.encodedAuthority ?: ""))
            search.setSelection(search.length())
        }
    }

    override fun onStart() { super.onStart(); Sessions.observe(refresh); build(); Shortcuts.update(this); search.postDelayed(tick, 1500) }
    override fun onStop() { super.onStop(); Sessions.unobserve(refresh); search.removeCallbacks(tick) }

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

        previews.clear()
        val open = Sessions.all
        if (q.isEmpty()) {
            if (small()) {
                // Schermi piccoli, come i palmari: un pulsante grande per riprendere il lavoro.
                val cur = Sessions.current?.takeIf { it in open } ?: open.lastOrNull()
                val last = hosts.firstOrNull { it.lastUsed > 0 }
                if (cur != null) list.addView(resume(R.string.resume, cur.host.title, state(cur)) { Sessions.current = cur; showTerminal() })
                else if (last != null) list.addView(resume(R.string.last_used, last.title, last.address) { connect(last) })
                for (s in open) if (s !== cur) list.addView(openRow(s))
            } else if (open.isNotEmpty()) {
                list.addView(label(R.string.open_now))
                val cards = LinearLayout(this)
                for (s in open) cards.addView(preview(s))
                list.addView(HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = false; clipToPadding = false; addView(cards) })
            }
        }

        if (hosts.isEmpty()) {
            list.addView(ui.column(
                ui.text(getString(R.string.empty_title), 20f, bold = true),
                ui.text(getString(R.string.empty_text), 16f, ui.muted).apply { layoutParams = ui.lp(t = 8) },
                ui.button(getString(R.string.add_host), primary = true) { edit(null) }.apply { layoutParams = ui.lp(t = 20) },
            ).apply { layoutParams = ui.lp(l = 4, t = 40, r = 4) })
            return
        }
        val groups = Store.groups()
        val group = Store.group.takeIf { it in groups && q.isEmpty() } ?: ""
        if (groups.isNotEmpty() && q.isEmpty()) {
            val chips = ui.row(chip(getString(R.string.all_groups), group.isEmpty()) { Store.group = ""; build() })
            for (g in groups) chips.addView(chip(g, g == group) { Store.group = g; build() })
            list.addView(HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = false; addView(chips); layoutParams = ui.lp(t = 16) })
        }
        val shown = hosts.filter { matches(it, q) && (group.isEmpty() || it.group == group) }
        if (shown.isEmpty()) { list.addView(ui.note(getString(R.string.nothing_found, q)).apply { layoutParams = ui.lp(l = 4, t = 20) }); return }
        val box = ui.column().apply { background = ui.shape(ui.surface, 16); clipToOutline = true; layoutParams = ui.lp(t = 12) }
        shown.forEachIndexed { i, h ->
            if (i > 0) box.addView(View(this).apply { setBackgroundColor(ui.line); layoutParams = ui.lp(h = 1) })
            box.addView(hostRow(h))
        }
        list.addView(box)
    }

    private fun small() = resources.configuration.let { it.screenHeightDp < 640 || it.screenWidthDp < 340 }

    private fun label(s: Int) = ui.text(getString(s), 15f, ui.muted, bold = true).apply { layoutParams = ui.lp(l = 4, t = 16, b = 10) }

    private fun state(s: TermSession): String = when {
        s.prompt != null -> getString(R.string.st_asking)
        s.state == State.CONNECTED -> s.title.ifBlank { getString(R.string.st_connected) }
        s.state == State.CLOSED -> s.reason
        else -> getString(R.string.st_connecting)
    }

    private fun dot(s: TermSession) = View(this).apply {
        background = ui.shape(if (s.state == State.CONNECTED) ui.live else if (s.state == State.CLOSED) ui.danger else 0xFFF5A524.toInt(), 5)
        layoutParams = ui.lp(ui.dp(10), ui.dp(10), r = 10)
    }

    private fun resume(kind: Int, title: String, sub: String, f: () -> Unit): View {
        val texts = ui.column(
            ui.text(getString(kind), 15f, ui.onAccent, bold = true),
            ui.oneLine(ui.text(title, 24f, ui.onAccent, bold = true)),
            ui.oneLine(ui.text(sub, 15f, ui.onAccent)).apply { if (sub == title) visibility = View.GONE },
        ).apply { layoutParams = ui.lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f, r = 12) }
        val arrow = ImageView(this).apply { setImageResource(R.drawable.ic_forward); imageTintList = ColorStateList.valueOf(ui.onAccent); layoutParams = ui.lp(ui.dp(32), ui.dp(32)) }
        return ui.row(texts, arrow).apply {
            background = ui.ripple(ui.shape(ui.accent, 20), 20)
            setPadding(ui.dp(20), ui.dp(16), ui.dp(18), ui.dp(16))
            layoutParams = ui.lp(t = 12)
            contentDescription = getString(kind) + ": " + title + ", " + sub
            setOnClickListener { f() }
        }
    }

    private fun openRow(s: TermSession): View {
        val texts = ui.column(ui.oneLine(ui.text(s.host.title, 16f, bold = true)), ui.oneLine(ui.text(state(s), 14f, ui.muted)))
            .apply { layoutParams = ui.lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f) }
        return ui.row(dot(s), texts, ui.icon(R.drawable.ic_close, R.string.disconnect, ui.muted) { Sessions.remove(s) }).apply {
            background = ui.ripple(ui.shape(ui.surface, 16), 16)
            setPadding(ui.dp(16), ui.dp(8), ui.dp(4), ui.dp(8))
            layoutParams = ui.lp(t = 8)
            setOnClickListener { Sessions.current = s; showTerminal() }
        }
    }

    /** Anteprime dei terminali: si aggiornano da sole finché la home è in vista. */
    private val previews = ArrayList<Pair<TermSession, TextView>>()
    private val tick = object : Runnable {
        override fun run() {
            for ((s, v) in previews) { val t = lastLines(s); if (t != v.text.toString()) v.text = t }
            search.postDelayed(this, 1500)
        }
    }

    private fun lastLines(s: TermSession): String =
        s.terminal.screenText().map { it.trimEnd() }.filter { it.isNotEmpty() }.takeLast(4).joinToString("\n") { it.take(60) }

    private fun preview(s: TermSession): View {
        val t = Store.theme
        val text = ui.text(lastLines(s), 11f, t.color(Style.DEFAULT_COLOR, t.fg), mono = true).apply {
            setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, ui.fixedPx(11f)) // è una miniatura
            maxLines = 4
            setHorizontallyScrolling(true)
            setBackgroundColor(t.color(Style.DEFAULT_COLOR, t.bg))
            setPadding(ui.dp(14), ui.dp(12), ui.dp(14), ui.dp(12))
            layoutParams = ui.lp(h = ui.dp(84))
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        }
        previews.add(s to text)
        val sub = state(s).takeIf { s.state != State.CONNECTED || s.prompt != null }
        val names = ui.column(ui.oneLine(ui.text(s.host.title, 16f, bold = true))).apply { layoutParams = ui.lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f) }
        if (sub != null) names.addView(ui.oneLine(ui.text(sub, 14f, ui.muted)))
        val foot = ui.row(dot(s), names, ui.icon(R.drawable.ic_close, R.string.disconnect, ui.muted) { Sessions.remove(s) }).apply { setPadding(ui.dp(14), 0, 0, 0) }
        return ui.column(text, foot).apply {
            background = ui.shape(ui.surface, 16)
            clipToOutline = true
            foreground = ui.ripple(ui.shape(0, 16, ui.line), 16)
            layoutParams = ui.lp(ui.dp(230), r = 12)
            contentDescription = s.host.title + ", " + state(s)
            setOnClickListener { Sessions.current = s; showTerminal() }
        }
    }

    private fun chip(s: String, on: Boolean, f: () -> Unit) = ui.text(s, 15f, if (on) ui.bg else ui.ink, bold = true).apply {
        gravity = Gravity.CENTER
        setPadding(ui.dp(18), 0, ui.dp(18), 0)
        background = ui.ripple(ui.shape(if (on) ui.ink else ui.surface, 22), 22)
        layoutParams = ui.lp(ViewGroup.LayoutParams.WRAP_CONTENT, ui.dp(44), r = 8)
        isSelected = on
        isFocusable = true
        setOnClickListener { f() }
    }

    private fun protocolName(h: Host): String = when (h.protocol) {
        Protocol.SSH -> "SSH"; Protocol.MOSH -> "Mosh"; Protocol.TELNET -> "Telnet"; Protocol.LOCAL -> getString(R.string.p_local)
    }

    private fun hostRow(h: Host): View {
        // Iniziale colorata: distingue a colpo d'occhio gli host che si chiamano in modo simile.
        val badge = ui.text(h.title.trim().removePrefix("telnet://").take(1).uppercase(), 18f, -1, bold = true).apply {
            gravity = Gravity.CENTER
            background = ui.shape(Ui.tag(h.color), 12)
            layoutParams = ui.lp(ui.dp(42), ui.dp(42), r = 14)
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        }
        val last = if (h.lastUsed == 0L) "" else DateUtils.getRelativeTimeSpanString(h.lastUsed, System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS).toString()
        val sub = if (h.name.isBlank()) last else h.address
        val texts = ui.column(ui.oneLine(ui.text(h.title, 16f, bold = true))).apply { layoutParams = ui.lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f, r = 8) }
        // Senza nome e mai usato non c'è una seconda riga da mostrare.
        if (sub.isNotEmpty()) texts.addView(ui.oneLine(ui.text(sub, 14f, ui.muted)))
        lateinit var more: View
        more = ui.icon(R.drawable.ic_more, R.string.menu, ui.muted) { hostMenu(h, more) }
        return ui.row(badge, texts, ui.text(protocolName(h), 13f, ui.muted, bold = true), more).apply {
            background = ui.ripple(null, 0)
            minimumHeight = ui.dp(70)
            setPadding(ui.dp(14), ui.dp(8), ui.dp(2), ui.dp(8))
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
