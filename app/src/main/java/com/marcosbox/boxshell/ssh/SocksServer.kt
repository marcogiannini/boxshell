package com.marcosbox.boxshell.ssh

import com.jcraft.jsch.ChannelDirectTCPIP
import com.jcraft.jsch.Session
import java.io.DataInputStream
import java.io.InputStream
import java.io.OutputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket

/** Tunnel dinamico: un piccolo proxy SOCKS5 in ascolto solo sul telefono. */
internal class SocksServer(private val session: Session, port: Int) {
    private val server = ServerSocket(port, 50, InetAddress.getByName("127.0.0.1"))
    private val clients = java.util.Collections.newSetFromMap(java.util.concurrent.ConcurrentHashMap<Socket, Boolean>())
    val port: Int get() = server.localPort

    fun start() = spawn("socks-accept") {
        while (true) {
            val s = server.accept()
            clients.add(s)
            spawn("socks-client") { try { serve(s) } finally { clients.remove(s); close(s) } }
        }
    }

    fun stop() {
        try { server.close() } catch (_: Exception) { }
        for (c in clients) close(c)
    }

    private fun serve(s: Socket) {
        s.soTimeout = 15_000
        s.tcpNoDelay = true
        val inp = DataInputStream(s.getInputStream())
        val out = s.getOutputStream()
        if (inp.readUnsignedByte() != 5) return
        val methods = ByteArray(inp.readUnsignedByte())
        inp.readFully(methods)
        if (methods.none { it.toInt() == 0 }) { out.write(byteArrayOf(5, -1)); return }
        out.write(byteArrayOf(5, 0))
        if (inp.readUnsignedByte() != 5) return
        val cmd = inp.readUnsignedByte()
        inp.readUnsignedByte()
        val host = when (inp.readUnsignedByte()) {
            1 -> InetAddress.getByAddress(ByteArray(4).also { inp.readFully(it) }).hostAddress
            3 -> String(ByteArray(inp.readUnsignedByte()).also { inp.readFully(it) }, Charsets.US_ASCII)
            4 -> InetAddress.getByAddress(ByteArray(16).also { inp.readFully(it) }).hostAddress
            else -> { reply(out, 8); return }
        }
        val port = inp.readUnsignedShort()
        if (cmd != 1) { reply(out, 7); return }
        val ch = session.getStreamForwarder(host, port) as ChannelDirectTCPIP
        try {
            val chIn = ch.inputStream
            val chOut = ch.outputStream
            try { ch.connect(15_000) } catch (e: Exception) { reply(out, 5); return }
            reply(out, 0)
            s.soTimeout = 0
            spawn("socks-up") { try { copy(inp, chOut) } finally { try { chOut.close() } catch (_: Exception) { } } }
            copy(chIn, out)
        } finally {
            ch.disconnect()
        }
    }

    private fun reply(out: OutputStream, code: Int) = out.write(byteArrayOf(5, code.toByte(), 0, 1, 0, 0, 0, 0, 0, 0))

    private fun copy(i: InputStream, o: OutputStream) {
        val b = ByteArray(32 * 1024)
        while (true) { val n = i.read(b); if (n < 0) return; o.write(b, 0, n); o.flush() }
    }

    private fun close(s: Socket) { try { s.close() } catch (_: Exception) { } }

    private fun spawn(name: String, block: () -> Unit) {
        Thread({ try { block() } catch (_: Exception) { } }, name).apply { isDaemon = true }.start()
    }
}
