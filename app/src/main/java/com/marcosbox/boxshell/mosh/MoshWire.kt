package com.marcosbox.boxshell.mosh

import org.bouncycastle.crypto.engines.AESEngine
import org.bouncycastle.crypto.modes.OCBBlockCipher
import org.bouncycastle.crypto.params.AEADParameters
import org.bouncycastle.crypto.params.KeyParameter
import java.io.ByteArrayOutputStream
import java.util.zip.Deflater
import java.util.zip.Inflater

/** Pacchetti cifrati di Mosh: AES-128 in modo OCB, con il numero di sequenza come nonce. */
internal class MoshCrypto(key: String) {
    private val key = KeyParameter(java.util.Base64.getDecoder().decode("$key=="))

    private fun run(encrypt: Boolean, seq: Long, data: ByteArray, off: Int, len: Int): ByteArray {
        val nonce = ByteArray(12)
        for (i in 0 until 8) nonce[4 + i] = (seq ushr (56 - 8 * i)).toByte()
        val c = OCBBlockCipher(AESEngine.newInstance(), AESEngine.newInstance())
        c.init(encrypt, AEADParameters(key, 128, nonce))
        val out = ByteArray(c.getOutputSize(len))
        val n = c.processBytes(data, off, len, out, 0)
        return out.copyOf(n + c.doFinal(out, n))
    }

    /** [seq] ha il bit più alto acceso nei pacchetti che arrivano dal server. */
    fun seal(seq: Long, plain: ByteArray): ByteArray {
        val body = run(true, seq, plain, 0, plain.size)
        return ByteArray(8) { (seq ushr (56 - 8 * it)).toByte() } + body
    }

    /** Sequenza e testo in chiaro; null se il pacchetto è stato alterato o non è per questa sessione. */
    fun open(packet: ByteArray, len: Int): Pair<Long, ByteArray>? {
        if (len < 8 + 16) return null
        val seq = readLong(packet, 0)
        return try { seq to run(false, seq, packet, 8, len - 8) } catch (e: Exception) { null }
    }
}

internal fun readLong(b: ByteArray, at: Int): Long { var v = 0L; for (i in 0 until 8) v = v shl 8 or (b[at + i].toLong() and 255); return v }

/** Il minimo di Protocol Buffers che serve a Mosh. */
internal class ProtoWriter {
    private val o = ByteArrayOutputStream()
    private fun varint(x: Long) { var v = x; while (v and 0x7FL.inv() != 0L) { o.write((v.toInt() and 0x7F) or 0x80); v = v ushr 7 }; o.write(v.toInt()) }
    fun number(field: Int, v: Long): ProtoWriter { varint(field.toLong() shl 3); varint(v); return this }
    fun bytes(field: Int, b: ByteArray): ProtoWriter { varint(field.toLong() shl 3 or 2); varint(b.size.toLong()); o.write(b, 0, b.size); return this }
    fun done(): ByteArray = o.toByteArray()
}

/** Chiama [number] o [bytes] per ogni campo del messaggio. */
internal fun readProto(b: ByteArray, number: (Int, Long) -> Unit, bytes: (Int, ByteArray) -> Unit) {
    var p = 0
    fun varint(): Long { var v = 0L; var s = 0; while (true) { require(p < b.size && s < 70); val x = b[p++].toLong(); v = v or ((x and 0x7F) shl s); if (x >= 0) return v; s += 7 } }
    while (p < b.size) {
        val tag = varint().toInt()
        when (tag and 7) {
            0 -> number(tag ushr 3, varint())
            1 -> p += 8
            2 -> { val n = varint().toInt(); require(n >= 0 && n <= b.size - p); bytes(tag ushr 3, b.copyOfRange(p, p + n)); p += n }
            5 -> p += 4
            else -> throw IllegalArgumentException("protobuf")
        }
    }
}

/** Un passaggio di stato: «se hai lo stato [old], applicando [diff] ottieni lo stato [new]». */
internal class Instruction(val old: Long, val new: Long, val ack: Long, val throwaway: Long, val diff: ByteArray) {
    fun encode(): ByteArray {
        val w = ProtoWriter().number(1, VERSION).number(2, old).number(3, new).number(4, ack).number(5, throwaway)
        if (diff.isNotEmpty()) w.bytes(6, diff)
        val d = Deflater()
        d.setInput(w.done()); d.finish()
        val o = ByteArrayOutputStream(); val buf = ByteArray(2048)
        while (!d.finished()) o.write(buf, 0, d.deflate(buf))
        d.end()
        return o.toByteArray()
    }

    companion object {
        private const val VERSION = 2L
        /** Numero di stato che annuncia la chiusura. */
        const val SHUTDOWN = -1L

        fun decode(z: ByteArray): Instruction {
            val i = Inflater()
            val o = ByteArrayOutputStream(); val buf = ByteArray(8192)
            try {
                i.setInput(z)
                while (!i.finished()) { val n = i.inflate(buf); if (n == 0 && (i.needsInput() || i.needsDictionary())) break; o.write(buf, 0, n); require(o.size() < 16 shl 20) }
            } finally { i.end() }
            var old = 0L; var new = 0L; var ack = 0L; var thr = 0L; var diff = ByteArray(0); var ver = VERSION
            readProto(o.toByteArray(), { f, v -> when (f) { 1 -> ver = v; 2 -> old = v; 3 -> new = v; 4 -> ack = v; 5 -> thr = v } }, { f, b -> if (f == 6) diff = b })
            require(ver == VERSION) { "mosh version" }
            return Instruction(old, new, ack, thr, diff)
        }
    }
}

/** Ricompone le istruzioni divise in più pacchetti. */
internal class Reassembler {
    private var id = -1L
    private val parts = HashMap<Int, ByteArray>()
    private var total = -1

    fun add(b: ByteArray, off: Int): ByteArray? {
        if (b.size - off < 10) return null
        val fid = readLong(b, off)
        val n = (b[off + 8].toInt() and 255 shl 8) or (b[off + 9].toInt() and 255)
        if (fid != id) { id = fid; parts.clear(); total = -1 }
        val k = n and 0x7FFF
        parts[k] = b.copyOfRange(off + 10, b.size)
        if (n and 0x8000 != 0) total = k + 1
        if (total < 0 || parts.size < total) return null
        val o = ByteArrayOutputStream()
        for (i in 0 until total) { val p = parts[i] ?: return null; o.write(p, 0, p.size) }
        parts.clear(); total = -1
        return o.toByteArray()
    }
}
