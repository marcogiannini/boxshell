package com.marcosbox.boxshell.term

/** Istantanea della parte visibile: la vista la disegna senza tenere bloccato il terminale. */
class Frame {
    var cols = 0
    var rows = 0
    var cp = IntArray(0)
    var st = LongArray(0)
    var marks = arrayOfNulls<HashMap<Int, String>>(0)
    var cursorRow = -1
    var cursorCol = 0
    var cursorShape = 0
    var reverse = false
    /** Numero assoluto della prima riga mostrata. */
    var topLine = 0L
    var scrollMax = 0
    var scroll = 0
}

/**
 * Emulatore compatibile xterm-256color.
 * I byte arrivano dal thread di rete con [feed]; la vista legge con [snapshot].
 */
class Terminal(cols: Int, rows: Int, private val maxScrollback: Int = 10_000) {

    interface Listener {
        fun reply(data: ByteArray)
        fun bell() {}
        fun title(text: String) {}
    }

    var listener: Listener? = null
    var cols = cols; private set
    var rows = rows; private set

    /** Cambia a ogni modifica dello schermo. */
    @Volatile var generation = 0; private set

    // --- schermi ---------------------------------------------------------
    private var main = Array(rows) { Line(cols) }
    private var alt = Array(rows) { Line(cols) }
    private var scr = main
    private val history = arrayOfNulls<Line>(maxOf(1, maxScrollback))
    private var histStart = 0
    private var histCount = 0
    private var evicted = 0L
    /** Righe uscite dall'alto dopo l'ultima pulizia: quelle che possono rientrare se lo schermo si allunga. */
    private var sinceClear = 0

    // --- stato del cursore ------------------------------------------------
    private var cx = 0
    private var cy = 0
    private var wrapNext = false
    private var pen = Style.DEFAULT
    private var top = 0
    private var bottom = rows - 1
    private var tabs = BooleanArray(cols) { it % 8 == 0 }
    private var g0Graphics = false
    private var g1Graphics = false
    private var shiftOut = false
    private val graphics get() = if (shiftOut) g1Graphics else g0Graphics
    private var lastCp = 0

    private class Saved(var x: Int = 0, var y: Int = 0, var pen: Long = Style.DEFAULT, var origin: Boolean = false,
                        var g0: Boolean = false, var g1: Boolean = false, var so: Boolean = false, var wrap: Boolean = false)
    private val savedMain = Saved()
    private val savedAlt = Saved()
    private val saved get() = if (scr === main) savedMain else savedAlt

    // --- modi -------------------------------------------------------------
    private var insert = false
    private var newline = false
    private var origin = false
    private var autowrap = true
    private var reverse = false
    private var cursorVisible = true
    private var cursorShape = 0
    @Volatile var appCursor = false; private set
    @Volatile var appKeypad = false; private set
    @Volatile var bracketedPaste = false; private set
    @Volatile var focusEvents = false; private set
    /** 0 nessuno, 1000 clic, 1002 trascinamento, 1003 ogni movimento. */
    @Volatile var mouseMode = 0; private set
    @Volatile var mouseSgr = false; private set
    /** Aggiornamento sincronizzato (modo 2026): finché è attivo la vista non ridisegna. */
    @Volatile var syncUpdate = false; private set
    val altScreen: Boolean get() = scr === alt

    var defaultFg = 0xE6E6E6
    var defaultBg = 0x101010

    // --- analizzatore -----------------------------------------------------
    private var state = GROUND
    private var utfLeft = 0
    private var utfCp = 0
    private var utfMin = 0
    private val par = IntArray(32)
    private val sub = BooleanArray(32)
    private var nPar = 0
    private var parSet = false
    private var prefix = 0
    private var inter = 0
    private val osc = java.io.ByteArrayOutputStream()

    @Synchronized
    fun feed(b: ByteArray, off: Int, len: Int) {
        var i = off
        val end = off + len
        while (i < end) {
            val c = b[i].toInt()
            if (state == GROUND && utfLeft == 0 && c in 0x20..0x7E && !insert && !graphics) {
                var j = i + 1
                while (j < end && b[j] >= 0x20 && b[j].toInt() != 0x7F) j++
                printAscii(b, i, j)
                i = j
                continue
            }
            step(c and 0xFF)
            i++
        }
        generation++
    }

    fun feed(s: String) { val b = s.toByteArray(); feed(b, 0, b.size) }

    /** Percorso veloce: una sequenza di ASCII stampabili viene copiata a blocchi nella riga. */
    private fun printAscii(b: ByteArray, from: Int, to: Int) {
        var i = from
        while (i < to) {
            if (wrapNext) wrapLine()
            val line = scr[cy]
            val room = cols - cx
            val n = minOf(room, to - i)
            splitWide(line, cx, cx + n)
            if (line.marks != null) line.clear(cx, cx + n, pen)
            val cp = line.cp
            var x = cx
            for (k in i until i + n) cp[x++] = b[k].toInt()
            java.util.Arrays.fill(line.st, cx, cx + n, pen)
            i += n
            lastCp = b[i - 1].toInt()
            cx += n
            if (cx >= cols) {
                cx = cols - 1
                if (autowrap) wrapNext = true
                else if (i < to) { cp[cx] = b[to - 1].toInt(); lastCp = cp[cx]; return }
            }
        }
    }

