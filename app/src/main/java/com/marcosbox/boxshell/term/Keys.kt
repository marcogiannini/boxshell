package com.marcosbox.boxshell.term

enum class Key { UP, DOWN, RIGHT, LEFT, HOME, END, PGUP, PGDN, INSERT, DELETE, TAB, ENTER, ESC, BACKSPACE,
    F1, F2, F3, F4, F5, F6, F7, F8, F9, F10, F11, F12 }

/** Traduce tasti e modificatori nelle sequenze attese da xterm. */
object Keys {
    fun encode(k: Key, ctrl: Boolean, alt: Boolean, shift: Boolean, appCursor: Boolean, backspaceIsDel: Boolean = true): ByteArray {
        val m = 1 + (if (shift) 1 else 0) + (if (alt) 2 else 0) + (if (ctrl) 4 else 0)
        fun letter(c: Char) = if (m > 1) "\u001b[1;$m$c" else if (appCursor) "\u001bO$c" else "\u001b[$c"
        fun fn(c: Char) = if (m > 1) "\u001b[1;$m$c" else "\u001bO$c"
        fun tilde(n: Int) = if (m > 1) "\u001b[$n;$m~" else "\u001b[$n~"
        val pre = if (alt) "\u001b" else ""
        val s = when (k) {
            Key.UP -> letter('A'); Key.DOWN -> letter('B'); Key.RIGHT -> letter('C'); Key.LEFT -> letter('D')
            Key.HOME -> letter('H'); Key.END -> letter('F')
            Key.PGUP -> tilde(5); Key.PGDN -> tilde(6); Key.INSERT -> tilde(2); Key.DELETE -> tilde(3)
            Key.TAB -> if (shift) "\u001b[Z" else "$pre\t"
            Key.ENTER -> "$pre\r"
            Key.ESC -> "$pre\u001b"
            Key.BACKSPACE -> pre + if (backspaceIsDel != ctrl) "\u007f" else "\b"
            Key.F1 -> fn('P'); Key.F2 -> fn('Q'); Key.F3 -> fn('R'); Key.F4 -> fn('S')
            Key.F5 -> tilde(15); Key.F6 -> tilde(17); Key.F7 -> tilde(18); Key.F8 -> tilde(19)
            Key.F9 -> tilde(20); Key.F10 -> tilde(21); Key.F11 -> tilde(23); Key.F12 -> tilde(24)
        }
        return s.toByteArray()
    }

    fun text(s: String, ctrl: Boolean, alt: Boolean): ByteArray {
        if (!ctrl && !alt) return s.replace('\n', '\r').toByteArray()
        val sb = StringBuilder()
        var i = 0
        while (i < s.length) {
            val cp = s.codePointAt(i)
            i += Character.charCount(cp)
            if (alt) sb.append('\u001b')
            sb.appendCodePoint(if (ctrl) control(cp) else if (cp == 10) 13 else cp)
        }
        return sb.toString().toByteArray()
    }

    private fun control(c: Int): Int = when (c) {
        in 'a'.code..'z'.code -> c - 96
        in '@'.code..'_'.code -> c - 64
        ' '.code, '2'.code -> 0
        '3'.code -> 27; '4'.code -> 28; '5'.code -> 29; '6'.code -> 30
        '7'.code, '/'.code, '-'.code -> 31
        '8'.code, '?'.code -> 127
        else -> c
    }

    fun paste(s: String, bracketed: Boolean): ByteArray {
        // Un ESC nel testo incollato potrebbe chiudere in anticipo l'incolla protetto.
        val clean = s.replace("\r\n", "\r").replace('\n', '\r').filter { it >= ' ' && it != '\u007f' && it !in '\u0080'..'\u009f' || it == '\r' || it == '\t' }
        return (if (bracketed) "\u001b[200~$clean\u001b[201~" else clean).toByteArray()
    }

    /** button: 0 sinistro, 3 rilascio, 64/65 rotella; col e row partono da 0. */
    fun mouse(button: Int, col: Int, row: Int, release: Boolean, sgr: Boolean): ByteArray? {
        if (sgr) return "\u001b[<$button;${col + 1};${row + 1}${if (release) 'm' else 'M'}".toByteArray()
        if (col > 222 || row > 222) return null
        val b = if (release) 3 else button
        return byteArrayOf(27, '['.code.toByte(), 'M'.code.toByte(), (b + 32).toByte(), (col + 33).toByte(), (row + 33).toByte())
    }
}
