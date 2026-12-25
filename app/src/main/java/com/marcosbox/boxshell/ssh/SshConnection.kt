package com.marcosbox.boxshell.ssh

import com.jcraft.jsch.ChannelDirectTCPIP
import com.jcraft.jsch.ChannelExec
import com.jcraft.jsch.ChannelSftp
import com.jcraft.jsch.ChannelShell
import com.jcraft.jsch.JSch
import com.jcraft.jsch.JSchException
import com.jcraft.jsch.Proxy
import com.jcraft.jsch.Session
import com.jcraft.jsch.SocketFactory
import com.jcraft.jsch.UIKeyboardInteractive
import com.jcraft.jsch.UserInfo
import java.io.InputStream
import java.io.OutputStream
import java.net.Socket
import java.util.concurrent.Executors
import java.util.concurrent.RejectedExecutionException

/** Domande all'utente durante la connessione. I metodi bloccano il thread di rete finché non arriva la risposta. */
interface Prompter {
    /** [oldFingerprint] non nullo significa che la chiave nota è diversa da quella ricevuta. */
    fun hostKey(host: String, type: String, fingerprint: String, oldFingerprint: String?): Boolean
    /** null se l'utente annulla. */
    fun password(user: String, host: String, retry: Boolean): String?
    fun passphrase(keyName: String, retry: Boolean): String?
    fun questions(title: String, instruction: String, prompts: List<String>, echo: List<Boolean>): List<String>?
}

class KeyMaterial(val name: String, val privateKey: ByteArray)

data class Forward(val type: Type, val listenPort: Int, val destHost: String, val destPort: Int) {
    enum class Type { LOCAL, REMOTE, DYNAMIC }
    val label: String get() = when (type) {
        Type.LOCAL -> "L $listenPort → $destHost:$destPort"
        Type.REMOTE -> "R $listenPort → $destHost:$destPort"
        Type.DYNAMIC -> "D $listenPort (SOCKS5)"
    }
}

class Target(
    val host: String, val port: Int, val user: String,
    val password: String? = null,
    val keys: List<KeyMaterial> = emptyList(),
)

class SshConfig(
    val target: Target,
    val jump: Target? = null,
    val forwards: List<Forward> = emptyList(),
    val compression: Boolean = false,
    val agentForwarding: Boolean = false,
    val keepAliveSeconds: Int = 30,
    val termType: String = "xterm-256color",
    /** false per usare solo i tunnel, senza aprire una shell. */
    val shell: Boolean = true,
)

class CancelledException : Exception()