    private fun wrapLine() {
        scr[cy].wrapped = true
        cx = 0
        wrapNext = false
        index()
    }

    /** Se si sovrascrive metà di un carattere largo, l'altra metà va svuotata. */
    private fun splitWide(line: Line, from: Int, to: Int) {
        if (from in 1 until cols && line.st[from] and Style.TAIL != 0L) {
            line.cp[from - 1] = 0; line.st[from - 1] = line.st[from - 1] and Style.WIDE.inv()
        }
        if (to < cols && line.st[to] and Style.TAIL != 0L) {
            line.cp[to] = 0; line.st[to] = line.st[to] and Style.TAIL.inv()
        }
    }

    private fun print(c: Int) {
        val cp = if (graphics && c in 0x5F..0x7E) DEC[c - 0x5F].code else c
        val w = CharWidth.of(cp)
        if (w == 0) { combine(cp); return }
        if (wrapNext) wrapLine()
        if (w == 2 && cx == cols - 1) {
            if (cols < 2) return
            if (autowrap) wrapLine() else cx = cols - 2
        }
        val line = scr[cy]
        if (insert) insertCells(line, w)
        splitWide(line, cx, cx + w)
        if (line.marks != null) line.clear(cx, cx + w, pen)
        line.cp[cx] = cp
        if (w == 2) {
            line.st[cx] = pen or Style.WIDE
            line.cp[cx + 1] = 0
            line.st[cx + 1] = pen or Style.TAIL
        } else line.st[cx] = pen
        lastCp = cp
        cx += w
        if (cx >= cols) { cx = cols - 1; if (autowrap) wrapNext = true }
    }

    private fun combine(cp: Int) {
        var x = if (wrapNext) cx else cx - 1
        if (x < 0) return
        val line = scr[cy]
        if (line.st[x] and Style.TAIL != 0L && x > 0) x--
        if (line.cp[x] == 0) return
        val m = line.marks ?: HashMap<Int, String>().also { line.marks = it }
        val old = m[x] ?: ""
        if (old.length < 16) m[x] = old + String(Character.toChars(cp))
    }

    private fun insertCells(line: Line, n0: Int) {
        val n = minOf(n0, cols - cx)
        splitWide(line, cx, cx)
        System.arraycopy(line.cp, cx, line.cp, cx + n, cols - cx - n)
        System.arraycopy(line.st, cx, line.st, cx + n, cols - cx - n)
        shiftMarks(line, cx, n)
        val e = Style.erase(pen)
        java.util.Arrays.fill(line.cp, cx, cx + n, 0)
        java.util.Arrays.fill(line.st, cx, cx + n, e)
        if (line.st[cols - 1] and Style.WIDE != 0L) { line.cp[cols - 1] = 0; line.st[cols - 1] = e }
    }

    private fun deleteCells(line: Line, n0: Int) {
        val n = minOf(n0, cols - cx)
        splitWide(line, cx, cx + n)
        System.arraycopy(line.cp, cx + n, line.cp, cx, cols - cx - n)
        System.arraycopy(line.st, cx + n, line.st, cx, cols - cx - n)
        shiftMarks(line, cx, -n)
        val e = Style.erase(pen)
        java.util.Arrays.fill(line.cp, cols - n, cols, 0)
        java.util.Arrays.fill(line.st, cols - n, cols, e)
    }

    private fun shiftMarks(line: Line, from: Int, n: Int) {
        val m = line.marks ?: return
        val r = HashMap<Int, String>()
        for ((k, v) in m) {
            if (k < from) r[k] = v
            else if (n < 0 && k < from - n) continue
            else if (k + n < cols) r[k + n] = v
        }
        line.marks = if (r.isEmpty()) null else r
    }

    // --- scorrimento --------------------------------------------------------

    private fun index() {
        if (cy == bottom) scrollUp(top, 1)
        else if (cy < rows - 1) cy++
    }

    private fun reverseIndex() {
        if (cy == top) scrollDown(top, 1)
        else if (cy > 0) cy--
    }

    private fun scrollUp(from: Int, n0: Int) {
        val n = minOf(n0, bottom - from + 1)
        val e = Style.erase(pen)
        val keep = scr === main && from == 0 && maxScrollback > 0
        repeat(n) {
            var line = scr[from]
            if (keep) line = pushHistory(line)
            System.arraycopy(scr, from + 1, scr, from, bottom - from)
            line.reset(e)
            scr[bottom] = line
        }
    }

    private fun scrollDown(from: Int, n0: Int) {
        val n = minOf(n0, bottom - from + 1)
        val e = Style.erase(pen)
        repeat(n) {
            val line = scr[bottom]
            System.arraycopy(scr, from, scr, from + 1, bottom - from)
            line.reset(e)
            scr[from] = line
        }
    }

