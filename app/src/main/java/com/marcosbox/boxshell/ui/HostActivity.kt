package com.marcosbox.boxshell.ui

import android.app.AlertDialog
import android.os.Bundle
import android.text.InputType
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import com.marcosbox.boxshell.R
import com.marcosbox.boxshell.data.Address
import com.marcosbox.boxshell.data.Host
import com.marcosbox.boxshell.data.Protocol
import com.marcosbox.boxshell.data.Secrets
import com.marcosbox.boxshell.data.Store
import com.marcosbox.boxshell.ssh.Forward

/** Creazione e modifica di un host. */
class HostActivity : BaseActivity() {
    private lateinit var ui: Ui
    private lateinit var h: Host
    private lateinit var forwards: ArrayList<Forward>
    private lateinit var forwardBox: LinearLayout

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        ui = Ui(this)
        val old = Store.host(intent.getStringExtra("id"))
        // Si lavora su una copia: finché non si salva l'host resta com'era.
        h = if (old != null) Host.fromJson(old.toJson()) else Host(color = Store.hosts().size)
        forwards = ArrayList(h.forwards)

        val plain = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
        val host = ui.field(getString(R.string.f_host), h.host, plain or InputType.TYPE_TEXT_VARIATION_URI, "192.168.1.10")
        val user = ui.field(getString(R.string.f_user), h.user, plain or InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD, "root")
        val port = ui.field(getString(R.string.f_port), h.port.toString(), InputType.TYPE_CLASS_NUMBER)
        val name = ui.field(getString(R.string.f_name), h.name, InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES)
        val group = ui.field(getString(R.string.f_group), h.group, InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES)
        var auto = old != null && Store.autoStart == h.id
        val hasPw = h.password.isNotEmpty()
        val pw = ui.field(getString(R.string.f_password), "", InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD,
            getString(if (hasPw) R.string.password_saved else R.string.password_ask))
        val post = ui.field(getString(R.string.f_post), h.postLogin, plain or InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD, "tmux new -A -s main", lines = 2, mono = true)
        var forget = false

        fun submit() {
            val pasted = Address.parse(host.value)
            // Comodo se si incolla utente@host:porta nel campo dell'host.
            if (pasted != null && !h.local && pasted.telnet == h.telnet) { host.edit.setText(pasted.host); if (!pasted.telnet) user.edit.setText(pasted.user); if (pasted.port != h.protocol.port) port.edit.setText(pasted.port.toString()) }
            // La shell locale non ha un indirizzo: quello che era scritto nei campi nascosti non conta.
            val hv = if (h.local) "" else host.value.trim().removeSurrounding("[", "]")
            val p = if (h.local) h.protocol.port else port.value.trim().toIntOrNull()
            if (!h.local && (hv.isEmpty() || hv.any { it.isWhitespace() })) { host.error(getString(R.string.e_host)); return }
            if (h.overSsh && user.value.isBlank()) { user.error(getString(R.string.e_user)); return }
            if (p == null || p !in 1..65535) { port.error(getString(R.string.e_port)); return }
            h.host = hv; h.user = if (h.overSsh) user.value.trim() else ""; h.port = p; h.name = name.value.trim(); h.group = group.value.trim(); h.postLogin = post.value.trim()
            if (!h.overSsh) {
                // Un host Telnet o locale non conserva impostazioni che varrebbero solo per SSH.
                h.shell = true; h.password = ""; h.jumpId = ""; h.agentForwarding = false; h.compression = false
                pw.edit.setText(""); forwards.clear()
            }
            if (h.mosh) h.shell = true // la scelta dei soli tunnel è nascosta: Mosh serve a usare il terminale
            h.forwards = forwards.toList()
            if (h.mosh && h.jumpId.isNotEmpty()) { ui.toast(R.string.err_jump_mosh); return }
            if (!h.shell && forwards.isEmpty()) { ui.toast(R.string.e_no_tunnel); return }
            try {
                if (pw.value.isNotEmpty()) h.password = Secrets.encrypt(pw.value.toByteArray()) else if (forget) h.password = ""
                h.lastUsed = maxOf(h.lastUsed, Store.host(h.id)?.lastUsed ?: 0)
                Store.putHost(h)
                if (auto) Store.autoStart = h.id else if (Store.autoStart == h.id) Store.autoStart = ""
            } catch (e: Exception) {
                AlertDialog.Builder(this).setTitle(R.string.save_failed).setMessage(e.message).setPositiveButton(R.string.close, null).show()
                return
            }
            finish()
        }

