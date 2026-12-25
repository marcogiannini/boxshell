package com.marcosbox.boxshell.mosh

import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.SocketTimeoutException
import java.util.ArrayDeque

/**
 * Client Mosh: tiene allineati via UDP i tasti battuti qui e lo schermo del server.
 * Non c'è un collegamento da perdere: se la rete cambia si continua a spedire, e il server risponde al nuovo indirizzo.
 */
class MoshClient(private val address: InetAddress, private val port: Int, key: String, private val sink: Sink) {
    interface Sink {
        /** Testo da passare al terminale. */
        fun output(b: ByteArray)
        /** false quando il server non si sente da un po', true quando torna. */
        fun contact(ok: Boolean)
        /** Il server ha chiuso la sessione. */
        fun ended()
    }

    private val crypto = MoshCrypto(key)
    private val lock = Object()

    // Tutto quello che segue si tocca solo con [lock].
    /** Tasti e ridimensionamenti non ancora confermati, già codificati. */
    private val events = ArrayList<ByteArray>()
    /** Quanti eventi confermati sono già stati tolti da [events]. */
    private var base = 0L
    private class Sent(val num: Long, val end: Long)
    /** Il primo è l'ultimo stato confermato dal server. */
    private val sent = ArrayDeque<Sent>().apply { add(Sent(0, 0)) }
    private var received = 0L
    private var ackBefore = Long.MAX_VALUE
    private var lastSend = 0L
    private var seqOut = 0L
    private var fragment = 0L
    private var running = false
    private var stopping = false

    @Volatile private var socket: DatagramSocket? = null
    @Volatile private var lastHeard = 0L
    private var socketBorn = 0L
    private var srtt = -1.0
    private var rttvar = 0.0
    private var theirStamp = -1
    private var theirStampAt = 0L
    private var silent = false

    private fun now() = System.nanoTime() / 1_000_000

    fun start(cols: Int, rows: Int) {
        synchronized(lock) { running = true; lastHeard = now(); openSocket(); push(resizeEvent(cols, rows)) }
        Thread(::sendLoop, "mosh-send").apply { isDaemon = true }.start()
    }

    fun write(b: ByteArray) {
        if (b.isEmpty()) return
        synchronized(lock) { push(ProtoWriter().bytes(1, ProtoWriter().bytes(2, ProtoWriter().bytes(4, b).done()).done()).done()) }
    }

    fun resize(cols: Int, rows: Int) = synchronized(lock) { push(resizeEvent(cols, rows)) }

    /** Saluta il server, che così chiude la sessione, e smette. */
    fun stop() = synchronized(lock) {
        if (!running || stopping) return@synchronized
        stopping = true
        lock.notifyAll()
    }

    private fun resizeEvent(c: Int, r: Int) = ProtoWriter().bytes(1, ProtoWriter().bytes(3, ProtoWriter().number(5, c.toLong()).number(6, r.toLong()).done()).done()).done()

    private fun push(e: ByteArray) { if (stopping) return; events.add(e); lock.notifyAll() }

    // --- invio ------------------------------------------------------------------

    private fun openSocket() {
        socket?.close()
        val s = DatagramSocket()
        socket = s
        socketBorn = now()
        Thread({ receiveLoop(s) }, "mosh-receive").apply { isDaemon = true }.start()
    }

    private fun timeout(): Long = if (srtt < 0) 1000 else (srtt + 4 * rttvar).toLong().coerceIn(50, 1000)

    private fun sendLoop() {
        while (true) {
            synchronized(lock) {
                if (!running) return
                if (stopping) return@synchronized
                val t = now()
                val fresh = sent.last.end < base + events.size
                val waiting = sent.size > 1 && sent.first.end < base + events.size
                val due = minOf(
                    if (fresh) lastSend + 15 else Long.MAX_VALUE,
                    if (waiting) lastSend + timeout() else Long.MAX_VALUE,
                    ackBefore, lastSend + HEARTBEAT)
                if (t < due) { lock.wait(minOf(due - t, 1000).coerceAtLeast(1)); return@synchronized }
                sendState(sent.last.num + 1)
            }
            if (synchronized(lock) { stopping }) { goodbye(); return }
            checkContact()
        }
    }

    /** Spedisce tutto quello che il server non ha ancora confermato: se un pacchetto si perde, il successivo lo sostituisce. */
    private fun sendState(num: Long) {
        val first = sent.first
        val o = java.io.ByteArrayOutputStream()
        for (i in (first.end - base).toInt() until events.size) o.write(events[i], 0, events[i].size)
        transmit(Instruction(first.num, num, received, first.num, o.toByteArray()))
        if (num != Instruction.SHUTDOWN) {
            sent.addLast(Sent(num, base + events.size))
            // Senza rete gli stati si accumulano: bastano il primo e gli ultimi.
            if (sent.size > 32) { val f = sent.pollFirst()!!; sent.pollFirst(); sent.addFirst(f) }
        }
    }

