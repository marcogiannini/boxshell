package com.marcosbox.boxshell.session

import com.marcosbox.boxshell.App
import com.marcosbox.boxshell.R
import com.marcosbox.boxshell.data.Host
import com.marcosbox.boxshell.data.Protocol
import com.marcosbox.boxshell.data.Secrets
import com.marcosbox.boxshell.data.Store
import com.marcosbox.boxshell.local.LocalConnection
import com.marcosbox.boxshell.mosh.MoshConnection
import com.marcosbox.boxshell.mosh.MoshMissingException
import com.marcosbox.boxshell.ssh.CancelledException
import com.marcosbox.boxshell.ssh.Connection
import com.marcosbox.boxshell.ssh.Forward
import com.marcosbox.boxshell.ssh.KeyMaterial
import com.marcosbox.boxshell.ssh.Prompter
import com.marcosbox.boxshell.ssh.SshConfig
import com.marcosbox.boxshell.ssh.SshConnection
import com.marcosbox.boxshell.ssh.Target
import com.marcosbox.boxshell.telnet.TelnetConnection
import com.marcosbox.boxshell.term.Terminal
import java.util.concurrent.CompletableFuture

/** Domanda in attesa di risposta: la schermata del terminale la mostra e completa [answer]. */
sealed class Prompt<T> {
    val answer = CompletableFuture<T?>()

    class HostKey(val host: String, val type: String, val fingerprint: String, val old: String?) : Prompt<Boolean>()
    class Questions(val title: String, val note: String, val prompts: List<String>, val echo: List<Boolean>) : Prompt<List<String>>()
}

enum class State { CONNECTING, CONNECTED, WAITING, CLOSED }

/** Una scheda del terminale: tiene insieme emulatore, connessione e stato, e sopravvive alle schermate. */
class TermSession(val host: Host) {
    val terminal = Terminal(80, 24)

    /** Primo menu incontrato nella vista guidata: da lì non si torna più indietro. */
    var mainMenu: List<com.marcosbox.boxshell.term.GuidedScreen.Option>? = null
    /** Voci scelte per arrivare alla schermata attuale, e quelle ancora da ripetere dopo una caduta di linea. */
    val trail = com.marcosbox.boxshell.term.Trail()
    var resume: List<com.marcosbox.boxshell.term.Trail.Step> = emptyList()
    private var goal: List<com.marcosbox.boxshell.term.Trail.Step> = emptyList()
    /** La linea è caduta: al prossimo collegamento si torna dove si era. */
    private var dropped = false
    var connectedAt = 0L; private set
    /** Dopo una riconnessione resta falso finché sullo schermo c'è ancora quello di prima. */
    @Volatile var fresh = true; private set
    /** Il tasto Indietro ha già funzionato: se una volta non succede nulla non c'è niente da scegliere. */
    var backWorked = false
    var recoveries = 0; private set

    @Volatile var state = State.CONNECTING; private set
    /** Motivo della chiusura, da mostrare all'utente. */
    @Volatile var reason = ""; private set
    @Volatile var title = ""; private set
    @Volatile var prompt: Prompt<*>? = null; private set
    @Volatile var connectedOnce = false; private set

    /** Mosh: il server non si sente da qualche secondo, ma la sessione resta viva. */
    @Volatile var silent = false; private set

    /** Chiamata dal thread di rete a ogni blocco di dati. */
    @Volatile var onOutput: (() -> Unit)? = null
    @Volatile var onBell: (() -> Unit)? = null

    @Volatile private var conn: Connection? = null
    private var attempt = 0
    /** Distingue la connessione attuale da quelle già abbandonate. */
    @Volatile private var epoch = 0
    @Volatile private var typedPassword: String? = null
    private val retry = Runnable { connect() }

    init {
        terminal.listener = object : Terminal.Listener {
            override fun reply(data: ByteArray) { conn?.write(data) }
            override fun bell() { onBell?.invoke() }
            override fun title(text: String) { this@TermSession.title = text; Sessions.changed() }
        }
    }

    /** Da chiamare sul thread principale. */
    fun connect() {
        if (!dropped) goal = emptyList() else if (resume.isEmpty()) goal = trail.path
        resume = goal
        trail.clear()
        mainMenu = null
        Sessions.main.removeCallbacks(retry)
        conn?.disconnect()
        val e = ++epoch
        state = State.CONNECTING
        reason = ""
        silent = false
        Sessions.changed()
        Thread({ run(e) }, "ssh-connect").start()
    }