    /** Mette una riga in cronologia e restituisce una riga da riusare. */
    private fun pushHistory(line: Line): Line {
        sinceClear++
        val pos = (histStart + histCount) % history.size
        if (histCount < history.size) {
            history[pos] = line
            histCount++
            return Line(cols)
        }
        val old = history[histStart]!!
        history[histStart] = line
        histStart = (histStart + 1) % history.size
        evicted++
        if (old.cp.size != cols) old.resize(cols)
        return old
    }

    private fun popHistory(): Line {
        histCount--
        val pos = (histStart + histCount) % history.size
        val l = history[pos]!!
        history[pos] = null
        if (sinceClear > 0) sinceClear--
        return l
    }

    private fun hist(i: Int): Line = history[(histStart + i) % history.size]!!

    @Synchronized
    fun clearHistory() {
        java.util.Arrays.fill(history, null)
        evicted += histCount
        histStart = 0; histCount = 0; sinceClear = 0
        generation++
    }

    // --- macchina a stati -----------------------------------------------------

    private fun step(c: Int) {
        when (state) {
            GROUND -> ground(c)
            ESC -> esc(c)
            ESC_INTER -> {
                if (c < 0x20) { control(c); return }
                if (c in 0x20..0x2F) return
                when (inter) {
                    '('.code -> g0Graphics = c == '0'.code
                    ')'.code -> g1Graphics = c == '0'.code
                    '#'.code -> if (c == '8'.code) alignTest()
                }
                state = GROUND
            }
            CSI, CSI_IGNORE -> csiByte(c)
            OSC -> when (c) {
                0x07 -> { endOsc(); state = GROUND }
                0x1B -> state = OSC_ESC
                0x18, 0x1A -> state = GROUND
                else -> if (osc.size() < 4096) osc.write(c)
            }
            OSC_ESC -> {
                endOsc()
                if (c == '\\'.code) state = GROUND else { state = ESC; esc(c) }
            }
            STR -> when (c) {
                0x1B -> state = STR_ESC
                0x18, 0x1A -> state = GROUND
            }
            STR_ESC -> if (c == '\\'.code) state = GROUND else { state = ESC; esc(c) }
        }
    }

    private fun ground(c: Int) {
        if (utfLeft > 0) {
            if (c and 0xC0 == 0x80) {
                utfCp = (utfCp shl 6) or (c and 0x3F)
                if (--utfLeft == 0) {
                    val ok = utfCp >= utfMin && utfCp <= 0x10FFFF && utfCp !in 0xD800..0xDFFF
                    if (!ok) print(0xFFFD) else if (utfCp >= 0xA0) print(utfCp)
                }
                return
            }
            utfLeft = 0
            print(0xFFFD)
        }
        when {
            c < 0x20 -> control(c)
            c < 0x7F -> print(c)
            c == 0x7F -> {}
            c in 0xC2..0xDF -> { utfLeft = 1; utfCp = c and 0x1F; utfMin = 0x80 }
            c in 0xE0..0xEF -> { utfLeft = 2; utfCp = c and 0x0F; utfMin = 0x800 }
            c in 0xF0..0xF4 -> { utfLeft = 3; utfCp = c and 0x07; utfMin = 0x10000 }
            else -> print(0xFFFD)
        }
    }

    private fun control(c: Int) {
        when (c) {
            0x07 -> listener?.bell()
            0x08 -> { if (cx > 0) cx--; wrapNext = false }
            0x09 -> tab(1)
            0x0A, 0x0B, 0x0C -> { index(); if (newline) cx = 0; wrapNext = false }
            0x0D -> { cx = 0; wrapNext = false }
            0x0E -> shiftOut = true
            0x0F -> shiftOut = false
            0x18, 0x1A -> state = GROUND
            0x1B -> { state = ESC; inter = 0 }
        }
    }

    private fun esc(c: Int) {
        if (c < 0x20) { control(c); return }
        state = GROUND
        when (c.toChar()) {
            '[' -> { state = CSI; nPar = 0; parSet = false; prefix = 0; inter = 0; par[0] = 0; sub[0] = false }
            ']' -> { state = OSC; osc.reset() }
            'P', 'X', '^', '_' -> state = STR
            in ' '..'/' -> { inter = c; state = ESC_INTER }
            '7' -> saveCursor()
            '8' -> restoreCursor()
            'D' -> { index(); wrapNext = false }
            'E' -> { index(); cx = 0; wrapNext = false }
            'M' -> { reverseIndex(); wrapNext = false }
            'H' -> tabs[cx] = true
            'c' -> fullReset()
            '=' -> appKeypad = true
            '>' -> appKeypad = false
            'Z' -> send("\u001b[?62;22c")
        }
    }

    private fun csiByte(c: Int) {
        when {
            c < 0x20 -> control(c)
            c in 0x30..0x39 -> {
                if (inter != 0) { state = CSI_IGNORE; return }
                if (par[nPar] < 100000) par[nPar] = par[nPar] * 10 + (c - 0x30)
                parSet = true
            }
            c == 0x3A || c == 0x3B -> {
                if (nPar < par.size - 1) { nPar++; par[nPar] = 0; sub[nPar] = c == 0x3A } else state = CSI_IGNORE
                parSet = true
            }
            c in 0x3C..0x3F -> if (!parSet && prefix == 0) prefix = c else state = CSI_IGNORE
            c in 0x20..0x2F -> if (inter == 0) inter = c else state = CSI_IGNORE
            c in 0x40..0x7E -> {
                val run = state == CSI
                state = GROUND
                if (run) { if (parSet) nPar++; csi(c.toChar()) }
            }
        }
    }

