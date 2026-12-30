package com.marcosbox.boxshell.telnet

import com.marcosbox.boxshell.ssh.CancelledException
import com.marcosbox.boxshell.ssh.Connection
import com.marcosbox.boxshell.ssh.SshConnection
import java.io.ByteArrayOutputStream
import java.net.InetSocketAddress
import java.net.Socket
import java.net.SocketTimeoutException
import java.util.concurrent.Executors
import java.util.concurrent.RejectedExecutionException

/**
 * Client Telnet (RFC 854) con echo, tipo di terminale e dimensioni della finestra.
 * Risponde alle richieste del server senza avviare trattative: così funziona anche con servizi di solo testo.
 */
class TelnetConnection(
    private val host: String,
    private val port: Int,
    private val sink: SshConnection.Sink,
    private val termType: String = "xterm-256color",
) : Connection {
    private val socket = Socket()
    private val writer = Executors.newSingleThreadExecutor { r -> Thread(r, "telnet-write").apply { isDaemon = true } }
    @Volatile private var closing = false
    @Suppress("unused") private var descriptor: Any? = null
    @Volatile private var cols = 80
    @Volatile private var rows = 24

    // Opzioni attive: nostre (WILL) e del server (DO).
    private val ours = BooleanArray(256)
    private val theirs = BooleanArray(256)
    /** Il server ha mandato almeno un comando Telnet: non è un servizio di solo testo. */
    @Volatile private var negotiated = false
    @Volatile private var remoteEcho = false
    @Volatile private var naws = false

    /** Riga in composizione quando il server non fa l'eco. Usata solo dal thread di scrittura. */
    private val line = StringBuilder()

    override fun connect(cols: Int, rows: Int) {
        this.cols = cols
        this.rows = rows
        try {
            socket.tcpNoDelay = true
            socket.keepAlive = true
            // InetSocketAddress risolve il nome; un errore di DNS diventa UnknownHostException.
            socket.connect(InetSocketAddress(java.net.InetAddress.getByName(host), port), 20_000)
            socket.soTimeout = 30_000
            // Senza risposta per 90 secondi la linea è persa: Linux di suo aspetterebbe un quarto d'ora.
            try {
                val f = android.os.ParcelFileDescriptor.fromSocket(socket)
                android.system.Os.setsockoptInt(f.fileDescriptor, 6, 18, 90_000)
                // Prima di Android 10 non è una copia: chiuderla, o lasciarla al garbage collector, chiuderebbe la connessione.
                if (android.os.Build.VERSION.SDK_INT >= 29) f.close() else descriptor = f
            } catch (_: Throwable) { }
        } catch (e: Exception) {
            release()
            throw if (closing) CancelledException() else e
        }
        if (closing) { release(); throw CancelledException() }
        Thread({ read() }, "telnet-read").apply { isDaemon = true }.start()
    }

    private fun read() {
        val buf = ByteArray(32 * 1024)
        // true se è stato il server a chiudere, false se è caduta la linea.
        val clean = try {
            val inp = socket.getInputStream()
            var n = 0
            while (n >= 0) {
                n = try { inp.read(buf) } catch (e: SocketTimeoutException) { if (negotiated) raw(IAC, NOP); 0 }
                if (n > 0) receive(buf, n)
            }
            true
        } catch (e: Exception) { false }
        val mine = closing
        closing = true
        release()
        if (!mine) sink.closed(if (clean) SshConnection.CLOSED_BY_SERVER else null)
    }

    // --- ricezione: solo dal thread di lettura ---

    private var state = DATA
    private var verb = 0
    private val sub = ByteArrayOutputStream()

    /** Toglie i comandi Telnet da [b] e passa il resto al terminale. */
    internal fun receive(b: ByteArray, len: Int) {
        var out = 0 // il testo si compatta nello stesso blocco: non può che accorciarsi
        for (i in 0 until len) {
            val c = b[i].toInt() and 0xFF
            when (state) {
                DATA -> if (c == IAC) state = CMD else b[out++] = b[i]
                CMD -> when (c) {
                    IAC -> { b[out++] = b[i]; state = DATA }
                    WILL, WONT, DO, DONT -> { verb = c; state = OPT }
                    SB -> { sub.reset(); state = SUB }
                    else -> { negotiated = true; state = DATA }
                }
                OPT -> { negotiated = true; option(verb, c); state = DATA }
                SUB -> if (c == IAC) state = SUB_IAC else if (sub.size() < 1024) sub.write(c)
                SUB_IAC -> if (c == SE) { subnegotiation(sub.toByteArray()); state = DATA }
                    else { if (c == IAC) sub.write(c); state = SUB }
            }
        }
        if (out > 0) sink.data(b, 0, out)
    }

    /** Si risponde solo se qualcosa cambia, altrimenti i due lati si rincorrerebbero all'infinito. */
    private fun option(v: Int, o: Int) {
        when (v) {
            WILL -> if (!theirs[o]) {
                if (o == ECHO || o == SGA || o == BINARY) { theirs[o] = true; raw(IAC, DO, o); if (o == ECHO) echo(true) } else raw(IAC, DONT, o)
            }
            WONT -> if (theirs[o]) { theirs[o] = false; raw(IAC, DONT, o); if (o == ECHO) echo(false) }
            DO -> if (!ours[o]) {
                if (o == TTYPE || o == NAWS || o == SGA || o == BINARY) {
                    ours[o] = true
                    raw(IAC, WILL, o)
                    if (o == NAWS) { naws = true; sendSize() }
                } else raw(IAC, WONT, o)
            }
            DONT -> if (ours[o]) { ours[o] = false; if (o == NAWS) naws = false; raw(IAC, WONT, o) }
        }
    }

    private fun echo(on: Boolean) = submit {
        remoteEcho = on
        // Quanto scritto prima del cambio va comunque consegnato.
        if (on && line.isNotEmpty()) { out(line.toString().toByteArray()); line.setLength(0) }
    }

    private fun subnegotiation(s: ByteArray) {
        if (s.size >= 2 && s[0].toInt() == TTYPE && s[1].toInt() == 1 && ours[TTYPE])
            send(byteArrayOf(IAC.toByte(), SB.toByte(), TTYPE.toByte(), 0) + termType.toByteArray() + byteArrayOf(IAC.toByte(), SE.toByte()))
    }

    // --- invio ---

    override fun write(data: ByteArray) = submit { if (remoteEcho) out(data) else edit(String(data)) }

    /** Il server non fa l'eco: la riga si scrive e si corregge qui, e parte con Invio. */
    private fun edit(s: String) {
        if (s.startsWith("\u001b")) {
            // Esc e tasti funzione sono comandi per il programma remoto: partono subito, dopo quanto già scritto.
            // Le frecce no, se il server è un servizio di puro testo che non parla Telnet.
            if (!negotiated && s.length == 3 && s[2] in 'A'..'D') return
            out((line.toString() + s).toByteArray())
            line.setLength(0)
            return
        }
        for (c in s) when {
            c == '\r' || c == '\n' -> { show("\r\n"); out((line.toString() + "\r").toByteArray()); line.setLength(0) }
            c == '\u007f' || c == '\b' -> if (line.isNotEmpty()) {
                val n = if (line.length > 1 && Character.isLowSurrogate(line[line.length - 1])) 2 else 1
                line.setLength(line.length - n)
                show(if (n == 2) "\b\b  \b\b" else "\b \b")
            }
            c < ' ' && c != '\t' -> out(byteArrayOf(c.code.toByte()))
            else -> { line.append(c); if (!Character.isSurrogate(c)) show(c.toString()) else if (Character.isLowSurrogate(c)) show(line.substring(maxOf(0, line.length - 2))) }
        }
    }

    private fun show(s: String) { val b = s.toByteArray(); sink.data(b, 0, b.size) }

    /** Raddoppia i byte 255 e completa i ritorni a capo come chiede il protocollo. */
    private fun out(d: ByteArray) {
        val o = ByteArrayOutputStream(d.size + 8)
        for (x in d) {
            o.write(x.toInt())
            if (x.toInt() and 0xFF == IAC) o.write(IAC)
            else if (x == '\r'.code.toByte() && !ours[BINARY]) o.write(if (remoteEcho) 0 else 10)
        }
        socket.getOutputStream().write(o.toByteArray())
    }

    override fun resize(cols: Int, rows: Int) {
        this.cols = cols
        this.rows = rows
        if (naws) sendSize()
    }

    private fun sendSize() {
        val o = ByteArrayOutputStream()
        o.write(IAC); o.write(SB); o.write(NAWS)
        for (v in intArrayOf(cols shr 8, cols and 255, rows shr 8, rows and 255)) { o.write(v); if (v == IAC) o.write(IAC) }
        o.write(IAC); o.write(SE)
        send(o.toByteArray())
    }

    private fun raw(vararg v: Int) = send(ByteArray(v.size) { v[it].toByte() })
    private fun send(b: ByteArray) = submit { socket.getOutputStream().write(b) }

    private fun submit(block: () -> Unit) {
        try {
            writer.execute(Runnable { try { block() } catch (_: Exception) { /* la chiusura arriva dal thread di lettura */ } })
        } catch (_: RejectedExecutionException) { }
    }

    override fun disconnect() {
        closing = true
        Thread({ release() }, "telnet-disconnect").apply { isDaemon = true }.start()
    }

    private fun release() {
        try { socket.close() } catch (_: Exception) { }
        writer.shutdown()
    }

    private companion object {
        const val SE = 240; const val NOP = 241; const val SB = 250
        const val WILL = 251; const val WONT = 252; const val DO = 253; const val DONT = 254; const val IAC = 255
        const val BINARY = 0; const val ECHO = 1; const val SGA = 3; const val TTYPE = 24; const val NAWS = 31
        const val DATA = 0; const val CMD = 1; const val OPT = 2; const val SUB = 3; const val SUB_IAC = 4
    }
}