    private fun run(e: Int) {
        // I gestionali ridisegnano da capo: i resti della schermata di prima li confonderebbero.
        var clean = connectedOnce && host.telnet
        fresh = !clean
        val sink = object : SshConnection.Sink {
            override fun data(b: ByteArray, off: Int, len: Int) {
                if (e != epoch) return
                if (clean) { clean = false; val c = "\u001b[0m\u001b[2J\u001b[H".toByteArray(); terminal.feed(c, 0, c.size) }
                terminal.feed(b, off, len)
                fresh = true
                onOutput?.invoke()
            }
            override fun info(message: String) = say(e, message)
            override fun forwardFailed(f: Forward, reason: String) = say(e, App.instance.getString(R.string.tunnel_failed, f.label, reason))
            override fun contact(ok: Boolean) { if (e == epoch) { silent = !ok; Sessions.changed() } }
            override fun closed(exitCode: Int?) { Sessions.main.post { if (e == epoch) ended(exitCode) } }
        }
        try {
            val c: Connection = when (host.protocol) {
                Protocol.SSH -> ssh(e, sink)
                Protocol.MOSH -> MoshConnection(ssh(e, sink), sink)
                Protocol.TELNET -> TelnetConnection(host.host, host.port, sink)
                Protocol.LOCAL -> LocalConnection(App.instance, sink)
            }
            conn = c
            if (e != epoch) { c.disconnect(); return }
            c.connect(terminal.cols, terminal.rows)
            (c as? SshConnection ?: (c as? MoshConnection)?.ssh)?.acceptedPassword?.let { typedPassword = it }
            Sessions.main.post {
                if (e != epoch) return@post
                state = State.CONNECTED
                if (dropped) recoveries++
                dropped = false
                connectedAt = System.currentTimeMillis()
                connectedOnce = true
                if (!host.shell) say(e, App.instance.getString(R.string.tunnels_active, host.forwards.joinToString("\n") { "  " + it.label }))
                if (Store.host(host.id) != null) { host.lastUsed = System.currentTimeMillis(); Store.host(host.id)?.let { it.lastUsed = host.lastUsed; Store.putHost(it) } }
                Sessions.changed()
                // La vista può aver cambiato dimensioni durante la connessione.
                c.resize(terminal.cols, terminal.rows)
                if (host.shell && host.postLogin.isNotBlank()) c.write((host.postLogin.trimEnd() + "\n").replace('\n', '\r').toByteArray())
            }
        } catch (x: CancelledException) {
            Sessions.main.post { if (e == epoch) close(App.instance.getString(R.string.cancelled)) }
        } catch (x: Throwable) {
            Sessions.main.post { if (e == epoch) { if (connectedOnce && !host.local && isNetwork(x)) lost(Errors.explain(x)) else close(Errors.explain(x)) } }
        }
    }

    private fun ssh(e: Int, sink: SshConnection.Sink): SshConnection {
        val jump = Store.host(host.jumpId)?.takeIf { it.id != host.id }
        // Mosh parla direttamente con il server via UDP: attraverso un altro host non può passare.
        if (jump != null && host.mosh) throw IllegalStateException(App.instance.getString(R.string.err_jump_mosh))
        if (jump?.overSsh == false) throw IllegalStateException(App.instance.getString(R.string.err_jump_ssh, jump.title))
        val cfg = SshConfig(target(host, typedPassword), jump?.let { target(it, null) }, host.forwards,
            host.compression, host.agentForwarding, shell = host.shell && !host.mosh)
        return SshConnection(cfg, Store, Asker(e), sink)
    }

    private fun isNetwork(x: Throwable) = x !is MoshMissingException && x.message?.startsWith("Auth ") != true

    private fun ended(code: Int?) {
        terminal.resetModes()
        dropped = false
        // Una connessione che cade subito non deve far ripartire i tentativi da capo.
        if (System.currentTimeMillis() - connectedAt > 15_000) attempt = 0
        if (code == SshConnection.CLOSED_BY_SERVER) close(App.instance.getString(R.string.closed_by_server))
        else if (code == null) lost(App.instance.getString(R.string.connection_lost))
        else if (code == 0) Sessions.remove(this)
        else close(App.instance.getString(R.string.exit_code, code))
    }

    /** Connessione caduta: riprova a intervalli crescenti, se l'host lo prevede. */
    private fun lost(why: String) {
        dropped = true
        if (!host.reconnect || attempt >= MAX_ATTEMPTS) { close(why); return }
        epoch++
        conn?.disconnect()
        state = State.WAITING
        // Senza rete è inutile riprovare: si riparte appena torna.
        if (!Net.online) { reason = App.instance.getString(R.string.waiting_net); Sessions.changed(); return }
        val s = DELAYS[minOf(attempt++, DELAYS.size - 1)]
        reason = App.instance.getString(R.string.retry_in, why, s)
        Sessions.changed()
        Sessions.main.postDelayed(retry, s * 1000L)
    }