    private fun p(i: Int, def: Int): Int = if (i < nPar && par[i] != 0) par[i] else def

    private fun csi(f: Char) {
        if (inter != 0) {
            when {
                inter == ' '.code && f == 'q' -> cursorShape = p(0, 1)
                inter == '!'.code && f == 'p' -> softReset()
                inter == '$'.code && f == 'p' && prefix == '?'.code -> send("\u001b[?${p(0, 0)};${modeState(p(0, 0))}\$y")
            }
            return
        }
        if (prefix != 0) {
            when {
                prefix == '?'.code && f == 'h' -> for (i in 0 until nPar) mode(par[i], true)
                prefix == '?'.code && f == 'l' -> for (i in 0 until nPar) mode(par[i], false)
                prefix == '?'.code && f == 'J' -> eraseDisplay(p(0, 0))
                prefix == '?'.code && f == 'K' -> eraseLine(p(0, 0))
                prefix == '?'.code && f == 'n' && p(0, 0) == 6 -> send("\u001b[?${reportRow()};${cx + 1}R")
                prefix == '>'.code && f == 'c' -> send("\u001b[>41;354;0c")
                prefix == '>'.code && f == 'q' -> send("\u001bP>|BoxShell\u001b\\")
            }
            return
        }
        when (f) {
            '@' -> { insertCells(scr[cy], p(0, 1)); wrapNext = false }
            'A' -> { cy = maxOf(if (cy >= top) top else 0, cy - p(0, 1)); wrapNext = false }
            'B', 'e' -> { cy = minOf(if (cy <= bottom) bottom else rows - 1, cy + p(0, 1)); wrapNext = false }
            'C', 'a' -> { cx = minOf(cols - 1, cx + p(0, 1)); wrapNext = false }
            'D' -> { cx = maxOf(0, cx - p(0, 1)); wrapNext = false }
            'E' -> { cy = minOf(if (cy <= bottom) bottom else rows - 1, cy + p(0, 1)); cx = 0; wrapNext = false }
            'F' -> { cy = maxOf(if (cy >= top) top else 0, cy - p(0, 1)); cx = 0; wrapNext = false }
            'G', '`' -> { cx = p(0, 1).coerceIn(1, cols) - 1; wrapNext = false }
            'H', 'f' -> moveTo(p(0, 1) - 1, p(1, 1) - 1)
            'd' -> moveTo(p(0, 1) - 1, cx)
            'I' -> tab(p(0, 1))
            'Z' -> { repeat(minOf(p(0, 1), cols)) { do { if (cx > 0) cx-- } while (cx > 0 && !tabs[cx]) }; wrapNext = false }
            'J' -> eraseDisplay(p(0, 0))
            'K' -> eraseLine(p(0, 0))
            'L' -> if (cy in top..bottom) { scrollDown(cy, p(0, 1)); cx = 0; wrapNext = false }
            'M' -> if (cy in top..bottom) { deleteLines(p(0, 1)); cx = 0; wrapNext = false }
            'P' -> { deleteCells(scr[cy], p(0, 1)); wrapNext = false }
            'S' -> scrollUp(top, p(0, 1))
            'T' -> if (nPar <= 1) scrollDown(top, p(0, 1))
            'X' -> { val e = minOf(cols, cx + p(0, 1)); splitWide(scr[cy], cx, e); scr[cy].clear(cx, e, Style.erase(pen)); wrapNext = false }
            'b' -> if (lastCp != 0) repeat(minOf(p(0, 1), cols * rows)) { print(lastCp) }
            'c' -> if (p(0, 0) == 0) send("\u001b[?62;22c")
            'g' -> when (p(0, 0)) { 0 -> tabs[cx] = false; 3 -> java.util.Arrays.fill(tabs, false) }
            'h' -> for (i in 0 until nPar) ansiMode(par[i], true)
            'l' -> for (i in 0 until nPar) ansiMode(par[i], false)
            'm' -> sgr()
            'n' -> when (p(0, 0)) { 5 -> send("\u001b[0n"); 6 -> send("\u001b[${reportRow()};${cx + 1}R") }
            'r' -> {
                val t = p(0, 1); val b = minOf(p(1, rows), rows)
                if (t < b) { top = t - 1; bottom = b - 1; moveTo(0, 0) }
            }
            's' -> saveCursor()
            'u' -> restoreCursor()
            't' -> if (p(0, 0) == 18) send("\u001b[8;$rows;${cols}t")
        }
    }

    private fun deleteLines(n0: Int) {
        val n = minOf(n0, bottom - cy + 1)
        val e = Style.erase(pen)
        repeat(n) {
            val l = scr[cy]
            System.arraycopy(scr, cy + 1, scr, cy, bottom - cy)
            l.reset(e)
            scr[bottom] = l
        }
    }

