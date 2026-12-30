package com.marcosbox.boxshell.ui

import android.annotation.SuppressLint
import android.app.AlertDialog
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.text.InputType
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.PopupMenu
import android.widget.ScrollView
import android.widget.TextView
import com.marcosbox.boxshell.R
import com.marcosbox.boxshell.data.Host
import com.marcosbox.boxshell.data.Store
import com.marcosbox.boxshell.session.Prompt
import com.marcosbox.boxshell.session.Net
import com.marcosbox.boxshell.session.Sessions
import com.marcosbox.boxshell.session.State
import com.marcosbox.boxshell.session.TermSession
import com.marcosbox.boxshell.term.GuidedScreen
import com.marcosbox.boxshell.term.Key
import com.marcosbox.boxshell.term.ScreenReader
import com.marcosbox.boxshell.term.Keys
import com.marcosbox.boxshell.term.Style

/** Le sessioni aperte: schede in alto, terminale, barra dei tasti. */
class TerminalActivity : BaseActivity(), TerminalView.Callbacks {
    private lateinit var ui: Ui
    private lateinit var term: TerminalView
    private lateinit var tabs: LinearLayout
    private lateinit var tabScroll: HorizontalScrollView
    private lateinit var status: LinearLayout
    private lateinit var keys: LinearLayout
    private lateinit var functionKeys: View
    private lateinit var promptLayer: FrameLayout
    private lateinit var ctrlKey: TextView
    private lateinit var altKey: TextView
    private lateinit var guided: GuidedView
    private lateinit var keyboardButton: View
    private lateinit var modeButton: android.widget.ImageButton
    private lateinit var topBar: View
    private lateinit var exitFull: View
    private var shownPrompt: Prompt<*>? = null

    /** Vista guidata attiva: la vuole l'host e non si è scelta la vista classica. */
    private val TermSession.guidedOn: Boolean get() = host.guided && !Store.classic && !split
    private val refresh = { update() }

    // Colori della cornice ricavati dal tema del terminale, così le barre non stonano.
    private var bg = 0
    private var fg = 0
    private var chrome = 0
    private var soft = 0

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        ui = Ui(this)
        val t = Store.theme
        bg = t.color(Style.DEFAULT_COLOR, t.bg)
        fg = t.color(Style.DEFAULT_COLOR, t.fg)
        chrome = mix(bg, fg, 10)
        soft = mix(bg, fg, 65)