    /** È tornata la rete: chi aspettava riparte subito. */
    fun networkBack() {
        if (state != State.WAITING) return
        attempt = 0
        Sessions.main.removeCallbacks(retry)
        Sessions.main.postDelayed(retry, 300)
    }

    private fun close(why: String) {
        state = State.CLOSED
        reason = why
        attempt = 0
        Sessions.changed()
    }

    /** Chiude definitivamente: chiamata quando la scheda viene tolta. */
    fun dispose() {
        epoch++
        Sessions.main.removeCallbacks(retry)
        prompt?.answer?.complete(null)
        prompt = null
        state = State.CLOSED
        conn?.disconnect()
    }

    /** Canale per i file, sulla connessione già aperta. Da chiamare fuori dal thread principale. */
    fun sftp(): com.jcraft.jsch.ChannelSftp = when (val c = conn) {
        is SshConnection -> c.sftp()
        is MoshConnection -> c.sftp()
        else -> throw java.io.IOException("closed")
    }

    fun write(b: ByteArray) { if (state == State.CONNECTED && b.isNotEmpty()) conn?.write(b) }

    fun resize(cols: Int, rows: Int) {
        if (cols == terminal.cols && rows == terminal.rows) return
        terminal.resize(cols, rows)
        if (state == State.CONNECTED || host.mosh) conn?.resize(terminal.cols, terminal.rows)
    }

    private fun say(e: Int, message: String) {
        if (e != epoch) return
        terminal.feed(message.trimEnd().replace("\r", "").replace("\n", "\r\n") + "\r\n")
        onOutput?.invoke()
    }

    private fun target(h: Host, typed: String?): Target {
        val saved = typed ?: h.password.takeIf { it.isNotEmpty() }?.let { Secrets.decrypt(it) }?.let { String(it) }
        val keys = when (h.keyId) {
            Host.KEY_NONE -> emptyList()
            // I server rifiutano dopo pochi tentativi: in automatico si provano al massimo 5 chiavi, senza passphrase.
            Host.KEY_AUTO -> Store.keys().filter { !it.hasPassphrase }.take(5)
            else -> listOfNotNull(Store.key(h.keyId))
        }
        return Target(h.host, h.port, h.user, saved, keys.mapNotNull { k -> Secrets.decrypt(k.secret)?.let { KeyMaterial(k.name, it) } })
    }

    private inner class Asker(private val e: Int) : Prompter {
        private fun <T> ask(p: Prompt<T>): T? {
            if (e != epoch) return null
            prompt = p
            Sessions.changed()
            return try { p.answer.get() } catch (_: Exception) { null } finally {
                if (prompt === p) prompt = null
                Sessions.changed()
            }
        }

        private fun secret(title: String, retry: Boolean): String? = ask(Prompt.Questions(title,
            if (retry) App.instance.getString(R.string.not_accepted) else "", listOf(""), listOf(false)))?.firstOrNull()

        override fun hostKey(host: String, type: String, fingerprint: String, oldFingerprint: String?) =
            ask(Prompt.HostKey(host, type, fingerprint, oldFingerprint)) == true
        override fun password(user: String, host: String, retry: Boolean) =
            secret(App.instance.getString(R.string.password_for, "$user@$host"), retry)
        override fun passphrase(keyName: String, retry: Boolean) =
            secret(App.instance.getString(R.string.passphrase_for, keyName), retry)
        override fun questions(title: String, instruction: String, prompts: List<String>, echo: List<Boolean>) =
            ask(Prompt.Questions(title.ifBlank { App.instance.getString(R.string.server_asks) }, instruction, prompts, echo))
    }

    private companion object { val DELAYS = intArrayOf(1, 2, 4, 8, 15, 30, 30, 60); const val MAX_ATTEMPTS = 40 }
}

/** Traduce gli errori di rete e di JSch in frasi comprensibili. */
object Errors {
    fun explain(x: Throwable): String {
        val app = App.instance
        val chain = generateSequence(x) { it.cause }.take(6).toList()
        val text = chain.joinToString(" ") { it.message ?: "" }
        return when {
            x is MoshMissingException -> app.getString(R.string.err_mosh, x.output)
            chain.any { it is java.net.UnknownHostException } -> app.getString(R.string.err_unknown_host)
            "refused" in text -> app.getString(R.string.err_refused)
            chain.any { it is java.net.SocketTimeoutException } || "timeout" in text -> app.getString(R.string.err_timeout)
            chain.any { it is java.net.NoRouteToHostException } || "unreachable" in text -> app.getString(R.string.err_unreachable)
            "Auth fail" in text || "Auth cancel" in text -> app.getString(R.string.err_auth)
            "Algorithm negotiation" in text -> app.getString(R.string.err_algorithms)
            else -> app.getString(R.string.err_generic, x.message ?: x.javaClass.simpleName)
        }
    }
}