    private fun reportRow() = if (origin) cy - top + 1 else cy + 1

    private fun moveTo(r: Int, c: Int) {
        cy = if (origin) (top + r).coerceIn(top, bottom) else r.coerceIn(0, rows - 1)
        cx = c.coerceIn(0, cols - 1)
        wrapNext = false
    }

    private fun tab(n: Int) {
        repeat(minOf(n, cols)) { do { if (cx < cols - 1) cx++ } while (cx < cols - 1 && !tabs[cx]) }
        wrapNext = false
    }

    private fun eraseDisplay(m: Int) {
        val e = Style.erase(pen)
        when (m) {
            0 -> {
                if (cx == 0 && cy == 0) sinceClear = 0
                eraseLine(0)
                for (y in cy + 1 until rows) scr[y].reset(e)
            }
            1 -> { for (y in 0 until cy) scr[y].reset(e); eraseLine(1) }
            2 -> { for (l in scr) l.reset(e); sinceClear = 0 }
            3 -> clearHistory()
        }
        wrapNext = false
    }

    private fun eraseLine(m: Int) {
        val l = scr[cy]
        val e = Style.erase(pen)
        when (m) {
            0 -> { splitWide(l, cx, cols); l.clear(cx, cols, e); l.wrapped = false }
            1 -> { splitWide(l, 0, cx + 1); l.clear(0, cx + 1, e) }
            2 -> l.reset(e)
        }
        wrapNext = false
    }

    private fun ansiMode(m: Int, on: Boolean) { when (m) { 4 -> insert = on; 20 -> newline = on } }

    private fun mode(m: Int, on: Boolean) {
        when (m) {
            1 -> appCursor = on
            5 -> reverse = on
            6 -> { origin = on; moveTo(0, 0) }
            7 -> { autowrap = on; if (!on) wrapNext = false }
            25 -> cursorVisible = on
            47, 1047 -> switchScreen(on, clear = m == 1047 && !on)
            66 -> appKeypad = on
            1000, 1002, 1003 -> mouseMode = if (on) m else 0
            1004 -> focusEvents = on
            1006 -> mouseSgr = on
            1048 -> if (on) saveCursor() else restoreCursor()
            1049 -> if (on) {
                if (scr === main) saveCursor()
                switchScreen(true, clear = false)
                val e = Style.erase(pen)
                for (l in alt) l.reset(e)
            } else { switchScreen(false, clear = false); restoreCursor() }
            2004 -> bracketedPaste = on
            2026 -> syncUpdate = on
        }
    }

    private fun modeState(m: Int): Int {
        val v = when (m) {
            1 -> appCursor; 5 -> reverse; 6 -> origin; 7 -> autowrap; 25 -> cursorVisible
            1000, 1002, 1003 -> mouseMode == m; 1004 -> focusEvents; 1006 -> mouseSgr
            47, 1047, 1049 -> scr === alt; 2004 -> bracketedPaste; 2026 -> syncUpdate
            else -> return 0
        }
        return if (v) 1 else 2
    }

    private fun switchScreen(toAlt: Boolean, clear: Boolean) {
        if (clear) for (l in alt) l.reset(Style.DEFAULT)
        scr = if (toAlt) alt else main
        wrapNext = false
    }

    private fun saveCursor() {
        val s = saved
        s.x = cx; s.y = cy; s.pen = pen; s.origin = origin
        s.g0 = g0Graphics; s.g1 = g1Graphics; s.so = shiftOut; s.wrap = wrapNext
    }

    private fun restoreCursor() {
        val s = saved
        cx = minOf(s.x, cols - 1); cy = minOf(s.y, rows - 1); pen = s.pen; origin = s.origin
        g0Graphics = s.g0; g1Graphics = s.g1; shiftOut = s.so; wrapNext = s.wrap && cx == cols - 1
    }

    private fun softReset() {
        insert = false; origin = false; autowrap = true; cursorVisible = true; appCursor = false; appKeypad = false
        reverse = false; pen = Style.DEFAULT; top = 0; bottom = rows - 1; g0Graphics = false; g1Graphics = false; shiftOut = false
        cursorShape = 0; wrapNext = false
        val s = saved
        s.x = 0; s.y = 0; s.pen = pen; s.origin = false; s.g0 = false; s.g1 = false; s.so = false; s.wrap = false
    }

    private fun fullReset() {
        switchScreen(false, clear = true)
        softReset()
        newline = false; bracketedPaste = false; mouseMode = 0; mouseSgr = false; focusEvents = false; syncUpdate = false
        tabs = BooleanArray(cols) { it % 8 == 0 }
        for (l in main) l.reset(Style.DEFAULT)
        sinceClear = 0
        cx = 0; cy = 0; lastCp = 0
    }

    /** Riporta i modi allo stato iniziale quando la connessione cade, senza cancellare il testo. */
    @Synchronized
    fun resetModes() {
        state = GROUND; utfLeft = 0
        if (scr === alt) { switchScreen(false, clear = true); restoreCursor() }
        val y = cy
        softReset()
        cx = 0; cy = y
        bracketedPaste = false; mouseMode = 0; mouseSgr = false; focusEvents = false; syncUpdate = false
        generation++
    }

