package com.marcosbox.boxshell.ui

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.Typeface
import android.text.InputType
import android.util.TypedValue
import android.view.ActionMode
import android.view.GestureDetector
import android.view.HapticFeedbackConstants
import android.view.InputDevice
import android.view.KeyCharacterMap
import android.view.KeyEvent
import android.view.Menu
import android.view.MenuItem
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.View
import android.view.inputmethod.BaseInputConnection
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputConnection
import android.view.inputmethod.InputMethodManager
import android.widget.OverScroller
import com.marcosbox.boxshell.R
import com.marcosbox.boxshell.data.Store
import com.marcosbox.boxshell.session.TermSession
import com.marcosbox.boxshell.term.Frame
import com.marcosbox.boxshell.term.Key
import com.marcosbox.boxshell.term.Keys
import com.marcosbox.boxshell.term.Style
import com.marcosbox.boxshell.term.Terminal
import com.marcosbox.boxshell.term.Theme
import java.util.concurrent.atomic.AtomicBoolean

/** Disegna una sessione e ne raccoglie tocchi e tasti. */
@SuppressLint("ViewConstructor")
class TerminalView(ctx: Context, private val host: Callbacks) : View(ctx) {
    interface Callbacks {
        fun paste()
        fun copy(text: String)
        fun openLink(url: String)
        fun fontChanged(sp: Float)
        fun modifiersChanged()
        /** Chiamata a ogni ridisegno: il contenuto può essere cambiato. */
        fun screenDrawn()
        /** Sta per partire un Invio. */
        fun entering()
        fun search()
        fun bellRang()
        /** Arrivato un codice da un lettore; [confirmed] se il lettore ha già mandato Invio. */
        fun scanned(code: String, confirmed: Boolean)
    }