    private fun transmit(i: Instruction) {
        val t = now()
        lastSend = t
        ackBefore = Long.MAX_VALUE
        val z = i.encode()
        val id = fragment++
        var off = 0
        var n = 0
        do {
            val end = minOf(z.size, off + MTU)
            val last = end == z.size
            val plain = ByteArray(4 + 10 + end - off)
            var stamp = (t and 0xFFFF).toInt()
            if (stamp == 0xFFFF) stamp = 0
            put16(plain, 0, stamp)
            // Il tempo trascorso dall'ultimo pacchetto ricevuto non deve sembrare ritardo della rete.
            put16(plain, 2, if (theirStamp >= 0 && t - theirStampAt < 1000) (theirStamp + (t - theirStampAt).toInt()) and 0xFFFF else 0xFFFF)
            theirStamp = -1
            for (k in 0 until 8) plain[4 + k] = (id ushr (56 - 8 * k)).toByte()
            put16(plain, 12, n or if (last) 0x8000 else 0)
            System.arraycopy(z, off, plain, 14, end - off)
            val packet = crypto.seal(seqOut++, plain)
            try { socket?.send(DatagramPacket(packet, packet.size, address, port)) } catch (e: Exception) {
                // Rete assente o cambiata: si riprova con un indirizzo locale nuovo.
                if (t - socketBorn > 1000 && !stopping) try { openSocket() } catch (_: Exception) { }
            }
            off = end
            n++
        } while (off < z.size)
    }

    private fun put16(b: ByteArray, at: Int, v: Int) { b[at] = (v shr 8).toByte(); b[at + 1] = v.toByte() }

    private fun checkContact() {
        val quiet = now() - lastHeard
        // Dopo dieci secondi di silenzio si cambia porta: alcuni router dimenticano quella vecchia.
        synchronized(lock) { if (running && !stopping && quiet > 10_000 && now() - socketBorn > 10_000) try { openSocket() } catch (_: Exception) { } }
        if (!silent && quiet > SILENCE) { silent = true; sink.contact(false) } else if (silent && quiet < SILENCE) { silent = false; sink.contact(true) }
    }

    private fun goodbye() {
        for (i in 0 until 4) {
            synchronized(lock) { if (!running) return; sendState(Instruction.SHUTDOWN) }
            Thread.sleep(80)
        }
        finish()
    }

    private fun finish() = synchronized(lock) { running = false; socket?.close(); lock.notifyAll() }

    // --- ricezione ---------------------------------------------------------------

    private fun receiveLoop(s: DatagramSocket) {
        val buf = ByteArray(65536)
        val p = DatagramPacket(buf, buf.size)
        val parts = Reassembler()
        try { s.soTimeout = 30_000 } catch (e: Exception) { return }
        while (true) {
            if (s.isClosed || s !== socket) return
            try {
                p.length = buf.size
                s.receive(p)
            } catch (e: SocketTimeoutException) { continue } catch (e: Exception) {
                if (s.isClosed) return
                Thread.sleep(200); continue
            }
            val (seq, plain) = crypto.open(buf, p.length) ?: continue
            if (seq >= 0 || plain.size < 4) continue // solo pacchetti del server
            val z: ByteArray?
            synchronized(lock) {
                lastHeard = now()
                theirStamp = (plain[0].toInt() and 255 shl 8) or (plain[1].toInt() and 255)
                theirStampAt = lastHeard
                val reply = (plain[2].toInt() and 255 shl 8) or (plain[3].toInt() and 255)
                if (reply != 0xFFFF) roundTrip(((lastHeard and 0xFFFF).toInt() - reply) and 0xFFFF)
                z = parts.add(plain, 4)
            }
            if (z == null) continue
            val i = try { Instruction.decode(z) } catch (e: Exception) { continue }
            if (handle(i)) return
        }
    }

    private fun roundTrip(ms: Int) {
        if (ms > 5000) return
        if (srtt < 0) { srtt = ms.toDouble(); rttvar = ms / 2.0 } else { rttvar = 0.75 * rttvar + 0.25 * Math.abs(srtt - ms); srtt = 0.875 * srtt + 0.125 * ms }
    }

    /** true se il server ha chiuso. */
    private fun handle(i: Instruction): Boolean {
        synchronized(lock) {
            // Conferme: gli eventi arrivati al server non servono più.
            if (sent.any { it.num == i.ack }) {
                while (sent.first.num != i.ack) sent.pollFirst()
                val done = (sent.first.end - base).toInt()
                if (done > 0) { events.subList(0, done).clear(); base += done }
            }
            if (i.new == Instruction.SHUTDOWN && !stopping) {
                received = Instruction.SHUTDOWN
                stopping = true
                for (k in 0 until 3) transmit(Instruction(sent.first.num, sent.last.num + 1 + k, received, sent.first.num, ByteArray(0)))
            } else {
                ackBefore = minOf(ackBefore, now() + 60)
                lock.notifyAll()
                // Una differenza rispetto a uno stato che non è il nostro non si può applicare:
                // il server la rifarà a partire dall'ultimo che gli abbiamo confermato.
                if (i.new == received || i.old != received) return false
                received = i.new
            }
        }
        try { readProto(i.diff, { _, _ -> }, { f, b -> if (f == 1) readProto(b, { _, _ -> }, { g, c ->
            if (g == 2) readProto(c, { _, _ -> }, { h, text -> if (h == 4) sink.output(text) }) }) }) } catch (e: IllegalArgumentException) { }
        if (i.new != Instruction.SHUTDOWN) return false
        finish()
        sink.ended()
        return true
    }

    private companion object {
        const val MTU = 1000
        const val HEARTBEAT = 3000L
        const val SILENCE = 7000L
    }
}
