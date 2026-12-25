package com.marcosbox.boxshell.mosh

import com.jcraft.jsch.ChannelSftp
import com.marcosbox.boxshell.ssh.Connection
import com.marcosbox.boxshell.ssh.SshConnection

/** Sul server non c'è mosh-server, oppure non è partito: [output] è quello che ha risposto. */
class MoshMissingException(val output: String) : Exception(output)

/** Accede via SSH, avvia mosh-server e poi prosegue via UDP. La connessione SSH resta per i tunnel e i file, finché regge. */
class MoshConnection(val ssh: SshConnection, private val sink: SshConnection.Sink) : Connection {
    @Volatile private var client: MoshClient? = null
    @Volatile private var closed = false

    /** Ultima misura chiesta: durante l'accesso la tastiera si apre e lo schermo cambia altezza. */
    @Volatile private var size: Pair<Int, Int>? = null

    override fun connect(cols: Int, rows: Int) {
        ssh.connect(cols, rows)
        val out = try { ssh.exec(START, cols, rows) { READY.containsMatchIn(it) } } catch (e: Throwable) { ssh.disconnect(); throw e }
        val m = READY.find(out)
        val address = ssh.remoteAddress
        if (m == null || address == null) { ssh.disconnect(); throw MoshMissingException(out.trim().takeLast(300)) }
        val c = MoshClient(address, m.groupValues[1].toInt(), m.groupValues[2], object : MoshClient.Sink {
            override fun output(b: ByteArray) { if (!closed) sink.data(b, 0, b.size) }
            override fun contact(ok: Boolean) { if (!closed) sink.contact(ok) }
            override fun ended() { if (!closed) { closed = true; ssh.disconnect(); sink.closed(0) } }
        })
        client = c
        size.let { c.start(it?.first ?: cols, it?.second ?: rows) }
        if (closed) c.stop()
    }

    override fun write(data: ByteArray) { client?.write(data) }
    override fun resize(cols: Int, rows: Int) { size = cols to rows; client?.resize(cols, rows) }
    override fun disconnect() { closed = true; client?.stop(); ssh.disconnect() }
    fun sftp(): ChannelSftp = ssh.sftp()

    private companion object {
        val READY = Regex("MOSH CONNECT (\\d+) ([A-Za-z0-9+/]{22})")
        /** Cerca una codifica UTF-8 disponibile: senza, mosh-server non parte. Le cartelle in più servono sui Mac. */
        const val START = "PATH=\"\$PATH:/usr/local/bin:/opt/homebrew/bin:/opt/local/bin\"; " +
            "L=\$(locale -a 2>/dev/null | grep -iE 'utf-?8' | head -n 1); mosh-server new -s -c 256 -l LANG=\${L:-C.UTF-8}"
    }
}