    private fun alignTest() {
        for (l in scr) { l.reset(Style.DEFAULT); java.util.Arrays.fill(l.cp, 'E'.code) }
        top = 0; bottom = rows - 1; cx = 0; cy = 0; wrapNext = false
    }

    private fun sgr() {
        if (nPar == 0) { pen = Style.DEFAULT; return }
        var i = 0
        while (i < nPar) {
            val v = par[i]
            var next = i + 1
            while (next < nPar && sub[next]) next++
            when (v) {
                0 -> pen = Style.DEFAULT
                1 -> pen = pen or Style.BOLD
                2 -> pen = pen or Style.DIM
                3 -> pen = pen or Style.ITALIC
                4 -> pen = if (next > i + 1 && par[i + 1] == 0) pen and Style.UNDERLINE.inv() else pen or Style.UNDERLINE
                5, 6 -> pen = pen or Style.BLINK
                7 -> pen = pen or Style.INVERSE
                8 -> pen = pen or Style.HIDDEN
                9 -> pen = pen or Style.STRIKE
                21 -> pen = pen or Style.UNDERLINE
                22 -> pen = pen and (Style.BOLD or Style.DIM).inv()
                23 -> pen = pen and Style.ITALIC.inv()
                24 -> pen = pen and Style.UNDERLINE.inv()
                25 -> pen = pen and Style.BLINK.inv()
                27 -> pen = pen and Style.INVERSE.inv()
                28 -> pen = pen and Style.HIDDEN.inv()
                29 -> pen = pen and Style.STRIKE.inv()
                in 30..37 -> pen = Style.withFg(pen, v - 30)
                39 -> pen = Style.withFg(pen, Style.DEFAULT_COLOR)
                in 40..47 -> pen = Style.withBg(pen, v - 40)
                49 -> pen = Style.withBg(pen, Style.DEFAULT_COLOR)
                in 90..97 -> pen = Style.withFg(pen, v - 82)
                in 100..107 -> pen = Style.withBg(pen, v - 92)
                38, 48, 58 -> {
                    var color = -1
                    if (next > i + 1) { // forma con i due punti: 38:5:n, 38:2:r:g:b, 38:2:spazio:r:g:b
                        val n = next - i - 1
                        if (par[i + 1] == 5 && n >= 2) color = par[i + 2] and 0xFF
                        else if (par[i + 1] == 2 && n >= 4) { val o = if (n >= 5) i + 3 else i + 2; color = rgb(par[o], par[o + 1], par[o + 2]) }
                    } else if (i + 2 < nPar && par[i + 1] == 5) {
                        color = par[i + 2] and 0xFF; next = i + 3
                    } else if (i + 4 < nPar && par[i + 1] == 2) {
                        color = rgb(par[i + 2], par[i + 3], par[i + 4]); next = i + 5
                    } else next = nPar
                    if (color >= 0) { if (v == 38) pen = Style.withFg(pen, color) else if (v == 48) pen = Style.withBg(pen, color) }
                }
            }
            i = next
        }
    }

    private fun rgb(r: Int, g: Int, b: Int) =
        Style.RGB or (r.coerceIn(0, 255) shl 16) or (g.coerceIn(0, 255) shl 8) or b.coerceIn(0, 255)

    private fun endOsc() {
        val s = osc.toString("UTF-8")
        osc.reset()
        val k = s.indexOf(';')
        if (k < 0) return
        val arg = s.substring(k + 1)
        when (s.substring(0, k)) {
            "0", "2" -> listener?.title(arg.filter { it >= ' ' }.take(200))
            "10" -> if (arg == "?") sendColor(10, defaultFg)
            "11" -> if (arg == "?") sendColor(11, defaultBg)
        }
    }

    private fun sendColor(n: Int, c: Int) {
        fun h(v: Int) = "%02x%02x".format(v and 0xFF, v and 0xFF)
        send("\u001b]$n;rgb:${h(c shr 16)}/${h(c shr 8)}/${h(c)}\u001b\\")
    }

    private fun send(s: String) { listener?.reply(s.toByteArray()) }

    // --- ridimensionamento -----------------------------------------------------

    @Synchronized
    fun resize(newCols: Int, newRows: Int) {
        if (newCols < 2 || newRows < 1 || (newCols == cols && newRows == rows)) return
        val onMain = scr === main
        // Schermo alternativo: i programmi a tutto schermo si ridisegnano da soli.
        val newAlt = Array(newRows) { y -> if (y < rows) alt[y].also { it.resize(newCols) } else Line(newCols) }
        val curX = if (onMain) cx else savedMain.x
        val curY = if (onMain) cy else savedMain.y
        val pos = resizeMain(newCols, newRows, curX, minOf(curY, rows - 1), onMain && wrapNext)
        alt = newAlt
        if (newCols != cols) tabs = BooleanArray(newCols) { if (it < cols) tabs[it] else it % 8 == 0 }
        cols = newCols
        rows = newRows
        top = 0
        bottom = rows - 1
        if (onMain) {
            scr = main; cx = pos[0]; cy = pos[1]; wrapNext = false
            savedMain.x = minOf(savedMain.x, cols - 1); savedMain.y = minOf(savedMain.y, rows - 1)
        } else {
            scr = alt; savedMain.x = pos[0]; savedMain.y = pos[1]; savedMain.wrap = false
            cx = minOf(cx, cols - 1); cy = minOf(cy, rows - 1); wrapNext = false
        }
        savedAlt.x = minOf(savedAlt.x, cols - 1); savedAlt.y = minOf(savedAlt.y, rows - 1)
        generation++
    }

