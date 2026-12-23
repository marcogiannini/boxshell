package com.marcosbox.boxshell.term

/**
 * Attributi di una cella impacchettati in un Long: niente oggetti da allocare per ogni carattere.
 * bit 0-24 primo piano, 25-49 sfondo, da 50 in su gli attributi.
 * Un colore vale 0-255 (tavolozza), 256 (predefinito) oppure RGB con il bit 24 acceso.
 */
object Style {
    const val DEFAULT_COLOR = 256
    const val RGB = 1 shl 24
    private const val MASK = 0x1FFFFFFL

    const val BOLD = 1L shl 50
    const val DIM = 1L shl 51
    const val ITALIC = 1L shl 52
    const val UNDERLINE = 1L shl 53
    const val BLINK = 1L shl 54
    const val INVERSE = 1L shl 55
    const val HIDDEN = 1L shl 56
    const val STRIKE = 1L shl 57
    /** Prima metà di un carattere largo due celle. */
    const val WIDE = 1L shl 58
    /** Seconda metà di un carattere largo due celle. */
    const val TAIL = 1L shl 59

    const val DEFAULT: Long = DEFAULT_COLOR.toLong() or (DEFAULT_COLOR.toLong() shl 25)

    fun fg(s: Long): Int = (s and MASK).toInt()
    fun bg(s: Long): Int = ((s ushr 25) and MASK).toInt()
    fun withFg(s: Long, c: Int): Long = (s and MASK.inv()) or c.toLong()
    fun withBg(s: Long, c: Int): Long = (s and (MASK shl 25).inv()) or (c.toLong() shl 25)
    /** Le celle cancellate ereditano solo il colore di sfondo. */
    fun erase(s: Long): Long = withBg(DEFAULT, bg(s))
}

/** Una riga: matrici primitive riutilizzate quando la riga esce dalla cronologia. */
class Line(cols: Int) {
    var cp = IntArray(cols)
    var st = LongArray(cols)
    /** La riga prosegue in quella successiva per un a capo automatico. */
    var wrapped = false
    var marks: HashMap<Int, String>? = null

    init { java.util.Arrays.fill(st, Style.DEFAULT) }

    fun clear(from: Int, to: Int, style: Long) {
        if (from >= to) return
        java.util.Arrays.fill(cp, from, to, 0)
        java.util.Arrays.fill(st, from, to, style)
        val m = marks ?: return
        val it = m.keys.iterator()
        while (it.hasNext()) if (it.next() in from until to) it.remove()
        if (m.isEmpty()) marks = null
    }

    fun reset(style: Long) {
        java.util.Arrays.fill(cp, 0)
        java.util.Arrays.fill(st, style)
        marks = null
        wrapped = false
    }

    fun resize(cols: Int) {
        val old = cp.size
        if (old == cols) return
        cp = cp.copyOf(cols)
        st = st.copyOf(cols)
        if (cols > old) java.util.Arrays.fill(st, old, cols, Style.DEFAULT)
        else {
            if (cols > 0 && st[cols - 1] and Style.WIDE != 0L) { cp[cols - 1] = 0; st[cols - 1] = Style.DEFAULT }
            marks?.keys?.removeAll { it >= cols }
        }
    }

    fun used(): Int {
        var n = cp.size
        while (n > 0 && cp[n - 1] == 0) n--
        return n
    }

    /** Lunghezza contando anche le celle vuote ma colorate. */
    fun usedStyled(): Int {
        var n = cp.size
        while (n > 0 && cp[n - 1] == 0 && st[n - 1] == Style.DEFAULT) n--
        return n
    }

    fun appendTo(sb: StringBuilder, from: Int, to: Int) {
        val end = minOf(to, used())
        for (i in from until end) {
            if (st[i] and Style.TAIL != 0L) continue
            sb.appendCodePoint(if (cp[i] == 0) 32 else cp[i])
            marks?.get(i)?.let { sb.append(it) }
        }
    }
}