/** Una connessione SSH con la sua shell e i suoi tunnel. */
class SshConnection(
    private val config: SshConfig,
    private val store: KnownHostsStore,
    private val prompter: Prompter,
    private val sink: Sink,
) : Connection {
    interface Sink {
        /** Chiamato dal thread di rete: se rallenta, rallenta anche il server (controllo di flusso SSH). */
        fun data(b: ByteArray, off: Int, len: Int)
        fun info(message: String) {}
        /** Solo Mosh: false se il server non risponde da un po', true quando torna. */
        fun contact(ok: Boolean) {}
        fun forwardFailed(f: Forward, reason: String) {}
        /** [exitCode] è null se la connessione è caduta, [CLOSED_BY_SERVER] se il server l'ha chiusa senza un codice. */
        fun closed(exitCode: Int?)
    }

    private val writer = Executors.newSingleThreadExecutor { r -> Thread(r, "ssh-write").apply { isDaemon = true } }
    @Volatile private var jumpSession: Session? = null
    @Volatile private var session: Session? = null
    @Volatile private var shell: ChannelShell? = null
    @Volatile private var out: OutputStream? = null
    @Volatile private var closing = false
    private val closedOnce = java.util.concurrent.atomic.AtomicBoolean()
    private val socks = ArrayList<SocksServer>()

    /** Ultima password accettata, da riusare per la riconnessione. */
    @Volatile var acceptedPassword: String? = null; private set

    /** Blocca finché la shell non è aperta; lancia un'eccezione se non riesce. */
    override fun connect(cols: Int, rows: Int) {
        try {
            val jump = config.jump
            val proxy = if (jump != null) {
                val js = open(jump, null)
                jumpSession = js
                JumpProxy(js)
            } else null
            val s = open(config.target, proxy)
            session = s
            if (closing) throw CancelledException()
            for (f in config.forwards) startForward(s, f)
            if (!config.shell) return
            val ch = s.openChannel("shell") as ChannelShell
            ch.setPtyType(config.termType, cols, rows, 0, 0)
            ch.setEnv("COLORTERM", "truecolor")
            if (config.agentForwarding) ch.setAgentForwarding(true)
            ch.outputStream = object : OutputStream() {
                override fun write(b: Int) = sink.data(byteArrayOf(b.toByte()), 0, 1)
                override fun write(b: ByteArray, off: Int, len: Int) = sink.data(b, off, len)
                override fun close() = channelClosed()
            }
            shell = ch
            out = ch.getOutputStream()
            ch.connect(20_000)
            if (closing) throw CancelledException()
        } catch (e: Throwable) {
            closing = true
            release()
            throw e
        }
    }

    /** Indirizzo del server a cui è collegata la sessione: Mosh deve parlare proprio con quello. */
    @Volatile var remoteAddress: java.net.InetAddress? = null; private set

    /** Esegue un comando e ne restituisce l'uscita, fino alla riga che soddisfa [until]. */
    fun exec(command: String, cols: Int, rows: Int, until: (String) -> Boolean): String {
        val s = session ?: throw IllegalStateException()
        val ch = s.openChannel("exec") as ChannelExec
        ch.setCommand(command)
        ch.setPtyType(config.termType, cols, rows, 0, 0)
        ch.setPty(true)
        val input = ch.inputStream
        val timer = java.util.Timer(true)
        try {
            ch.connect(20_000)
            // Un server che non risponde non deve lasciare la scheda in attesa per sempre.
            timer.schedule(object : java.util.TimerTask() { override fun run() = ch.disconnect() }, 20_000)
            val o = StringBuilder()
            val r = input.bufferedReader()
            while (o.length < 64_000) { val l = r.readLine() ?: break; o.append(l).append('\n'); if (until(l)) break }
            return o.toString()
        } finally { timer.cancel(); ch.disconnect() }
    }

    /** Canale per i file sulla stessa connessione. Va chiuso da chi lo chiede. */
    fun sftp(): ChannelSftp {
        val s = session?.takeIf { it.isConnected } ?: throw java.io.IOException("closed")
        return (s.openChannel("sftp") as ChannelSftp).also { it.connect(20_000) }
    }

    private fun open(t: Target, proxy: Proxy?): Session {
        val jsch = JSch()
        val checker = HostKeyChecker(store, prompter)
        jsch.hostKeyRepository = checker
        for (k in t.keys) {
            try {
                jsch.addIdentity(k.name, k.privateKey, null, null)
            } catch (e: JSchException) {
                sink.info("${k.name}: ${e.message}")
            }
        }
        val s = jsch.getSession(t.user, t.host, t.port)
        s.setHostKeyAlias(if (t.port == 22) t.host else "[${t.host}]:${t.port}")
        s.setConfig("StrictHostKeyChecking", "yes")
        s.setConfig("PreferredAuthentications", "publickey,keyboard-interactive,password")
        s.setConfig("MaxAuthTries", "6")
        if (config.compression) {
            s.setConfig("compression.s2c", "zlib@openssh.com,zlib,none")
            s.setConfig("compression.c2s", "zlib@openssh.com,zlib,none")
        }
        val ui = Auth(t)
        s.userInfo = ui
        if (proxy != null) s.setProxy(proxy) else if (config.jump == null) s.setSocketFactory(object : SocketFactory {
            override fun createSocket(host: String, port: Int): Socket {
                val k = Socket()
                k.connect(java.net.InetSocketAddress(host, port), 20_000)
                remoteAddress = k.inetAddress
                return k
            }
            override fun getInputStream(k: Socket): InputStream = k.getInputStream()
            override fun getOutputStream(k: Socket): OutputStream = k.getOutputStream()
        })
        s.setDaemonThread(true)
        s.serverAliveInterval = config.keepAliveSeconds * 1000
        s.serverAliveCountMax = 3
        // Registrata subito, così disconnect() interrompe anche una connessione in corso.
        if (proxy == null && config.jump != null) jumpSession = s else session = s
        if (closing) throw CancelledException()
        try {
            // Il tempo limite vale per la singola lettura: l'attesa delle risposte dell'utente non conta.
            s.connect(20_000)
        } catch (e: JSchException) {
            if (closing || ui.cancelled || checker.rejected) throw CancelledException()
            throw e
        }
        if (proxy != null || config.jump == null) {
            acceptedPassword = ui.lastPassword
        }
        return s
    }

    private fun startForward(s: Session, f: Forward) {
        try {
            when (f.type) {
                Forward.Type.LOCAL -> s.setPortForwardingL("127.0.0.1", f.listenPort, f.destHost, f.destPort)
                Forward.Type.REMOTE -> s.setPortForwardingR(f.listenPort, f.destHost, f.destPort)
                Forward.Type.DYNAMIC -> synchronized(socks) { socks.add(SocksServer(s, f.listenPort).also { it.start() }) }
            }
        } catch (e: Exception) {
            sink.forwardFailed(f, e.cause?.message ?: e.message ?: "")
        }
    }

    companion object { const val CLOSED_BY_SERVER = -1 }

    override fun write(data: ByteArray) = submit {
        val o = out ?: return@submit
        o.write(data)
        o.flush()
    }

    override fun resize(cols: Int, rows: Int) = submit { shell?.setPtySize(cols, rows, 0, 0) }

    private fun submit(block: () -> Unit) {
        try {
            writer.execute(Runnable { try { block() } catch (_: Exception) { /* la chiusura arriva dal thread di lettura */ } })
        } catch (_: RejectedExecutionException) { }
    }

    private fun channelClosed() {
        if (closing || !closedOnce.compareAndSet(false, true)) return
        // Fuori dal thread di rete: serve che la sessione elabori prima il codice di uscita.
        Thread({
            val ch = shell
            var i = 0
            while (ch != null && ch.exitStatus < 0 && session?.isConnected == true && i++ < 10) Thread.sleep(30)
            val code = ch?.exitStatus ?: -1
            closing = true
            release()
            sink.closed(if (code >= 0) code else null)
        }, "ssh-close").apply { isDaemon = true }.start()
    }

    val isConnected: Boolean get() = session?.isConnected == true && !closing

    /** Chiude senza chiamare [Sink.closed]. Si può chiamare da qualsiasi thread, anche dall'interfaccia. */
    override fun disconnect() {
        closing = true
        Thread({ release() }, "ssh-disconnect").apply { isDaemon = true }.start()
    }

    private fun release() {
        synchronized(socks) { socks.forEach { it.stop() }; socks.clear() }
        try { shell?.disconnect() } catch (_: Exception) { }
        try { session?.disconnect() } catch (_: Exception) { }
        try { jumpSession?.disconnect() } catch (_: Exception) { }
        writer.shutdown()
    }

    /** Risponde a JSch con le credenziali salvate, poi chiede all'utente. */
    private inner class Auth(private val t: Target) : UserInfo, UIKeyboardInteractive {
        var cancelled = false
        var lastPassword: String? = null
        private var savedTried = false
        private var asked = 0
        private var phrase: String? = null
        private val phraseAsked = HashSet<String>()

        private fun nextPassword(): String? {
            if (!savedTried) {
                savedTried = true
                if (!t.password.isNullOrEmpty()) { lastPassword = t.password; return t.password }
            }
            val p = prompter.password(t.user, t.host, asked++ > 0 || !t.password.isNullOrEmpty())
            if (p == null) cancelled = true
            lastPassword = p
            return p
        }

        private var current: String? = null
        override fun promptPassword(message: String?): Boolean { current = nextPassword(); return current != null }
        override fun getPassword(): String? = current

        override fun promptPassphrase(message: String?): Boolean {
            val name = message?.substringAfter("Passphrase for ", "") ?: ""
            val k = t.keys.firstOrNull { it.name == name }
            // La passphrase si controlla qui: si richiede subito se è sbagliata, senza consumare tentativi sul server.
            do {
                phrase = prompter.passphrase(name, !phraseAsked.add(name))
                val p = phrase
            } while (p != null && k != null && !SshKeys.check(k.privateKey, p))
            // Senza passphrase si salta la chiave e si prosegue con la password.
            return phrase != null
        }
        override fun getPassphrase(): String? = phrase
        override fun promptYesNo(message: String?) = false
        override fun showMessage(message: String?) { // L'avviso di chiave cambiata lo mostra già il controllo dedicato.
            if (!message.isNullOrBlank() && "REMOTE HOST IDENTIFICATION" !in message) sink.info(message) }

        override fun promptKeyboardInteractive(destination: String?, name: String?, instruction: String?,
                                               prompt: Array<String>?, echo: BooleanArray?): Array<String>? {
            val q = prompt ?: return emptyArray()
            if (q.isEmpty()) return emptyArray()
            // Caso comune: il server chiede solo la password in questo modo.
            if (q.size == 1 && echo?.getOrNull(0) != true && q[0].contains("assword", true)) {
                val p = nextPassword() ?: return null
                return arrayOf(p)
            }
            val r = prompter.questions(name ?: "", instruction ?: "", q.toList(), q.indices.map { echo?.getOrNull(it) == true })
            if (r == null) { cancelled = true; return null }
            return r.toTypedArray()
        }
    }

    /** Raggiunge la destinazione attraverso un'altra sessione SSH, senza aprire porte sul telefono. */
    private class JumpProxy(private val jump: Session) : Proxy {
        private var ch: ChannelDirectTCPIP? = null
        private var input: InputStream? = null
        private var output: OutputStream? = null
        override fun connect(f: SocketFactory?, host: String, port: Int, timeout: Int) {
            val c = jump.getStreamForwarder(host, port) as ChannelDirectTCPIP
            input = c.inputStream
            output = c.outputStream
            c.connect(timeout)
            ch = c
        }
        override fun getInputStream() = input
        override fun getOutputStream() = output
        override fun getSocket(): Socket? = null
        override fun close() { ch?.disconnect() }
    }
}