    private fun resizeMain(nc: Int, nr: Int, curX: Int, curY: Int, pending: Boolean): IntArray {
        var x = curX
        var last = curY
        for (y in rows - 1 downTo curY + 1) if (main[y].usedStyled() > 0) { last = y; break }
        val live: ArrayList<Line>
        var y = curY
        if (nc == cols) {
            live = ArrayList(rows)
            for (i in 0..last) live.add(main[i])
        } else {
            // Ricompone le righe andate a capo da sole e le ridivide sulla nuova larghezza.
            val total = histCount + last + 1
            val out = ArrayList<Line>(total + 16)
            var topRow = -1
            var curRow = 0
            var i = 0
            while (i < total) {
                var j = i
                while (j < total - 1 && at(j).wrapped) j++
                var cur = Line(nc)
                var n = 0
                fun flush() { cur.wrapped = true; out.add(cur); cur = Line(nc); n = 0 }
                for (k in i..j) {
                    if (k == histCount) topRow = out.size
                    val src = at(k)
                    val isCur = k == histCount + curY
                    var len = if (k < j) cols else src.usedStyled()
                    // Il vuoto lasciato da un carattere largo andato a capo non fa parte del testo.
                    if (k < j && src.cp[cols - 1] == 0 && at(k + 1).st[0] and Style.WIDE != 0L) len = cols - 1
                    if (isCur) len = maxOf(len, minOf(curX + (if (pending) 1 else 0), cols))
                    var c = 0
                    while (c < len) {
                        val w = if (src.st[c] and Style.WIDE != 0L && c + 1 < cols) 2 else 1
                        if (n + w > nc) flush()
                        if (isCur && c == curX) { curRow = out.size; x = n }
                        cur.cp[n] = src.cp[c]; cur.st[n] = src.st[c]
                        val mk = src.marks?.get(c)
                        if (mk != null) (cur.marks ?: HashMap<Int, String>().also { cur.marks = it })[n] = mk
                        if (w == 2) { cur.cp[n + 1] = 0; cur.st[n + 1] = src.st[c + 1] }
                        n += w; c += w
                    }
                    if (isCur && curX >= len) { if (n >= nc) flush(); curRow = out.size; x = n }
                    else if (isCur && pending) { if (n >= nc) flush(); curRow = out.size; x = n }
                }
                out.add(cur)
                i = j + 1
            }
            if (topRow < 0) topRow = 0
            // Ricostruisce la cronologia.
            val drop = maxOf(0, topRow - history.size)
            java.util.Arrays.fill(history, null)
            histStart = 0
            histCount = topRow - drop
            for (k in 0 until histCount) history[k] = out[drop + k]
            evicted += drop
            sinceClear = minOf(sinceClear, histCount)
            live = ArrayList(out.subList(topRow, out.size))
            y = curRow - topRow
            // Righe vuote in coda che non servono più.
        }
        val oldCols = cols
        cols = nc
        while (live.size > nr) {
            if (y >= nr || live.size - 1 >= nr && y > 0) {
                if (maxScrollback > 0) pushHistory(live[0])
                live.removeAt(0); y--
            } else live.removeAt(live.size - 1)
        }
        while (live.size < nr && sinceClear > 0 && histCount > 0) { live.add(0, popHistory()); y++ }
        while (live.size < nr) live.add(Line(nc))
        cols = oldCols
        main = live.toTypedArray()
        for (l in main) if (l.cp.size != nc) l.resize(nc)
        return intArrayOf(x.coerceIn(0, nc - 1), y.coerceIn(0, nr - 1))
    }

    private fun at(i: Int): Line = if (i < histCount) hist(i) else main[i - histCount]

    // --- lettura -------------------------------------------------------------------

    @Synchronized
    fun snapshot(f: Frame, scroll: Int) {
        val n = cols * rows
        if (f.cp.size != n) { f.cp = IntArray(n); f.st = LongArray(n) }
        if (f.marks.size != rows) f.marks = arrayOfNulls(rows)
        val max = if (scr === main) histCount else 0
        val s = scroll.coerceIn(0, max)
        f.cols = cols; f.rows = rows; f.scroll = s; f.scrollMax = max; f.reverse = reverse
        val base = histCount - s
        f.topLine = evicted + base
        for (r in 0 until rows) {
            val l = lineAt(base + r)
            val w = minOf(cols, l.cp.size)
            System.arraycopy(l.cp, 0, f.cp, r * cols, w)
            System.arraycopy(l.st, 0, f.st, r * cols, w)
            if (w < cols) {
                java.util.Arrays.fill(f.cp, r * cols + w, (r + 1) * cols, 0)
                java.util.Arrays.fill(f.st, r * cols + w, (r + 1) * cols, Style.DEFAULT)
            }
            f.marks[r] = l.marks?.let { HashMap(it) }
        }
        val row = cy + s
        f.cursorRow = if (cursorVisible && row < rows) row else -1
        f.cursorCol = cx
        f.cursorShape = cursorShape
    }