        val save = ui.button(getString(R.string.save), primary = true) { submit() }.apply { layoutParams = ui.lp(l = 16, t = 8, r = 16, b = 12) }
        val body = ui.page(ui.header(getString(if (old == null) R.string.add_host else R.string.edit_host)), save)
        // Il margine sopra sta sulla riga: sui singoli campi, centrati in verticale, ne taglierebbe il bordo in basso.
        user.view.layoutParams = ui.lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f, r = 12)
        port.view.layoutParams = ui.lp(ui.dp(96))
        val guidedRow = ui.toggle(R.string.f_guided, R.string.n_guided, h.guided) { h.guided = it } as LinearLayout
        val guidedSwitch = guidedRow.getChildAt(1) as android.widget.Switch
        val about = ui.note("")
        // Parti della pagina che valgono solo per alcuni protocolli.
        val sshOnly = ArrayList<View>()
        val remoteOnly = ArrayList<View>()
        lateinit var onlyTunnels: View
        fun showProtocol() {
            fun View.show(on: Boolean) { visibility = if (on) View.VISIBLE else View.GONE }
            for (v in remoteOnly) v.show(!h.local)
            for (v in sshOnly) v.show(h.overSsh)
            onlyTunnels.show(!h.mosh)
            val note = when (h.protocol) {
                Protocol.SSH -> 0
                Protocol.MOSH -> R.string.n_mosh
                Protocol.TELNET -> R.string.telnet_warning
                Protocol.LOCAL -> R.string.n_local
            }
            if (note != 0) about.text = getString(note)
            about.show(note != 0)
        }
        body.addView(ui.choice(R.string.f_protocol, listOf(Protocol.SSH.name to "SSH", Protocol.MOSH.name to "Mosh", Protocol.TELNET.name to "Telnet",
            Protocol.LOCAL.name to getString(R.string.p_local)), h.protocol.name) {
            val before = h.protocol
            h.protocol = Protocol.valueOf(it)
            // Passando da SSH a Mosh la vista guidata resta come l'ha scelta l'utente.
            if (h.telnet != (before == Protocol.TELNET)) guidedSwitch.isChecked = h.telnet
            if (port.value == before.port.toString()) port.edit.setText(h.protocol.port.toString())
            showProtocol()
        })
        body.addView(about)
        body.addView(host.view)
        val login = ui.row(user.view, port.view).apply { layoutParams = ui.lp(t = 12) }
        body.addView(login)
        body.addView(name.view)
        body.addView(group.view)
        val groups = Store.groups()
        if (groups.isNotEmpty()) body.addView(android.widget.HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            addView(ui.row(*groups.map { g -> ui.button(g, color = ui.ink) { group.edit.setText(g) }.apply { layoutParams = ui.lp(ViewGroup.LayoutParams.WRAP_CONTENT, r = 8) } }.toTypedArray()))
            layoutParams = ui.lp(t = 8)
        })
        body.addView(colors())

        val access = ui.column(ui.section(R.string.access))
        body.addView(access)
        access.addView(ui.choice(R.string.f_key, listOf(Host.KEY_AUTO to getString(R.string.key_auto), Host.KEY_NONE to getString(R.string.key_none)) +
            Store.keys().map { it.id to it.name }, h.keyId) { h.keyId = it })
        access.addView(pw.view)
        if (hasPw) {
            lateinit var fb: View
            fb = ui.button(getString(R.string.forget_password)) { forget = true; pw.edit.hint = getString(R.string.password_ask); fb.visibility = View.GONE }
            access.addView(fb.apply { layoutParams = ui.lp(t = 8) })
        }

        body.addView(ui.section(R.string.session))
        body.addView(post.view)
        val reconnect = ui.toggle(R.string.f_reconnect, R.string.n_reconnect, h.reconnect) { h.reconnect = it }.apply { layoutParams = ui.lp(t = 8) }
        body.addView(reconnect)
        body.addView(ui.toggle(R.string.f_auto, R.string.n_auto, auto) { auto = it })
        body.addView(guidedRow)
        body.addView(ui.choice(R.string.f_menu_enter, listOf(Host.ENTER_AUTO to getString(R.string.enter_auto), Host.ENTER_ALWAYS to getString(R.string.enter_always),
            Host.ENTER_NEVER to getString(R.string.enter_never)), h.menuEnter) { h.menuEnter = it })
        body.addView(ui.choice(R.string.f_back, backKeys(this), h.backKey) { h.backKey = it })
        val advanced = ui.column(ui.toggle(R.string.f_compression, R.string.n_compression, h.compression) { h.compression = it })
        body.addView(advanced)
        advanced.addView(ui.toggle(R.string.f_agent, R.string.n_agent, h.agentForwarding) { h.agentForwarding = it })

        advanced.addView(ui.section(R.string.network))
        val others = Store.hosts().filter { it.id != h.id && it.overSsh }
        advanced.addView(ui.choice(R.string.f_jump, listOf("" to getString(R.string.jump_none)) + others.map { it.id to it.title }, h.jumpId) { h.jumpId = it })
        advanced.addView(ui.text(getString(R.string.tunnels), 14f, ui.muted).apply { layoutParams = ui.lp(l = 4, t = 16, b = 4) })
        forwardBox = ui.column()
        advanced.addView(forwardBox)
        advanced.addView(ui.button(getString(R.string.add_tunnel)) { addTunnel() })
        onlyTunnels = ui.toggle(R.string.f_only_tunnels, R.string.n_only_tunnels, !h.shell) { h.shell = !it }.apply { layoutParams = ui.lp(t = 8) }
        advanced.addView(onlyTunnels)
        sshOnly.addAll(listOf(user.view, access, advanced))
        remoteOnly.addAll(listOf(host.view, login, reconnect))
        showProtocol()
        showForwards()
        if (old == null) host.edit.requestFocus()
    }

    private fun colors(): View {
        val row = ui.row().apply { layoutParams = ui.lp(t = 12) }
        fun build() {
            row.removeAllViews()
            for (i in Ui.TAGS.indices) {
                val on = Ui.tagIndex(h.color) == i
                val dot = View(this).apply { background = ui.shape(Ui.TAGS[i], 16, if (on) ui.ink else 0); layoutParams = ui.lp(ui.dp(32), ui.dp(32)) }
                row.addView(ui.row(dot).apply {
                    setGravity(android.view.Gravity.CENTER)
                    layoutParams = ui.lp(ui.dp(48), ui.dp(48))
                    if (on) background = ui.shape(ui.line, 24)
                    isSelected = on
                    contentDescription = getString(R.string.color_n, i + 1)
                    setOnClickListener { h.color = i; build() }
                })
            }
        }
        build()
        return row
    }

    private fun showForwards() {
        forwardBox.removeAllViews()
        for (f in forwards) forwardBox.addView(ui.row(
            ui.text(f.label, 15f, mono = true).apply { layoutParams = ui.lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f) },
            ui.icon(R.drawable.ic_close, R.string.delete, ui.muted) { forwards.remove(f); showForwards() },
        ).apply { background = ui.shape(ui.surface, 10, ui.line); setPadding(ui.dp(14), 0, 0, 0); layoutParams = ui.lp(b = 8) })
    }

    private fun addTunnel() {
        val types = arrayOf(getString(R.string.t_local), getString(R.string.t_remote), getString(R.string.t_dynamic))
        AlertDialog.Builder(this).setTitle(R.string.add_tunnel).setItems(types) { _, i -> tunnelDetails(Forward.Type.values()[i]) }.show()
    }

    private fun tunnelDetails(type: Forward.Type) {
        val listen = ui.field(getString(if (type == Forward.Type.REMOTE) R.string.t_listen_server else R.string.t_listen_phone), "", InputType.TYPE_CLASS_NUMBER, if (type == Forward.Type.DYNAMIC) "1080" else "8080")
        val dest = ui.field(getString(if (type == Forward.Type.REMOTE) R.string.t_dest_phone else R.string.t_dest_server), "localhost", InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI)
        val port = ui.field(getString(R.string.t_dest_port), "", InputType.TYPE_CLASS_NUMBER, "80")
        val box = ui.column(listen.view).apply { setPadding(ui.dp(24), 0, ui.dp(24), 0) }
        if (type != Forward.Type.DYNAMIC) { box.addView(dest.view); box.addView(port.view) }
        val d = AlertDialog.Builder(this).setTitle(R.string.add_tunnel).setView(android.widget.ScrollView(this).apply { addView(box) })
            .setPositiveButton(R.string.add, null).setNegativeButton(R.string.cancel, null).create()
        d.show()
        d.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
            val l = listen.value.toIntOrNull()
            // Android non lascia aprire alle app le porte sotto la 1024.
            val min = if (type == Forward.Type.REMOTE) 1 else 1024
            if (l == null || l !in min..65535) { listen.error(getString(R.string.e_port_range, min)); return@setOnClickListener }
            val p = if (type == Forward.Type.DYNAMIC) 0 else port.value.toIntOrNull()
            if (p == null || type != Forward.Type.DYNAMIC && p !in 1..65535) { port.error(getString(R.string.e_port)); return@setOnClickListener }
            if (type != Forward.Type.DYNAMIC && dest.value.isBlank()) { dest.error(getString(R.string.e_host)); return@setOnClickListener }
            forwards.add(Forward(type, l, if (type == Forward.Type.DYNAMIC) "" else dest.value.trim(), p))
            showForwards()
            d.dismiss()
        }
    }
}