    var session: TermSession? = null
        set(v) {
            field?.let { it.onOutput = null; it.onBell = null }
            clearSelection()
            field = v
            scroll = 0
            scroller.forceFinished(true)
            v?.onOutput = ::requestFrame
            v?.onBell = { post { host.bellRang() }; if (Store.bell) post { performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP) } }
            applyTheme()
            fit()
            invalidate()
        }

    // --- modificatori della barra dei tasti: 0 spento, 1 per un tasto, 2 bloccato ---
    var ctrl = 0
    var alt = 0

    /** Risultati della ricerca in ordine di posizione, e quello su cui ci si trova. */
    private var hits: List<Terminal.Hit> = emptyList()
    private var hit = -1

    fun showHits(l: List<Terminal.Hit>, current: Int) {
        hits = l
        hit = current
        val t = session?.terminal
        val h = l.getOrNull(current)
        if (t != null && h != null && (h.line1 < frame.topLine || h.line2 >= frame.topLine + frame.rows)) {
            val r = t.lineRange()
            scrollTo((r.last - h.line1).toInt() - frame.rows / 2)
        }
        invalidate()
    }

    /** 0 nessuno, 1 risultato, 2 risultato attuale. */
    private fun hitAt(line: Long, col: Int): Int {
        var a = 0
        var b = hits.size - 1
        while (a <= b) {
            val m = (a + b) ushr 1
            val h = hits[m]
            if (line < h.line1 || line == h.line1 && col < h.col1) b = m - 1
            else if (line > h.line2 || line == h.line2 && col > h.col2) a = m + 1
            else return if (m == hit) 2 else 1
        }
        return 0
    }

    private var theme: Theme = Store.theme
    private val frame = Frame()
    private val fill = Paint()
    private val regular = textPaint(Typeface.MONOSPACE)
    private val bold = textPaint(Typeface.create(Typeface.MONOSPACE, Typeface.BOLD))
    private val italic = textPaint(Typeface.create(Typeface.MONOSPACE, Typeface.ITALIC))
    private var cw = 1f
    private var ch = 1f
    private var ascent = 0f
    private var fontSp = Store.fontSize
    private val pad = 4 * resources.displayMetrics.density
    private var chars = CharArray(256)

    /** Righe di cronologia sopra la parte visibile; 0 = in fondo. */
    private var scroll = 0
    private var scrollRest = 0f
    private var lastPushed = 0L
    private val scroller = OverScroller(ctx)
    private var flingY = 0

    private val pending = AtomicBoolean()

    init {
        isFocusable = true
        isFocusableInTouchMode = true
        setDefaultFocusHighlightEnabled(false)
        keepScreenOn = Store.keepScreenOn
        contentDescription = ctx.getString(R.string.terminal)
        applyFont()
    }

    private fun textPaint(t: Typeface) = Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply { typeface = t }

    // --- aggiornamento ------------------------------------------------------

    /** Dal thread di rete: chiede al massimo un disegno per fotogramma, qualunque sia la quantità di dati. */
    private fun requestFrame() {
        if (!pending.compareAndSet(false, true)) return
        if (session?.terminal?.syncUpdate == true) postInvalidateDelayed(50) else postInvalidateOnAnimation()
    }

    fun applyTheme() {
        theme = Store.theme
        setBackgroundColor(theme.color(Style.DEFAULT_COLOR, theme.bg))
        session?.terminal?.let { it.defaultFg = theme.fg; it.defaultBg = theme.bg }
        invalidate()
    }

    private fun applyFont() {
        val px = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, fontSp, com.marcosbox.boxshell.App.instance.resources.displayMetrics)
        for (p in arrayOf(regular, bold, italic)) p.textSize = px
        cw = regular.measureText("MMMMMMMMMM") / 10
        // Grassetto e corsivo devono occupare le stesse celle del testo normale.
        for (p in arrayOf(bold, italic)) { p.textScaleX = 1f; p.textScaleX = 10 * cw / p.measureText("MMMMMMMMMM") }
        val m = regular.fontMetrics
        ch = Math.ceil((m.descent - m.ascent).toDouble()).toFloat()
        ascent = -m.ascent
    }

    fun setFont(sp: Float) {
        val v = sp.coerceIn(6f, 32f)
        if (v == fontSp) return
        fontSp = v
        applyFont()
        fit()
        invalidate()
    }

    private fun fit() {
        if (width == 0 || height == 0) return
        val cols = ((width - 2 * pad) / cw).toInt().coerceIn(4, 500)
        val rows = ((height - pad) / ch).toInt().coerceIn(1, 300)
        session?.resize(cols, rows)
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        fit()
    }

    // --- disegno ---------------------------------------------------------------

    override fun onDraw(canvas: Canvas) {
        pending.set(false)
        val t = session?.terminal ?: return
        if (scroll > 0) {
            // Chi sta leggendo la cronologia non viene spostato dal testo che arriva.
            val p = t.pushed
            scroll += (p - lastPushed).toInt()
            lastPushed = p
        }
        t.snapshot(frame, scroll)
        scroll = frame.scroll
        val f = frame
        val cols = f.cols
        val defBg = if (f.reverse) theme.fg else theme.bg
        if (f.reverse) canvas.drawColor(theme.color(Style.DEFAULT_COLOR, defBg))
        val focused = hasFocus()
        val block = focused && f.cursorShape <= 2
        for (r in 0 until f.rows) {
            val y = r * ch + pad / 2
            val base = r * cols
            val lineNo = f.topLine + r
            // Sfondi: un solo rettangolo per ogni tratto dello stesso colore.
            var c = 0
            while (c < cols) {
                val bg = cellBg(f, base + c, lineNo, c)
                var e = c + 1
                while (e < cols && cellBg(f, base + e, lineNo, e) == bg) e++
                if (bg != NO_BG) {
                    fill.color = bg
                    canvas.drawRect(Math.round(pad + c * cw).toFloat(), y, Math.round(pad + e * cw).toFloat(), y + ch, fill)
                }
                c = e
            }
            if (r == f.cursorRow) drawCursor(canvas, f, y, focused)
            drawText(canvas, f, r, y, if (block && r == f.cursorRow) f.cursorCol else -1)
        }
        if (selecting) drawHandles(canvas)
        if (f.scroll > 0) drawScrollbar(canvas, f)
        host.screenDrawn()
    }

    private fun cellBg(f: Frame, i: Int, line: Long, col: Int): Int {
        if (hits.isNotEmpty()) {
            // Arancione mescolato allo sfondo del tema: il testo resta leggibile su tutti i temi.
            val back = theme.color(Style.DEFAULT_COLOR, theme.bg)
            when (hitAt(line, col)) { 1 -> return blend(back, HIT); 2 -> return blend(HIT, back) }
        }
        if (selecting && selected(line, col)) return theme.color(theme.selection or Style.RGB, 0)
        val s = f.st[i]
        val inv = (s and Style.INVERSE != 0L) != f.reverse
        val c = if (inv) Style.fg(s) else Style.bg(s)
        if (c == Style.DEFAULT_COLOR) return if (inv == f.reverse) NO_BG else theme.color(c, if (inv) theme.fg else theme.bg)
        return theme.color(c, 0)
    }

    private fun cellFg(f: Frame, s: Long): Int {
        val inv = (s and Style.INVERSE != 0L) != f.reverse
        var c = if (inv) Style.bg(s) else Style.fg(s)
        if (!inv && s and Style.BOLD != 0L && c < 8) c += 8
        val v = theme.color(c, if (inv) theme.bg else theme.fg)
        return if (s and Style.DIM != 0L) blend(v, theme.color(Style.DEFAULT_COLOR, theme.bg)) else v
    }

    private fun blend(a: Int, b: Int): Int {
        fun m(s: Int) = (((a shr s) and 255) * 3 + ((b shr s) and 255) * 2) / 5 shl s
        return (0xFF shl 24) or m(16) or m(8) or m(0)
    }

    private fun drawText(canvas: Canvas, f: Frame, r: Int, y: Float, cursor: Int) {
        val cols = f.cols
        val base = r * cols
        val marks = f.marks[r]
        if (chars.size < cols) chars = CharArray(cols)
        var c = 0
        while (c < cols) {
            val i = base + c
            val cp = f.cp[i]
            val s = f.st[i]
            val decorated = s and (Style.UNDERLINE or Style.STRIKE) != 0L
            if ((cp == 0 || cp == 32) && !decorated || s and (Style.TAIL or Style.HIDDEN) != 0L) { c++; continue }
            val p = if (s and Style.BOLD != 0L) bold else if (s and Style.ITALIC != 0L) italic else regular
            p.color = if (c == cursor) theme.color(Style.DEFAULT_COLOR, theme.bg) else cellFg(f, s)
            val x = pad + c * cw
            var e = c + 1
            if (simple(cp) && marks == null) {
                // Tratti di testo con lo stesso stile: una sola chiamata di disegno.
                chars[0] = if (cp == 0) ' ' else cp.toChar()
                var n = 1
                while (e < cols && e != cursor && c != cursor && f.st[base + e] == s) {
                    val q = f.cp[base + e]
                    if (!simple(q)) break
                    chars[n++] = if (q == 0) ' ' else q.toChar()
                    e++
                }
                canvas.drawText(chars, 0, n, x, y + ascent, p)
            } else {
                if (s and Style.WIDE != 0L) e = c + 2
                if (BoxDrawing.handles(cp)) BoxDrawing.draw(canvas, p, cp, x, y, cw, ch)
                else if (cp != 0) {
                    val m = marks?.get(c)
                    val str = if (m == null) String(Character.toChars(cp)) else String(Character.toChars(cp)) + m
                    // I caratteri presi da altri font possono essere più larghi della cella: si stringono.
                    val room = (e - c) * cw
                    val w = p.measureText(str)
                    if (w > room * 1.02f) { val k = p.textScaleX; p.textScaleX = k * room / w; canvas.drawText(str, x, y + ascent, p); p.textScaleX = k }
                    else canvas.drawText(str, x + (if (e - c == 2) (room - w) / 2 else 0f), y + ascent, p)
                }
            }
            if (decorated) {
                val t = maxOf(1f, ch / 16)
                val x2 = pad + e * cw
                if (s and Style.UNDERLINE != 0L) canvas.drawRect(x, y + ascent + t, x2, y + ascent + 2 * t, p)
                if (s and Style.STRIKE != 0L) canvas.drawRect(x, y + ascent * 0.68f, x2, y + ascent * 0.68f + t, p)
            }
            c = e
        }
    }

    /** Caratteri che il font a larghezza fissa contiene di sicuro. */
    private fun simple(cp: Int) = cp == 0 || cp in 0x20..0x7E || cp in 0xA1..0x17F && cp != 0xAD

    private fun drawCursor(canvas: Canvas, f: Frame, y: Float, focused: Boolean) {
        val x = pad + f.cursorCol * cw
        val wide = f.st[f.cursorRow * f.cols + f.cursorCol] and Style.WIDE != 0L
        val x2 = x + if (wide) 2 * cw else cw
        fill.color = theme.color(theme.cursor or Style.RGB, 0)
        val t = maxOf(2f, cw / 6)
        when {
            !focused -> { fill.style = Paint.Style.STROKE; fill.strokeWidth = t / 2; canvas.drawRect(x, y, x2, y + ch, fill); fill.style = Paint.Style.FILL }
            f.cursorShape in 3..4 -> canvas.drawRect(x, y + ch - t, x2, y + ch, fill)
            f.cursorShape in 5..6 -> canvas.drawRect(x, y, x + t, y + ch, fill)
            else -> canvas.drawRect(x, y, x2, y + ch, fill)
        }
    }

    private fun drawScrollbar(canvas: Canvas, f: Frame) {
        val total = f.scrollMax + f.rows
        val h = maxOf(height * f.rows / total.toFloat(), 24 * resources.displayMetrics.density)
        val y = (height - h) * (f.scrollMax - f.scroll) / f.scrollMax
        fill.color = (theme.fg and 0xFFFFFF) or 0x66000000
        canvas.drawRect(width - pad * 0.75f, y, width.toFloat(), y + h, fill)
    }

    // --- scorrimento --------------------------------------------------------------

    private fun scrollTo(rows: Int) {
        val t = session?.terminal ?: return
        if (scroll == 0) lastPushed = t.pushed
        scroll = rows.coerceIn(0, if (t.altScreen) 0 else t.historySize)
        invalidate()
    }

    fun toBottom() { scroller.forceFinished(true); if (scroll != 0) { scroll = 0; invalidate() } }

    /** Scorre di [dy] pixel (positivo = verso il testo più recente). Nei programmi a tutto schermo manda rotella o frecce. */
    private fun scrollPixels(dy: Float, x: Float, y: Float) {
        scrollRest += dy / ch
        val n = scrollRest.toInt()
        if (n == 0) return
        scrollRest -= n
        val t = session?.terminal ?: return
        when {
            t.mouseMode != 0 -> repeat(minOf(Math.abs(n), 20)) { mouse(if (n < 0) 64 else 65, x, y, false) }
            t.altScreen -> repeat(minOf(Math.abs(n), 20)) { send(Keys.encode(if (n < 0) Key.UP else Key.DOWN, false, false, false, t.appCursor)) }
            else -> scrollTo(scroll - n)
        }
    }

    override fun computeScroll() {
        if (scroller.computeScrollOffset()) {
            val y = scroller.currY
            scrollPixels((flingY - y).toFloat(), width / 2f, height / 2f)
            flingY = y
            postInvalidateOnAnimation()
        }
    }

    // --- tocchi ---------------------------------------------------------------------

    private var downSelecting = false
    private var scaled = false

    private val scaleDetector = ScaleGestureDetector(ctx, object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
        private var start = 0f
        override fun onScaleBegin(d: ScaleGestureDetector): Boolean { start = fontSp; factor = 1f; scaled = true; return true }
        private var factor = 1f
        override fun onScale(d: ScaleGestureDetector): Boolean {
            factor *= d.scaleFactor
            // Mezzo punto alla volta: ogni passo ridimensiona anche il terminale remoto.
            setFont(Math.round(start * factor * 2) / 2f)
            return true
        }
        override fun onScaleEnd(d: ScaleGestureDetector) { host.fontChanged(fontSp) }
    }).apply { isQuickScaleEnabled = false }

    private val gestures = GestureDetector(ctx, object : GestureDetector.SimpleOnGestureListener() {
        override fun onDown(e: MotionEvent): Boolean { scroller.forceFinished(true); scrollRest = 0f; return true }

        override fun onSingleTapUp(e: MotionEvent): Boolean {
            if (selecting) { clearSelection(); return true }
            val t = session?.terminal
            if (t != null && t.mouseMode != 0 && scroll == 0) { mouse(0, e.x, e.y, false); mouse(0, e.x, e.y, true) }
            performClick()
            showKeyboard()
            return true
        }

        override fun onScroll(e1: MotionEvent?, e2: MotionEvent, dx: Float, dy: Float): Boolean {
            if (!selecting && !scaled) scrollPixels(dy, e2.x, e2.y)
            return true
        }

        override fun onFling(e1: MotionEvent?, e2: MotionEvent, vx: Float, vy: Float): Boolean {
            if (selecting || scaled || session?.terminal?.altScreen == true) return true
            flingY = 0
            scroller.fling(0, 0, 0, vy.toInt(), 0, 0, -10_000_000, 10_000_000)
            postInvalidateOnAnimation()
            return true
        }

        override fun onLongPress(e: MotionEvent) {
            if (scaled) return
            performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
            startSelection(e.x, e.y)
        }
    })

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean {
        if (e.actionMasked == MotionEvent.ACTION_DOWN) {
            scaled = false
            downSelecting = selecting && grabHandle(e.x, e.y)
        }
        if (downSelecting) {
            when (e.actionMasked) {
                MotionEvent.ACTION_MOVE -> dragSelection(e.x, e.y)
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> { downSelecting = false; showMenu() }
            }
            return true
        }
        scaleDetector.onTouchEvent(e)
        gestures.onTouchEvent(e)
        return true
    }

    override fun performClick(): Boolean { super.performClick(); return true }

    override fun onGenericMotionEvent(e: MotionEvent): Boolean {
        if (e.isFromSource(InputDevice.SOURCE_CLASS_POINTER) && e.action == MotionEvent.ACTION_SCROLL) {
            scrollPixels(-e.getAxisValue(MotionEvent.AXIS_VSCROLL) * 3 * ch, e.x, e.y)
            return true
        }
        return super.onGenericMotionEvent(e)
    }

    private fun mouse(button: Int, x: Float, y: Float, release: Boolean) {
        val t = session?.terminal ?: return
        Keys.mouse(button, colAt(x), rowAt(y), release, t.mouseSgr)?.let { send(it) }
    }

    private fun colAt(x: Float) = ((x - pad) / cw).toInt().coerceIn(0, maxOf(0, frame.cols - 1))
    private fun rowAt(y: Float) = (y / ch).toInt().coerceIn(0, maxOf(0, frame.rows - 1))

    // --- selezione ---------------------------------------------------------------------

    private var selecting = false
    private var line1 = 0L; private var col1 = 0
    private var line2 = 0L; private var col2 = 0
    private var dragFirst = false
    private var menu: ActionMode? = null

    private fun selected(l: Long, c: Int) = (l > line1 || l == line1 && c >= col1) && (l < line2 || l == line2 && c <= col2)

    private fun startSelection(x: Float, y: Float) {
        val t = session?.terminal ?: return
        val l = frame.topLine + rowAt(y)
        val w = t.wordAt(l, colAt(x))
        selecting = true
        line1 = l; col1 = w[0]; line2 = l; col2 = w[1]
        // Continuando a trascinare senza alzare il dito si allarga la selezione.
        dragFirst = false
        downSelecting = true
        invalidate()
    }

    private fun handleX(first: Boolean) = pad + (if (first) col1 else col2 + 1) * cw
    private fun handleY(first: Boolean) = ((if (first) line1 else line2) - frame.topLine + 1) * ch + pad / 2

    private fun grabHandle(x: Float, y: Float): Boolean {
        val reach = 28 * resources.displayMetrics.density
        fun dist(first: Boolean): Float { val a = x - handleX(first); val b = y - handleY(first) - reach / 4; return Math.sqrt((a * a + b * b).toDouble()).toFloat() }
        val a = dist(true)
        val b = dist(false)
        if (minOf(a, b) > reach) return false
        dragFirst = a < b
        menu?.finish(keep = true)
        return true
    }

    private fun ActionMode.finish(keep: Boolean) { keepSelection = keep; finish(); keepSelection = false; this@TerminalView.menu = null }
    private var keepSelection = false

    private fun dragSelection(x: Float, y: Float) {
        if (y < 0) scrollTo(scroll + 1) else if (y > height && scroll > 0) scrollTo(scroll - 1)
        val l = frame.topLine + rowAt(y)
        val c = colAt(x)
        if (dragFirst) { line1 = l; col1 = c } else { line2 = l; col2 = c }
        if (line1 > line2 || line1 == line2 && col1 > col2) {
            val tl = line1; val tc = col1
            line1 = line2; col1 = col2; line2 = tl; col2 = tc
            dragFirst = !dragFirst
        }
        invalidate()
    }

    private fun drawHandles(canvas: Canvas) {
        fill.color = theme.color(theme.cursor or Style.RGB, 0)
        fill.isAntiAlias = true
        val r = 7 * resources.displayMetrics.density
        for (first in booleanArrayOf(true, false)) canvas.drawCircle(handleX(first), handleY(first) + r, r, fill)
        fill.isAntiAlias = false
    }

    fun clearSelection() {
        if (!selecting) return
        selecting = false
        menu?.finish(keep = true)
        invalidate()
    }

    private fun selectedText() = session?.terminal?.text(line1, col1, line2, col2) ?: ""

    private fun showMenu() {
        if (!selecting) return
        menu = startActionMode(object : ActionMode.Callback2() {
            override fun onCreateActionMode(mode: ActionMode, m: Menu): Boolean {
                m.add(0, 1, 0, R.string.copy)
                m.add(0, 2, 1, R.string.paste)
                if (link() != null) m.add(0, 3, 2, R.string.open_link)
                m.add(0, 4, 3, R.string.select_all)
                return true
            }
            override fun onPrepareActionMode(mode: ActionMode, m: Menu) = false
            override fun onActionItemClicked(mode: ActionMode, item: MenuItem): Boolean {
                when (item.itemId) {
                    1 -> { host.copy(selectedText()); clearSelection() }
                    2 -> { clearSelection(); host.paste() }
                    3 -> { val u = link(); clearSelection(); if (u != null) host.openLink(u) }
                    4 -> {
                        val r = session?.terminal?.lineRange() ?: return true
                        line1 = r.first; col1 = 0; line2 = r.last; col2 = frame.cols - 1
                        invalidate()
                    }
                }
                return true
            }
            override fun onDestroyActionMode(mode: ActionMode) {
                menu = null
                if (!keepSelection && selecting) { selecting = false; invalidate() }
            }
            override fun onGetContentRect(mode: ActionMode, view: View, out: Rect) {
                val top = ((line1 - frame.topLine) * ch).toInt().coerceIn(0, height)
                val bottom = (handleY(false) + 16 * resources.displayMetrics.density).toInt().coerceIn(top, height)
                out.set(0, top, width, bottom)
            }
        }, ActionMode.TYPE_FLOATING)
    }

    private fun link(): String? = selectedText().trim().takeIf { Regex("https?://\\S+").matches(it) }

    // --- tastiera -------------------------------------------------------------------------

    private fun send(b: ByteArray) { session?.write(b) }

    fun showKeyboard() {
        requestFocus()
        (context.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager).showSoftInput(this, 0)
    }

    fun hideKeyboard() {
        (context.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager).hideSoftInputFromWindow(windowToken, 0)
    }

    fun type(s: CharSequence) {
        if (s.isEmpty()) return
        toBottom()
        clearSelection()
        send(Keys.text(s.toString(), ctrl > 0, alt > 0))
        releaseModifiers()
    }

    fun press(k: Key, c: Boolean = false, a: Boolean = false, shift: Boolean = false) {
        val t = session?.terminal ?: return
        toBottom()
        clearSelection()
        if (k == Key.ENTER) host.entering()
        send(Keys.encode(k, c || ctrl > 0, a || alt > 0, shift, t.appCursor, Store.backspaceDel))
        releaseModifiers()
    }

    private fun releaseModifiers() {
        if (ctrl != 1 && alt != 1) return
        if (ctrl == 1) ctrl = 0
        if (alt == 1) alt = 0
        host.modifiersChanged()
    }

    override fun onCheckIsTextEditor() = true

    override fun onCreateInputConnection(info: EditorInfo): InputConnection {
        // Password visibile: la tastiera non corregge, non suggerisce e non impara quello che si scrive.
        info.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
        info.imeOptions = EditorInfo.IME_FLAG_NO_FULLSCREEN or EditorInfo.IME_FLAG_NO_EXTRACT_UI or EditorInfo.IME_ACTION_NONE or 0x1000000 /* non imparare */
        return object : BaseInputConnection(this, true) {
            private fun flush() {
                val e = editable ?: return
                if (e.isNotEmpty()) { type(e.toString()); e.clear() }
            }
            override fun commitText(text: CharSequence?, pos: Int): Boolean {
                val composing = !editable.isNullOrEmpty()
                super.commitText(text, pos); flush()
                if (!composing && text != null) block(text.toString())
                return true
            }
            override fun finishComposingText(): Boolean { super.finishComposingText(); flush(); return true }
            override fun deleteSurroundingText(before: Int, after: Int): Boolean {
                val e = editable
                if (e != null && e.isNotEmpty()) return super.deleteSurroundingText(before, after)
                repeat(minOf(before, 200)) { press(Key.BACKSPACE) }
                repeat(minOf(after, 200)) { press(Key.DELETE) }
                return true
            }
            override fun performEditorAction(action: Int): Boolean { press(Key.ENTER); return true }
        }
    }

    private var deadKey = 0

    // --- lettori di codici: scrivono molto più in fretta di una persona ---

    private val burst = StringBuilder()
    private var burstAt = 0L
    private val burstEnd = Runnable { val s = burst.toString(); burst.setLength(0); if (Codes.looksLikeCode(s)) host.scanned(s, false) }

    /** Codice arrivato tutto insieme. */
    private fun block(s: String) {
        val code = s.trimEnd('\r', '\n', '\t')
        if (Codes.looksLikeCode(code)) post { host.scanned(code, code.length < s.length) }
    }

    private fun burstChar(c: String) {
        val now = android.os.SystemClock.uptimeMillis()
        if (now - burstAt > 60) burst.setLength(0)
        burstAt = now
        burst.append(c)
        removeCallbacks(burstEnd)
        postDelayed(burstEnd, 150)
    }

    private fun burstEnter() {
        removeCallbacks(burstEnd)
        val s = burst.toString()
        burst.setLength(0)
        if (Codes.looksLikeCode(s) && android.os.SystemClock.uptimeMillis() - burstAt < 150) host.scanned(s, true)
    }

    override fun onKeyDown(code: Int, e: KeyEvent): Boolean {
        val k = KEYS[code]
        if (k == Key.ENTER) burstEnter()
        if (k != null) { press(k, e.isCtrlPressed, e.isAltPressed, e.isShiftPressed); return true }
        if (e.isCtrlPressed && e.isShiftPressed) when (code) {
            KeyEvent.KEYCODE_F -> { host.search(); return true }
            KeyEvent.KEYCODE_V -> { host.paste(); return true }
            KeyEvent.KEYCODE_C -> { if (selecting) { host.copy(selectedText()); clearSelection() }; return true }
        }
        if (e.isSystem || KeyEvent.isModifierKey(code)) return super.onKeyDown(code, e)
        // Alt destro (AltGr) compone caratteri come @ e # sulle tastiere italiane.
        val altGr = e.metaState and KeyEvent.META_ALT_RIGHT_ON != 0
        val mask = KeyEvent.META_CTRL_MASK or if (altGr) 0 else KeyEvent.META_ALT_MASK
        var u = e.getUnicodeChar(e.metaState and mask.inv())
        if (u == 0) return super.onKeyDown(code, e)
        if (u and KeyCharacterMap.COMBINING_ACCENT != 0) { deadKey = u and KeyCharacterMap.COMBINING_ACCENT_MASK; return true }
        if (deadKey != 0) { val d = KeyCharacterMap.getDeadChar(deadKey, u); if (d != 0) u = d; deadKey = 0 }
        toBottom()
        clearSelection()
        if (!e.isCtrlPressed) burstChar(String(Character.toChars(u)))
        send(Keys.text(String(Character.toChars(u)), e.isCtrlPressed || ctrl > 0, e.isAltPressed && !altGr || alt > 0))
        releaseModifiers()
        return true
    }

    /** Testo inviato dalle tastiere come evento multiplo. */
    override fun onKeyMultiple(code: Int, count: Int, e: KeyEvent): Boolean {
        val s = e.characters
        if (code == KeyEvent.KEYCODE_UNKNOWN && !s.isNullOrEmpty()) { type(s); block(s); return true }
        return super.onKeyMultiple(code, count, e)
    }

    override fun onFocusChanged(gain: Boolean, dir: Int, prev: Rect?) {
        super.onFocusChanged(gain, dir, prev)
        invalidate()
    }

    override fun onWindowFocusChanged(has: Boolean) {
        super.onWindowFocusChanged(has)
        if (session?.terminal?.focusEvents == true) send((if (has) "\u001b[I" else "\u001b[O").toByteArray())
    }

    private companion object {
        /** Trasparente: la cella mostra lo sfondo della vista. */
        const val NO_BG = 0
        const val HIT = 0xFFFF8A1F.toInt()
        val KEYS: Map<Int, Key> = mapOf(
            KeyEvent.KEYCODE_DPAD_UP to Key.UP, KeyEvent.KEYCODE_DPAD_DOWN to Key.DOWN,
            KeyEvent.KEYCODE_DPAD_LEFT to Key.LEFT, KeyEvent.KEYCODE_DPAD_RIGHT to Key.RIGHT,
            KeyEvent.KEYCODE_MOVE_HOME to Key.HOME, KeyEvent.KEYCODE_MOVE_END to Key.END,
            KeyEvent.KEYCODE_PAGE_UP to Key.PGUP, KeyEvent.KEYCODE_PAGE_DOWN to Key.PGDN,
            KeyEvent.KEYCODE_INSERT to Key.INSERT, KeyEvent.KEYCODE_FORWARD_DEL to Key.DELETE,
            KeyEvent.KEYCODE_TAB to Key.TAB, KeyEvent.KEYCODE_ENTER to Key.ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER to Key.ENTER,
            KeyEvent.KEYCODE_ESCAPE to Key.ESC, KeyEvent.KEYCODE_DEL to Key.BACKSPACE,
            KeyEvent.KEYCODE_F1 to Key.F1, KeyEvent.KEYCODE_F2 to Key.F2, KeyEvent.KEYCODE_F3 to Key.F3, KeyEvent.KEYCODE_F4 to Key.F4,
            KeyEvent.KEYCODE_F5 to Key.F5, KeyEvent.KEYCODE_F6 to Key.F6, KeyEvent.KEYCODE_F7 to Key.F7, KeyEvent.KEYCODE_F8 to Key.F8,
            KeyEvent.KEYCODE_F9 to Key.F9, KeyEvent.KEYCODE_F10 to Key.F10, KeyEvent.KEYCODE_F11 to Key.F11, KeyEvent.KEYCODE_F12 to Key.F12,
        )
    }
}