    private fun lineAt(i: Int): Line = if (i < histCount) hist(i) else scr[i - histCount]

    /** Righe entrate in cronologia dall'inizio: serve a tenere ferma la vista mentre arriva testo. */
    val pushed: Long @Synchronized get() = evicted + histCount

    @Synchronized
    fun lineRange(): LongRange = evicted until evicted + histCount + rows

    /** Testo tra due posizioni assolute, estremi compresi. */
    @Synchronized
    fun text(line1: Long, col1: Int, line2: Long, col2: Int): String {
        val sb = StringBuilder()
        val r = lineRange()
        var n = maxOf(line1, r.first)
        val end = minOf(line2, r.last)
        while (n <= end) {
            val l = lineAt((n - evicted).toInt())
            val from = if (n == line1) col1 else 0
            val to = if (n == line2) col2 + 1 else cols
            l.appendTo(sb, from, to)
            if (n < end && !l.wrapped) sb.append('\n')
            n++
        }
        return sb.toString()
    }

    /** Estremi della parola (o dell'indirizzo web) in una posizione. */
    @Synchronized
    fun wordAt(line: Long, col: Int): IntArray {
        val r = lineRange()
        if (line !in r) return intArrayOf(col, col)
        val l = lineAt((line - evicted).toInt())
        fun ok(i: Int): Boolean {
            if (i !in l.cp.indices) return false
            val c = l.cp[i]
            return l.st[i] and Style.TAIL != 0L || Character.isLetterOrDigit(c) || (c in 33..126 && c.toChar() in "-_./:~@%+=?&#,$")
        }
        if (!ok(col)) return intArrayOf(col, col)
        var a = col
        var b = col
        while (ok(a - 1)) a--
        while (ok(b + 1)) b++
        while (b > a && l.cp[b] in 33..126 && l.cp[b].toChar() in ".,:") b--
        return intArrayOf(a, maxOf(b, a))
    }

    /** Un risultato della ricerca, estremi compresi. */
    class Hit(val line1: Long, val col1: Int, val line2: Long, val col2: Int)

    /** Cerca in cronologia e schermo senza badare alle maiuscole, anche a cavallo delle righe andate a capo da sole. */
    @Synchronized
    fun search(query: String, max: Int = 5000): List<Hit> {
        val q = query.codePoints().map { Character.toLowerCase(it) }.toArray()
        val out = ArrayList<Hit>()
        if (q.isEmpty()) return out
        val r = lineRange()
        var cps = IntArray(256); var pos = LongArray(256); var n = 0
        var i = r.first
        while (i <= r.last) {
            val l = lineAt((i - evicted).toInt())
            for (c in 0 until minOf(cols, l.cp.size)) {
                if (l.st[c] and Style.TAIL != 0L) continue
                if (n == cps.size) { cps = cps.copyOf(n * 2); pos = pos.copyOf(n * 2) }
                cps[n] = if (l.cp[c] == 0) 32 else Character.toLowerCase(l.cp[c])
                pos[n++] = (i shl 12) or c.toLong()
            }
            if (!l.wrapped || i == r.last) {
                var s = 0
                while (s <= n - q.size) {
                    var k = 0
                    while (k < q.size && cps[s + k] == q[k]) k++
                    if (k < q.size) { s++; continue }
                    val a = pos[s]; val b = pos[s + k - 1]
                    out.add(Hit(a shr 12, (a and 4095).toInt(), b shr 12, (b and 4095).toInt()))
                    if (out.size >= max) return out
                    s += k
                }
                n = 0
            }
            i++
        }
        return out
    }

    /** Testo dello schermo attuale, una riga per riga. */
    @Synchronized
    fun screenText(): List<String> = scr.map { l -> StringBuilder().also { l.appendTo(it, 0, cols) }.toString() }

    /** Schermo interpretato, oppure null se non è un menu o una richiesta. */
    @Synchronized
    fun guided(): GuidedScreen? = ScreenReader.read(screenText(), if (wrapNext) cx + 1 else cx, cy)

    val cursorX get() = cx
    val cursorY get() = cy
    val historySize: Int @Synchronized get() = histCount

    private companion object {
        const val GROUND = 0; const val ESC = 1; const val ESC_INTER = 2; const val CSI = 3; const val CSI_IGNORE = 4
        const val OSC = 5; const val OSC_ESC = 6; const val STR = 7; const val STR_ESC = 8
        /** Caratteri grafici DEC, da 0x5F a 0x7E. */
        const val DEC = "\u00a0◆▒␉␌␍␊°±␤␋┘┐┌└┼⎺⎻─⎼⎽├┤┴┬│≤≥π≠£·"
    }
}
