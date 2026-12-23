package com.marcosbox.boxshell.ui

import android.graphics.Canvas
import android.graphics.Paint

/**
 * Cornici e blocchi disegnati a mano: con i caratteri di sistema resterebbero spazi
 * tra una riga e l'altra in programmi come tmux, htop o mc.
 */
object BoxDrawing {
    // Per ogni carattere da U+2500 a U+257F: su, destra, giù, sinistra. 0 niente, 1 sottile, 2 spesso, 3 doppio.
    private const val ARMS =
        "0101020210102020010102021010202001010202101020200110021001200220" +
        "0011001200210022110012002100220010011002200120021110121021101120" +
        "2120221012202220101110122011102120212012102220220111011202110212" +
        "0121012202210222110111021201120221012102220122021111111212111212" +
        "2111112121212112221111221221221212222122222122220101020210102020" +
        "0303303003100130033000130031003313003100330010033001300313103130" +
        "3330101330313033031301310333130331013303131331313333011000111001" +
        "1100000000000000000110000100001000022000020000200201102001022010"

    fun handles(cp: Int) = cp in 0x2500..0x2570 || cp in 0x2574..0x259F

    fun draw(c: Canvas, p: Paint, cp: Int, x: Float, y: Float, w: Float, h: Float) {
        if (cp < 0x2580) { lines(c, p, (cp - 0x2500) * 4, x, y, w, h); return }
        val r = x + w
        val b = y + h
        when (cp) {
            0x2580 -> c.drawRect(x, y, r, y + h / 2, p)
            in 0x2581..0x2588 -> c.drawRect(x, b - h * (cp - 0x2580) / 8, r, b, p)
            in 0x2589..0x258F -> c.drawRect(x, y, x + w * (0x2590 - cp) / 8, b, p)
            0x2590 -> c.drawRect(x + w / 2, y, r, b, p)
            in 0x2591..0x2593 -> { val a = p.alpha; p.alpha = a * (cp - 0x2590) / 4; c.drawRect(x, y, r, b, p); p.alpha = a }
            0x2594 -> c.drawRect(x, y, r, y + h / 8, p)
            0x2595 -> c.drawRect(r - w / 8, y, r, b, p)
            else -> {
                val q = QUADS[cp - 0x2596].code - 48
                if (q and 1 != 0) c.drawRect(x, y, x + w / 2, y + h / 2, p)
                if (q and 2 != 0) c.drawRect(x + w / 2, y, r, y + h / 2, p)
                if (q and 4 != 0) c.drawRect(x, y + h / 2, x + w / 2, b, p)
                if (q and 8 != 0) c.drawRect(x + w / 2, y + h / 2, r, b, p)
            }
        }
    }

    /** Bit: 1 alto-sinistra, 2 alto-destra, 4 basso-sinistra, 8 basso-destra. Da U+2596 a U+259F. */
    private const val QUADS = "481=97;26>"

    private fun lines(c: Canvas, p: Paint, i: Int, x: Float, y: Float, w: Float, h: Float) {
        val up = ARMS[i] - '0'; val right = ARMS[i + 1] - '0'; val down = ARMS[i + 2] - '0'; val left = ARMS[i + 3] - '0'
        val t = maxOf(1f, Math.round(w / 8f).toFloat())
        val cx = Math.round(x + w / 2).toFloat()
        val cy = Math.round(y + h / 2).toFloat()
        fun half(a: Int) = when (a) { 0 -> 0f; 1 -> t / 2; 2 -> t; else -> t * 1.5f }
        val vh = maxOf(half(up), half(down))   // mezzo spessore verticale all'incrocio
        val hh = maxOf(half(left), half(right))
        fun hline(a: Int, x1: Float, x2: Float) {
            if (a == 0) return
            if (a == 3) { c.drawRect(x1, cy - t * 1.5f, x2, cy - t * 0.5f, p); c.drawRect(x1, cy + t * 0.5f, x2, cy + t * 1.5f, p) }
            else c.drawRect(x1, cy - half(a), x2, cy + half(a), p)
        }
        fun vline(a: Int, y1: Float, y2: Float) {
            if (a == 0) return
            if (a == 3) { c.drawRect(cx - t * 1.5f, y1, cx - t * 0.5f, y2, p); c.drawRect(cx + t * 0.5f, y1, cx + t * 1.5f, y2, p) }
            else c.drawRect(cx - half(a), y1, cx + half(a), y2, p)
        }
        hline(left, x, cx + vh)
        hline(right, cx - vh, x + w)
        vline(up, y, cy + hh)
        vline(down, cy - hh, y + h)
    }
}