        tabs = ui.row()
        tabScroll = HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = false; addView(tabs) }
        // Quando compaiono o spariscono le icone lo spazio cambia: la scheda attiva resta in vista.
        tabScroll.addOnLayoutChangeListener { v, l, _, r, _, ol, _, or, _ -> if (r - l != or - ol) v.post { currentTab?.let { tabScroll.scrollTo(it.left, 0) } } }
        lateinit var more: View
        more = ui.icon(R.drawable.ic_more, R.string.menu, fg) { showMenu(more) }
        modeButton = ui.icon(R.drawable.ic_grid, R.string.guided_view, fg) { toggleGuided() }
        modeButton.visibility = View.GONE
        val keyboardButton = ui.icon(R.drawable.ic_keyboard, R.string.keyboard, fg) { term.showKeyboard() }
        this.keyboardButton = keyboardButton
        val top = ui.row(
            ui.icon(R.drawable.ic_back, R.string.back, fg) { finish() },
            tabScroll.apply { layoutParams = ui.lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f) },
            modeButton,
            keyboardButton,
            NetView(ui, fg),
            more,
        )
        term = TerminalView(this, this)
        first = term
        second = TerminalView(this, this)
        for (v in listOf(first, second)) v.setOnFocusChangeListener { _, has -> if (has) focusPane(v) }
        firstPane = FrameLayout(this).apply { addView(first, FrameLayout.LayoutParams(-1, -1)); layoutParams = ui.lp(0, -1, 1f) }
        secondPane = FrameLayout(this).apply { addView(second, FrameLayout.LayoutParams(-1, -1)); layoutParams = ui.lp(0, -1, 1f); visibility = View.GONE }
        promptLayer = FrameLayout(this).apply { visibility = View.GONE; isClickable = true }
        status = ui.row().apply { setBackgroundColor(chrome); isClickable = true; setPadding(ui.dp(16), ui.dp(4), ui.dp(8), ui.dp(4)); visibility = View.GONE }
        val center = FrameLayout(this).apply {
            addView(LinearLayout(this@TerminalActivity).apply { addView(firstPane); addView(secondPane) }, FrameLayout.LayoutParams(-1, -1))
            addView(promptLayer, FrameLayout.LayoutParams(-1, -1))
        }
        functionKeys = buildFunctionKeys()
        keys = buildKeys()
        // La vista guidata copre terminale e tasti senza cambiarne le misure: il gestionale non si accorge di nulla.
        guided = GuidedView(ui, guidedActions).apply { visibility = View.GONE }
        val work = FrameLayout(this).apply {
            addView(ui.column(center.apply { layoutParams = ui.lp(h = 0, weight = 1f) }, functionKeys, keys), FrameLayout.LayoutParams(-1, -1))
            addView(guided, FrameLayout.LayoutParams(-1, -1))
            // Sopra a tutto e senza togliere spazio: il gestionale non deve vedere cambiare le misure.
            addView(status, FrameLayout.LayoutParams(-1, -2, Gravity.TOP))
            layoutParams = ui.lp(h = 0, weight = 1f)
            exitFull = ui.icon(R.drawable.ic_full_exit, R.string.full_exit, fg) { setFull(false) }.apply {
                background = ui.ripple(ui.shape(mix(bg, fg, 25), 24), 24)
                alpha = 0.6f
            }
            netFloat = NetView(ui, fg).apply { background = ui.ripple(ui.shape(mix(bg, fg, 25), 24), 24) }
            addView(netFloat, FrameLayout.LayoutParams(ui.dp(44), ui.dp(44), Gravity.TOP or Gravity.END).apply { setMargins(0, ui.dp(8), ui.dp(60), 0) })
            addView(exitFull, FrameLayout.LayoutParams(ui.dp(44), ui.dp(44), Gravity.TOP or Gravity.END).apply { setMargins(0, ui.dp(8), ui.dp(8), 0) })
        }
        topBar = top
        searchBar = buildSearch()
        val root = ui.column(top, searchBar, work)
        root.setBackgroundColor(chrome)
        ui.setContent(root, chrome)
        root.addOnLayoutChangeListener { v, _, t, _, bottom, _, _, _, _ ->
            val small = bottom - t - v.paddingTop - v.paddingBottom < ui.dp(300)
            if (small != compact) { compact = small; v.post { applyCompact() } }
        }
        applyFull()
        askNotifications()
    }

    // --- due sessioni affiancate ------------------------------------------------------

    private lateinit var first: TerminalView
    private lateinit var second: TerminalView
    private lateinit var firstPane: FrameLayout
    private lateinit var secondPane: FrameLayout
    private var split = false
    /** Sessione nel riquadro che non ha il fuoco. */
    private var partner: TermSession? = null
    private val otherView: TerminalView get() = if (term === first) second else first

    private fun wide() = resources.configuration.screenWidthDp >= 600

    private fun setSplit(on: Boolean) {
        split = on
        secondPane.visibility = if (on) View.VISIBLE else View.GONE
        if (on) {
            // I riquadri seguono l'ordine delle schede.
            val s = Sessions.current
            val p = Sessions.all.lastOrNull { it !== s }
            if (p != null && Sessions.all.indexOf(p) < Sessions.all.indexOf(s)) {
                term.ctrl = 0; term.alt = 0
                first.session = null
                term = second
                partner = p
                modifiersChanged()
            }
        }
        if (!on) { second.session = null; term = first; partner = null }
        markPanes()
        update()
        term.requestFocus()
    }

    /** Il riquadro toccato diventa quello a cui vanno tasti, schede e menu. */
    private fun focusPane(v: TerminalView) {
        if (!split || v === term) return
        val s = v.session ?: return
        partner = term.session
        term.ctrl = 0; term.alt = 0
        term = v
        modifiersChanged()
        markPanes()
        Sessions.current = s
        update()
    }

    private fun markPanes() {
        for ((pane, v) in listOf(firstPane to first, secondPane to second)) {
            val p = if (split) ui.dp(2) else 0
            pane.setPadding(p, p, p, p)
            pane.setBackgroundColor(if (split && v === term) ui.accent else chrome)
        }
    }

    override fun onConfigurationChanged(c: android.content.res.Configuration) {
        super.onConfigurationChanged(c)
        if (split && !wide()) setSplit(false)
    }

    // --- codici letti ------------------------------------------------------------------

    override fun scanned(code: String, confirmed: Boolean) {
        Codes.add(code)
        if (Store.autoEnter && !confirmed) term.press(Key.ENTER)
    }

    private fun recentCodes() {
        val l = Codes.recent
        AlertDialog.Builder(this).setTitle(R.string.recent_codes)
            .setItems(l.toTypedArray()) { _, i -> term.type(l[i]); scanned(l[i], false) }
            .setNegativeButton(R.string.cancel, null).show()
    }

    /** Sessione di cui si sta salvando il testo. */
    private var saving: TermSession? = null

    private fun saveText(s: TermSession) {
        saving = s
        val name = s.host.title.replace(Regex("[^\\p{L}\\p{N}._-]+"), "-").trim('-') + java.text.SimpleDateFormat("-yyyy-MM-dd-HHmm", java.util.Locale.ROOT).format(java.util.Date()) + ".txt"
        try {
            @Suppress("DEPRECATION") startActivityForResult(Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("text/plain").putExtra(Intent.EXTRA_TITLE, name), 2)
        } catch (e: android.content.ActivityNotFoundException) { ui.toast(R.string.no_picker) }
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(req: Int, res: Int, data: Intent?) {
        if (res != RESULT_OK || data == null) return
        if (req == 1) pendingCode = data.getStringExtra("text")
        val uri = data.data
        val s = saving
        if (req == 2 && uri != null && s != null) {
            val r = s.terminal.lineRange()
            val text = s.terminal.text(r.first, 0, r.last, s.terminal.cols).trimEnd() + "\n"
            Thread({
                val ok = try { contentResolver.openOutputStream(uri, "wt")!!.use { it.write(text.toByteArray()) }; true } catch (e: Exception) { false }
                runOnUiThread { ui.toast(if (ok) R.string.saved_text else R.string.save_failed) }
            }, "salva").start()
        }
    }

    private fun editEntry(o: GuidedScreen.Option) {
        val old = Store.entry(o.label)
        val name = ui.field(getString(R.string.entry_name), old?.name ?: "", InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES, ScreenReader.readable(o.label))
        var icon = old?.icon ?: ""
        val names = resources.getStringArray(R.array.entry_icons)
        val pick = ui.choice(R.string.entry_icon, listOf("" to getString(R.string.automatic)) + GuidedView.CHOICES.mapIndexed { i, c -> c.first to names[i] }, icon) { icon = it }
        ui.form(R.string.entry_edit, ui.column(name.view, pick), R.string.save) {
            Store.setEntry(o.label, Store.Entry(name.value, icon))
            guided.rebuild()
            true
        }
    }

    // --- tutto schermo ---------------------------------------------------------------

    private fun setFull(on: Boolean) {
        Store.fullscreen = on
        applyFull()
        if (on && !Store.fullHint) { Store.fullHint = true; ui.toast(R.string.full_hint) }
    }

    /** A tutto schermo spariscono le barre di Android, le schede e i tasti: resta un pulsante per tornare indietro. */
    private fun applyFull() {
        val full = Store.fullscreen
        val flags = View.SYSTEM_UI_FLAG_FULLSCREEN or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
        val v = window.decorView
        ui.barsHidden = full
        // Con LAYOUT_STABLE Android continuerebbe a riservare il posto delle barre anche quando sono nascoste.
        val stable = View.SYSTEM_UI_FLAG_LAYOUT_STABLE
        v.systemUiVisibility = if (full) v.systemUiVisibility and stable.inv() or flags else v.systemUiVisibility and flags.inv() or stable
        v.requestApplyInsets()
        topBar.visibility = if (full || compact) View.GONE else View.VISIBLE
        keys.visibility = if (Store.keyBar && !full) View.VISIBLE else View.GONE
        if (full) functionKeys.visibility = View.GONE
        exitFull.visibility = if (full) View.VISIBLE else View.GONE
        showNet()
    }

    private lateinit var netFloat: View

    /** Senza la barra in alto l'icona della rete si sposta sopra il contenuto. */
    private fun showNet() {
        netFloat.visibility = if (topBar.visibility == View.VISIBLE) View.GONE else View.VISIBLE
        (status.layoutParams as FrameLayout.LayoutParams).topMargin = if (netFloat.visibility == View.VISIBLE) ui.dp(56) else 0
        status.requestLayout()
    }

    // --- ricerca ---------------------------------------------------------------------

    private lateinit var searchBar: LinearLayout
    private lateinit var searchField: android.widget.EditText
    private lateinit var searchCount: TextView
    private var hits: List<com.marcosbox.boxshell.term.Terminal.Hit> = emptyList()
    private var hit = -1

    private fun buildSearch(): LinearLayout {
        searchField = android.widget.EditText(this).apply {
            hint = getString(R.string.search_text)
            setTextColor(fg); setHintTextColor(soft)
            textSize = 16f
            background = null
            setSingleLine(true)
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
            imeOptions = EditorInfo.IME_ACTION_SEARCH or EditorInfo.IME_FLAG_NO_EXTRACT_UI
            minHeight = ui.dp(48)
            layoutParams = ui.lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f, l = 12)
            setOnEditorActionListener { _, _, _ -> step(-1); true }
            addTextChangedListener(object : android.text.TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
                override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
                // Si parte dal risultato più recente, quello più in basso.
                override fun afterTextChanged(s: android.text.Editable?) { find(); hit = hits.size - 1; showHit() }
            })
        }
        searchCount = ui.text("", 14f, soft).apply { setPadding(ui.dp(8), 0, ui.dp(4), 0) }
        fun arrow(s: String, desc: Int, f: () -> Unit) = key(s, getString(desc), false, f).apply { layoutParams = ui.lp(ui.dp(48), ui.dp(48)) }
        return ui.row(searchField, searchCount, arrow("↑", R.string.search_up) { step(-1) }, arrow("↓", R.string.search_down) { step(1) },
            ui.icon(R.drawable.ic_close, R.string.close, fg) { closeSearch() }).apply { visibility = View.GONE; setBackgroundColor(mix(bg, fg, 16)) }
    }

    private fun find() { hits = Sessions.current?.terminal?.search(searchField.text.toString()) ?: emptyList() }

    private fun showHit() {
        val q = searchField.text.isNotEmpty()
        searchCount.text = if (!q) "" else if (hits.isEmpty()) getString(R.string.search_none) else "${hit + 1}/${hits.size}"
        term.showHits(hits, hit)
    }

    private fun step(d: Int) {
        // Nel frattempo può essere arrivato altro testo: si cerca di nuovo e si resta dove si era.
        val old = hits.getOrNull(hit)
        find()
        if (hits.isEmpty()) { hit = -1; showHit(); return }
        val at = if (old == null) -1 else hits.indexOfFirst { it.line1 == old.line1 && it.col1 == old.col1 }
        hit = if (at < 0) hits.size - 1 else (at + d + hits.size) % hits.size
        showHit()
    }

    override fun search() {
        searchBar.visibility = View.VISIBLE
        updateGuided()
        searchField.requestFocus()
        (getSystemService(INPUT_METHOD_SERVICE) as android.view.inputmethod.InputMethodManager).showSoftInput(searchField, 0)
    }

    private fun closeSearch() {
        searchBar.visibility = View.GONE
        searchField.setText("")
        hits = emptyList(); hit = -1
        term.showHits(hits, hit)
        term.toBottom()
        term.hideKeyboard()
        term.requestFocus()
        updateGuided()
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() { if (searchBar.visibility == View.VISIBLE) closeSearch() else if (guided.visibility == View.VISIBLE && guided.canGoBack) goBack() else if (android.os.SystemClock.uptimeMillis() < backUntil) Unit else @Suppress("DEPRECATION") super.onBackPressed() }

    // --- suoni dopo l'invio ----------------------------------------------------------------

    private val feedback by lazy { Feedback(this) }
    private var watch: Feedback.Watch? = null
    private var watched: TermSession? = null
    private var lastChange = 0L
    private val checkResult = Runnable { checkResult() }

    override fun entering() {
        val s = Sessions.current ?: return
        if (s.guidedOn && s.state == State.CONNECTED) s.terminal.guided()?.let { g ->
            val o = g.options.firstOrNull { it.key.equals(g.value, true) }
            if (o != null) { if (g.options != replayed) s.resume = emptyList(); s.trail.chosen(g.options, o, s.mainMenu) }
            else if (g.options.isEmpty()) s.trail.entered()
        }
        if (!Store.sounds || !s.guidedOn || s.state != State.CONNECTED) return
        lastChange = android.os.SystemClock.uptimeMillis()
        watch = Feedback.Watch(s.terminal.screenText(), lastChange)
        watched = s
        term.removeCallbacks(checkResult)
        term.postDelayed(checkResult, 100)
    }

    override fun bellRang() { if (watch != null && Sessions.current === watched) outcome(false) }

    private fun outcome(ok: Boolean) { watch = null; feedback.play(ok) }

    private fun checkResult() {
        val w = watch ?: return
        val s = watched
        if (s == null || Sessions.current !== s) { watch = null; return }
        val t = android.os.SystemClock.uptimeMillis()
        val r = w.result(s.terminal.screenText(), t - lastChange, t)
        if (r == null) term.postDelayed(checkResult, 100) else outcome(r)
    }

    override fun onDestroy() { super.onDestroy(); feedback.release() }

    private var compact = false

    /** Telefono in orizzontale con la tastiera aperta: lo spazio va al terminale, i tasti stanno su una riga sola. */
    private fun applyCompact() {
        topBar.visibility = if (compact || Store.fullscreen) View.GONE else View.VISIBLE
        showNet()
        keys.orientation = if (compact) LinearLayout.HORIZONTAL else LinearLayout.VERTICAL
        for (i in 0 until keys.childCount) {
            val row = keys.getChildAt(i) as LinearLayout
            row.layoutParams = if (compact) ui.lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f) else ui.lp()
            for (j in 0 until row.childCount) row.getChildAt(j).apply { layoutParams = ui.lp(0, ui.dp(if (compact) 36 else 44), 1f) }
        }
    }

    private fun mix(a: Int, b: Int, percent: Int): Int {
        fun m(s: Int) = (((a shr s) and 255) * (100 - percent) + ((b shr s) and 255) * percent) / 100 shl s
        return (0xFF shl 24) or m(16) or m(8) or m(0)
    }

    private fun askNotifications() {
        if (android.os.Build.VERSION.SDK_INT < 33 || Store.askedNotifications) return
        Store.askedNotifications = true
        requestPermissions(arrayOf("android.permission.POST_NOTIFICATIONS"), 1)
    }

    /** Codice letto con la fotocamera. Su Android 8 il risultato arriva prima di onStart, quando il terminale non ha ancora la sessione. */
    private var pendingCode: String? = null

    override fun onResume() {
        super.onResume()
        pendingCode?.let { pendingCode = null; term.type(it); scanned(it, false) }
    }

    override fun onStart() { super.onStart(); Sessions.observe(refresh); applyFull(); update() }

    override fun onStop() {
        super.onStop()
        Sessions.unobserve(refresh)
        // Nessun disegno mentre la schermata non si vede; il testo continua ad arrivare nel terminale.
        term.session = null
        otherView.session = null
    }

    override fun onWindowFocusChanged(has: Boolean) {
        super.onWindowFocusChanged(has)
        // La tastiera lasciata aperta dalla schermata precedente si può chiudere solo ora.
        if (has) applyFull()
        if (has && (wasMenu || shownPrompt is Prompt.HostKey)) term.postDelayed({ if (wasMenu || shownPrompt is Prompt.HostKey) term.hideKeyboard() }, 250)
    }

    override fun onNewIntent(i: Intent?) { super.onNewIntent(i); update() }

    // --- stato --------------------------------------------------------------------

    private fun update() {
        val s = Sessions.current ?: Sessions.all.lastOrNull()?.also { Sessions.current = it }
        if (s == null) { finish(); return }
        if (term.session !== s && searchBar.visibility == View.VISIBLE) closeSearch()
        if (split && partner === s) {
            // La sessione scelta è già nell'altro riquadro: ci si sposta lì.
            partner = term.session?.takeIf { it in Sessions.all }
            term = otherView
            markPanes()
        }
        if (split) {
            partner = partner?.takeIf { it in Sessions.all && it !== s } ?: Sessions.all.lastOrNull { it !== s }
            val p = partner
            if (p == null) { setSplit(false); return }
            // Una sessione alla volta per vista: prima si libera quella che la mostrava.
            if (term.session === p) term.session = null
            if (otherView.session !== p) otherView.session = p
        }
        if (term.session !== s) { term.session = s; term.requestFocus() }
        buildTabs(s)
        buildStatus(s)
        showPrompt(s)
        updateGuided()
        // Appena collegati si può scrivere: la tastiera si apre una volta sola per sessione.
        if (s.state == State.CONNECTED && s.prompt == null && s.host.shell && !s.guidedOn && keyboardFor !== s) {
            keyboardFor = s
            term.post { if (hasWindowFocus()) term.showKeyboard() }
        }
    }

    private var keyboardFor: TermSession? = null

    private fun buildTabs(cur: TermSession) {
        tabs.removeAllViews()
        for (s in Sessions.all) {
            val on = s === cur
            val dot = View(this).apply {
                background = ui.shape(when {
                    s.prompt != null || s.state == State.CONNECTING || s.state == State.WAITING -> 0xFFF5A524.toInt()
                    s.state == State.CONNECTED -> ui.live
                    else -> 0xFFF2554F.toInt()
                }, 5)
                layoutParams = ui.lp(ui.dp(8), ui.dp(8), r = 8)
            }
            val name = ui.oneLine(ui.text(s.host.title.removePrefix("telnet://"), 15f, if (on) fg else soft, bold = on)).apply { maxWidth = ui.dp(180) }
            val stateName = getString(when (s.state) { State.CONNECTED -> R.string.st_connected; State.CLOSED -> R.string.st_closed; else -> R.string.st_connecting })
            val tab = ui.row(dot, name).apply {
                setPadding(ui.dp(14), 0, ui.dp(14), 0)
                background = ui.ripple(ui.shape(if (on) bg else 0, 10), 10)
                layoutParams = ui.lp(ViewGroup.LayoutParams.WRAP_CONTENT, ui.dp(44), r = 4)
                contentDescription = "${s.host.title}, $stateName"
                setOnClickListener { Sessions.current = s; update() }
            }
            tabs.addView(tab)
            if (on) currentTab = tab
            if (on && lastTab !== s) tab.addOnLayoutChangeListener(object : View.OnLayoutChangeListener {
                // La posizione della scheda si conosce solo dopo la disposizione.
                override fun onLayoutChange(v: View, l: Int, t: Int, r: Int, b: Int, ol: Int, ot: Int, or: Int, ob: Int) {
                    v.removeOnLayoutChangeListener(this)
                    tabScroll.post { tabScroll.scrollTo(l, 0) }
                }
            })
        }
        lastTab = cur
    }

    private var lastTab: TermSession? = null
    private var currentTab: View? = null

    private fun buildStatus(s: TermSession) {
        status.removeAllViews()
        val msg = when (s.state) {
            State.CONNECTED -> if (s.silent) getString(R.string.mosh_silent) else if (!Net.online && !s.host.local) getString(R.string.net_paused) else null
            State.CONNECTING -> if (s.prompt != null) null else getString(R.string.connecting_to, s.host.address)
            else -> s.reason
        }
        status.visibility = if (msg == null) View.GONE else View.VISIBLE
        if (msg == null) return
        status.addView(ui.text(msg, 14f, fg).apply { layoutParams = ui.lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f, t = 8, b = 8) })
        if (s.state == State.CONNECTED) return
        fun action(label: Int, f: () -> Unit) = status.addView(ui.text(getString(label), 15f, fg, bold = true).apply {
            gravity = Gravity.CENTER
            minHeight = ui.dp(48)
            setPadding(ui.dp(12), 0, ui.dp(12), 0)
            background = ui.ripple(null, 8)
            setOnClickListener { f() }
        })
        if (s.state != State.CONNECTING) action(R.string.reconnect) { s.connect() }
        action(if (s.state == State.CONNECTING) R.string.cancel else R.string.close) { Sessions.remove(s) }
    }

    // --- vista guidata -------------------------------------------------------------

    private val guidedUpdate = Runnable { updateGuided() }

    /** I gestionali disegnano lo schermo a pezzi: si aspetta che si fermi prima di interpretarlo. */
    override fun screenDrawn() {
        lastChange = android.os.SystemClock.uptimeMillis()
        val v = guided
        v.removeCallbacks(guidedUpdate)
        v.postDelayed(guidedUpdate, 90)
    }

    private fun updateGuided() {
        val s = Sessions.current
        // In attesa della linea resta in vista l'ultima schermata.
        if (s != null && s === guidedFor && s.guidedOn && s.connectedOnce && s.prompt == null && searchBar.visibility != View.VISIBLE &&
            (s.state == State.WAITING || s.state == State.CONNECTING || (s.state == State.CONNECTED && !s.fresh))) return
        val screen = if (s != null && s.guidedOn && s.state == State.CONNECTED && s.prompt == null && searchBar.visibility != View.VISIBLE) s.terminal.guided() else null
        guidedFor = if (screen != null) s else null
        val live = s != null && s.state == State.CONNECTED && s.fresh
        // In un menu si sceglie con i pulsanti o con i tasti fisici: la tastiera coprirebbe le voci.
        val menu = screen != null && screen.options.isNotEmpty()
        if (menu && !wasMenu) term.hideKeyboard()
        wasMenu = menu
        if (menu && live && s != null && s.mainMenu == null) s.mainMenu = screen!!.options
        guided.canGoBack = screen != null && s?.mainMenu != null && s.mainMenu != screen.options
        if (screen != null) guided.show(screen) else guided.forget()
        if (live && s != null && s.guidedOn && searchBar.visibility != View.VISIBLE) {
            s.trail.seen(screen?.options?.takeIf { it.isNotEmpty() })
            if (screen != null) resume(s, screen)
        }
        guided.visibility = if (screen != null) View.VISIBLE else View.GONE
        modeButton.visibility = if (s != null && (s.host.guided || s.host.telnet)) View.VISIBLE else View.GONE
        // Nella vista guidata la tastiera si apre toccando il campo.
        keyboardButton.visibility = if (screen != null) View.GONE else View.VISIBLE
        val on = s?.guidedOn == true
        modeButton.setImageResource(if (on) R.drawable.ic_terminal else R.drawable.ic_grid)
        modeButton.contentDescription = getString(if (on) R.string.terminal_view else R.string.guided_view)
    }

    private fun toggleGuided() {
        val s = Sessions.current ?: return
        // Da qui si cambia solo questo host; chi riaccende la vista guidata lascia anche quella classica.
        s.host.guided = !s.guidedOn
        if (s.host.guided) Store.classic = false
        Store.host(s.host.id)?.let { it.guided = s.host.guided; Store.putHost(it) }
        updateGuided()
    }

    /** Menu a cui l'app ha appena risposto da sola. */
    private var replayed: List<GuidedScreen.Option>? = null

    /** Dopo una caduta di linea ripete le scelte dei menu fino alla schermata in cui si era. */
    private fun resume(s: TermSession, screen: GuidedScreen) {
        val next = s.resume.firstOrNull() ?: return
        if (System.currentTimeMillis() - s.connectedAt > 300_000) { s.resume = emptyList(); return }
        if (screen.options != next.menu || screen.value.isNotEmpty()) return
        val wait = busyUntil - android.os.SystemClock.uptimeMillis()
        if (wait > 0) { guided.removeCallbacks(guidedUpdate); guided.postDelayed(guidedUpdate, wait + 20); return }
        s.resume = s.resume.drop(1)
        replayed = next.menu
        send(s, screen, next.choice)
        if (s.resume.isEmpty()) ui.toast(R.string.resumed)
    }

    /** Sessione mostrata adesso nella vista guidata. */
    private var guidedFor: TermSession? = null
    private var wasMenu = false
    /** Fino ad allora un'altra pressione di Indietro è di troppo: non deve chiudere la schermata. */
    private var backUntil = 0L
    private var busyUntil = 0L

    /** Torna alla schermata precedente del gestionale. */
    private fun goBack(clean: Boolean = false) {
        val s = Sessions.current ?: return
        val now = android.os.SystemClock.uptimeMillis()
        val screen = s.terminal.guided()
        backUntil = now + 1500
        if (now < busyUntil || screen == null || s.state != State.CONNECTED) return
        busyUntil = now + 700
        val how = if (s.host.backKey == Host.BACK_AUTO) ScreenReader.back(screen) else s.host.backKey
        val k = Key.entries.firstOrNull { it.name == how }
        // Quello che era già scritto si mescolerebbe alla scelta.
        if (k == null || clean) repeat(screen.value.length) { term.press(Key.BACKSPACE) }
        if (k != null) term.press(k) else {
            term.type(how)
            when (s.host.menuEnter) {
                Host.ENTER_ALWAYS -> term.press(Key.ENTER)
                Host.ENTER_AUTO -> term.postDelayed({
                    val after = s.terminal.guided()
                    if (Sessions.current === s && after != null && after == screen.copy(value = how)) term.press(Key.ENTER)
                }, 450)
            }
        }
        term.postDelayed({
            // Nulla si è mosso: forse questo gestionale usa un altro tasto, ma può anche essere una pressione di troppo.
            // Si avvisa e basta; la scelta si apre solo tenendo premuto «Indietro».
            // Il campo non conta: alcuni programmi ci scrivono il tasto che non hanno capito.
            if (!isFinishing && Sessions.current === s && s.state == State.CONNECTED && s.terminal.guided()?.copy(value = "") == screen.copy(value = "")) {
                if (!s.backWorked && s.host.backKey == Host.BACK_AUTO && now > hintAt + 10_000) { hintAt = now; android.widget.Toast.makeText(this, R.string.back_nothing, android.widget.Toast.LENGTH_LONG).show() }
            } else s.backWorked = true
        }, 2000)
    }

    private var hintAt = -10_000L

    private fun askBackKey(s: TermSession) {
        val l = backKeys(this).drop(1)
        AlertDialog.Builder(this).setTitle(R.string.back_ask)
            .setSingleChoiceItems(l.map { it.second }.toTypedArray(), l.indexOfFirst { it.first == s.host.backKey }) { d, i ->
                d.dismiss()
                s.host.backKey = l[i].first
                Store.host(s.host.id)?.let { it.backKey = l[i].first; Store.putHost(it) }
                busyUntil = 0
                goBack(true)
            }.setNegativeButton(R.string.cancel, null).show()
    }

    private val guidedActions = object : GuidedView.Actions {
        override fun key(k: Key) = term.press(k)
        override fun openKeyboard() = term.showKeyboard()
        override fun back() = goBack()
        override fun backLong() { Sessions.current?.let { askBackKey(it) } }
        override fun edit(o: GuidedScreen.Option) = editEntry(o)

        override fun choose(o: GuidedScreen.Option) {
            val s = Sessions.current ?: return
            val before = s.terminal.guided() ?: return
            val now = android.os.SystemClock.uptimeMillis()
            // Un doppio tocco non deve finire nella schermata successiva; e la voce dev'essere ancora sullo schermo.
            if (now < busyUntil || s.state != State.CONNECTED || o !in before.options || before.value.isNotEmpty()) return
            s.resume = emptyList()
            send(s, before, o)
        }
    }

    /** Scrive la scelta e, se serve, Invio. */
    private fun send(s: TermSession, before: GuidedScreen, o: GuidedScreen.Option) {
        busyUntil = android.os.SystemClock.uptimeMillis() + 700
        s.trail.chosen(before.options, o, s.mainMenu)
        term.type(o.key)
        when (s.host.menuEnter) {
            Host.ENTER_ALWAYS -> term.press(Key.ENTER)
            // Automatico: se dopo un attimo il menu è ancora lì con la scelta scritta, il gestionale aspetta Invio.
            Host.ENTER_AUTO -> term.postDelayed({
                val after = s.terminal.guided()
                if (Sessions.current === s && after != null && after == before.copy(value = o.key)) term.press(Key.ENTER)
            }, 450)
        }
    }

    // --- domande durante la connessione ------------------------------------------------

    private fun showPrompt(s: TermSession) {
        val p = s.prompt
        if (p === shownPrompt) return
        shownPrompt = p
        promptLayer.removeAllViews()
        promptLayer.visibility = if (p == null) View.GONE else View.VISIBLE
        if (p == null) { if (s.state == State.CONNECTED) term.requestFocus(); return }
        promptLayer.setBackgroundColor(0x99000000.toInt())
        val card = when (p) {
            is Prompt.HostKey -> { term.hideKeyboard(); hostKeyCard(p) }
            is Prompt.Questions -> questionsCard(p)
        }
        card.background = ui.shape(ui.surface, 16)
        card.setPadding(ui.dp(20), ui.dp(20), ui.dp(20), ui.dp(16))
        val scroll = ScrollView(this).apply { addView(card) }
        promptLayer.addView(scroll, FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM).apply { setMargins(ui.dp(12), ui.dp(12), ui.dp(12), ui.dp(12)) })
    }

    private fun buttons(ok: Int, cancel: Int, danger: Boolean, onOk: () -> Unit, onCancel: () -> Unit): View = ui.row(
        ui.button(getString(cancel)) { onCancel() }.apply { layoutParams = ui.lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f, r = 8) },
        ui.button(getString(ok), primary = true, color = if (danger) ui.danger else ui.accent) { onOk() }
            .apply { layoutParams = ui.lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f) },
    ).apply { layoutParams = ui.lp(t = 20) }

    private fun hostKeyCard(p: Prompt.HostKey): LinearLayout {
        val changed = p.old != null
        val c = ui.column(
            ui.text(getString(if (changed) R.string.key_changed_title else R.string.key_new_title), 20f, if (changed) ui.danger else ui.ink, bold = true),
            ui.text(getString(if (changed) R.string.key_changed_text else R.string.key_new_text, p.host), 15f).apply { layoutParams = ui.lp(t = 8) },
            ui.text(p.type, 14f, ui.muted).apply { layoutParams = ui.lp(t = 16) },
            ui.text(p.fingerprint, 14f, mono = true).apply { setTextIsSelectable(true) },
        )
        if (changed) {
            c.addView(ui.text(getString(R.string.key_old), 14f, ui.muted).apply { layoutParams = ui.lp(t = 12) })
            c.addView(ui.text(p.old ?: "", 14f, mono = true).apply { setTextIsSelectable(true) })
        }
        c.addView(buttons(if (changed) R.string.key_replace else R.string.key_trust, R.string.disconnect, changed,
            { p.answer.complete(true) }, { p.answer.complete(false) }))
        return c
    }

    private fun questionsCard(p: Prompt.Questions): LinearLayout {
        val c = ui.column(ui.text(p.title, 18f, bold = true))
        if (p.note.isNotBlank()) c.addView(ui.text(p.note, 15f, ui.muted).apply { layoutParams = ui.lp(t = 6) })
        val fields = p.prompts.mapIndexed { i, q ->
            val type = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS or
                if (p.echo.getOrElse(i) { false }) InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD else InputType.TYPE_TEXT_VARIATION_PASSWORD
            ui.field(q.trim(), "", type).also { f ->
                if (q.isBlank()) { f.view.getChildAt(0).visibility = View.GONE; f.edit.contentDescription = p.title }
                c.addView(f.view)
            }
        }
        fun submit() { p.answer.complete(fields.map { it.value }) }
        fields.lastOrNull()?.edit?.apply {
            imeOptions = EditorInfo.IME_ACTION_GO
            setOnEditorActionListener { _, _, _ -> submit(); true }
        }
        c.addView(buttons(R.string.connect, R.string.cancel, false, { submit() }, { p.answer.complete(null) }))
        fields.firstOrNull()?.edit?.let { e -> e.post {
            e.requestFocus()
            (getSystemService(INPUT_METHOD_SERVICE) as android.view.inputmethod.InputMethodManager).showSoftInput(e, 0)
        } }
        return c
    }

    // --- barra dei tasti ---------------------------------------------------------------

    private fun key(label: String, desc: String, repeat: Boolean = false, f: () -> Unit): TextView = ui.text(label, if (label.length == 1) 19f else 14f, fg).apply {
        gravity = Gravity.CENTER
        contentDescription = desc
        background = ui.ripple(null, 6)
        isClickable = true
        layoutParams = ui.lp(0, ui.dp(44), 1f)
        setOnClickListener { performHapticFeedback(android.view.HapticFeedbackConstants.KEYBOARD_TAP); f() }
        if (repeat) autoRepeat(this, f)
    }

    /** Tenendo premuto il tasto l'azione si ripete, come su una tastiera vera. */
    @SuppressLint("ClickableViewAccessibility")
    private fun autoRepeat(v: View, f: () -> Unit) {
        val again = object : Runnable { override fun run() { f(); v.postDelayed(this, 50) } }
        v.setOnLongClickListener { again.run(); true }
        v.setOnTouchListener { _, e ->
            if (e.actionMasked == MotionEvent.ACTION_UP || e.actionMasked == MotionEvent.ACTION_CANCEL) v.removeCallbacks(again)
            false
        }
    }

    private fun buildKeys(): LinearLayout {
        fun k(label: String, key: Key, desc: String = label, repeat: Boolean = false) = key(label, desc, repeat) { term.press(key) }
        fun c(s: String) = key(s, s) { term.type(s) }
        ctrlKey = key("Ctrl", "Control") { term.ctrl = if (term.ctrl == 0) 1 else if (term.ctrl == 1) 2 else 0; modifiersChanged() }
        altKey = key("Alt", "Alt") { term.alt = if (term.alt == 0) 1 else if (term.alt == 1) 2 else 0; modifiersChanged() }
        return ui.column(
            ui.row(k("Esc", Key.ESC), c("/"), c("|"), k("Home", Key.HOME), k("↑", Key.UP, getString(R.string.up), true), k("End", Key.END), k("PgUp", Key.PGUP, "Page Up", true)),
            ui.row(k("Tab", Key.TAB), ctrlKey, altKey, k("←", Key.LEFT, getString(R.string.left), true), k("↓", Key.DOWN, getString(R.string.down), true),
                k("→", Key.RIGHT, getString(R.string.right), true), k("PgDn", Key.PGDN, "Page Down", true)),
        ).apply { setPadding(ui.dp(4), 0, ui.dp(4), 0) }
    }

    private fun buildFunctionKeys(): View {
        val r = ui.row()
        val f = Key.values().filter { it.name.length in 2..3 && it.name[0] == 'F' && it.name[1].isDigit() }
        fun add(label: String, desc: String = label, a: () -> Unit) = r.addView(key(label, desc, false, a).apply { layoutParams = ui.lp(ui.dp(48), ui.dp(44)) })
        for (s in listOf("-", "_", "~", "\\", "*", "&", "$", "#", "{", "}", "[", "]", "<", ">")) add(s) { term.type(s) }
        add("Ins", "Insert") { term.press(Key.INSERT) }
        add("Del", "Delete") { term.press(Key.DELETE) }
        for (k in f) add(k.name) { term.press(k) }
        return HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = false; visibility = View.GONE; addView(r) }
    }

    override fun modifiersChanged() {
        fun show(v: TextView, state: Int) {
            v.background = ui.ripple(if (state == 0) null else ui.shape(if (state == 2) fg else mix(bg, fg, 30), 6), 6)
            v.setTextColor(if (state == 2) bg else fg)
            v.isSelected = state != 0
        }
        show(ctrlKey, term.ctrl)
        show(altKey, term.alt)
    }

    // --- menu -----------------------------------------------------------------------------

    private fun showMenu(anchor: View) {
        val s = Sessions.current ?: return
        val m = PopupMenu(this, anchor)
        fun item(label: Int, f: () -> Unit) = m.menu.add(label).setOnMenuItemClickListener { f(); true }
        item(R.string.paste) { paste() }
        item(R.string.search) { search() }
        item(R.string.full_enter) { setFull(true) }
        item(R.string.snippets) { pickSnippet() }
        if (s.host.overSsh && s.state == State.CONNECTED) item(R.string.files) { startActivity(Intent(this, FilesActivity::class.java)) }
        item(R.string.disconnect) { Sessions.remove(s) }
        item(R.string.reconnect) { s.connect() }
        if (ScanActivity.available(this)) item(R.string.scan_code) { @Suppress("DEPRECATION") startActivityForResult(Intent(this, ScanActivity::class.java), 1) }
        if (Codes.recent.isNotEmpty()) item(R.string.recent_codes) { recentCodes() }
        if (split || wide() && Sessions.all.size > 1) item(if (split) R.string.split_off else R.string.split_on) { setSplit(!split) }
        item(R.string.save_text) { saveText(s) }
        item(R.string.duplicate) { Sessions.open(s.host); update() }
        item(if (functionKeys.visibility == View.VISIBLE) R.string.hide_function_keys else R.string.show_function_keys) {
            functionKeys.visibility = if (functionKeys.visibility == View.VISIBLE) View.GONE else View.VISIBLE
        }
        item(if (keys.visibility == View.VISIBLE) R.string.hide_keys else R.string.show_keys) {
            Store.keyBar = keys.visibility != View.VISIBLE
            keys.visibility = if (Store.keyBar) View.VISIBLE else View.GONE
        }
        item(R.string.clear_history) { s.terminal.clearHistory(); term.toBottom(); term.invalidate() }
        m.show()
    }

    private fun pickSnippet() {
        val l = Store.snippets().filter { it.hostId.isEmpty() || it.hostId == Sessions.current?.host?.id }
        if (l.isEmpty()) { startActivity(Intent(this, CommandsActivity::class.java)); ui.toast(R.string.no_snippets); return }
        AlertDialog.Builder(this).setTitle(R.string.snippets)
            .setItems(l.map { it.title }.toTypedArray()) { _, i -> run(l[i]) }
            .setNegativeButton(R.string.cancel, null).show()
    }

    /** Valori scritti l'ultima volta nei campi dei comandi. */
    private val lastValues = HashMap<String, String>()

    private fun run(s: com.marcosbox.boxshell.data.Snippet) {
        val session = Sessions.current ?: return
        fun send(text: String) = session.write((text + "\n").replace('\n', '\r').toByteArray())
        if (s.fields.isEmpty()) { send(s.text); return }
        val inputs = s.fields.associateWith { ui.field(it, lastValues[it] ?: "", InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS or InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD, mono = true) }
        ui.form(R.string.snippet_run, ui.column(ui.text(s.text, 14f, ui.muted, mono = true), *inputs.values.map { it.view }.toTypedArray()), R.string.run) {
            val v = inputs.mapValues { it.value.value }
            lastValues.putAll(v)
            send(s.fill(v))
            true
        }
    }

    override fun paste() {
        val t = ui.clipboard()
        if (t.isNullOrEmpty()) { ui.toast(R.string.clipboard_empty); return }
        val s = Sessions.current ?: return
        val go = { term.toBottom(); s.write(Keys.paste(t, s.terminal.bracketedPaste)) }
        // Senza incolla protetto ogni riga verrebbe eseguita subito dalla shell.
        if (!s.terminal.bracketedPaste && t.trimEnd('\n', '\r').contains('\n'))
            ui.confirm(getString(R.string.paste_lines_title), getString(R.string.paste_lines_text, t.trimEnd().lines().size), R.string.paste) { go() }
        else go()
    }

    override fun copy(text: String) = ui.copy(text)

    override fun openLink(url: String) {
        ui.confirm(getString(R.string.open_link), url, R.string.open) {
            try { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addCategory(Intent.CATEGORY_BROWSABLE)) }
            catch (e: android.content.ActivityNotFoundException) { ui.toast(R.string.no_browser) }
        }
    }

    override fun fontChanged(sp: Float) { Store.fontSize = sp }
}

/** Modi di tornare indietro fra cui scegliere, con il loro nome. */
internal fun backKeys(c: android.content.Context): List<Pair<String, String>> {
    val enter = c.getString(R.string.enter)
    return listOf(Host.BACK_AUTO to c.getString(R.string.automatic), Key.ESC.name to "Esc") +
        listOf("F1", "F2", "F3", "F4", "F10", "F12").map { it to it } +
        listOf("0", "9", "99").map { it to "$it + $enter" } + (Key.ENTER.name to enter)
}
