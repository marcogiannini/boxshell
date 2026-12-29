package com.marcosbox.boxshell.ui

import android.annotation.SuppressLint
import android.graphics.Typeface
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.text.TextPaint
import android.util.TypedValue
import com.marcosbox.boxshell.R
import com.marcosbox.boxshell.data.Store
import com.marcosbox.boxshell.term.GuidedScreen
import com.marcosbox.boxshell.term.Key
import com.marcosbox.boxshell.term.ScreenReader

/**
 * Vista guidata: mostra la schermata del gestionale con pulsanti e campi.
 * Non prende mai il fuoco: tasti fisici e lettore di codici scrivono sempre nel terminale che sta sotto.
 */
@SuppressLint("ViewConstructor")
class GuidedView(private val ui: Ui, private val on: Actions) : LinearLayout(ui.a) {
    interface Actions {
        fun choose(o: GuidedScreen.Option)
        fun key(k: Key)
        fun openKeyboard()
        fun back()
        /** Pressione lunga: nome e icona della voce. */
        fun edit(o: GuidedScreen.Option)
    }

    private val body = ui.column()
    private val scroll = ScrollView(ui.a)
    private val label = ui.text("", 15f, ui.muted, bold = true)
    private val value = ui.text("", VALUE, mono = true)
    private val field = ui.column(label, value)
    private val keys = ui.row()
    private var shown: GuidedScreen? = null
    /** Ingrandimento di pulsanti e testi. */
    private val k = if (Store.bigButtons) 1.3f else 1f
    private fun big(dp: Int) = ui.dp((dp * k).toInt())
    /** Quanto i testi sono già ingranditi da Android e dalle impostazioni dell'app. */
    private val scale = resources.configuration.fontScale
    /** Esc e Invio stanno accanto al campo: oltre una certa misura gli toglierebbero il posto. */
    private val buttonSp = minOf(16f * k, maxOf(16f, 24f / scale))
    private val bold = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
    private val back = ui.button(ui.a.getString(R.string.back), color = ui.ink) { on.back() }.apply {
        val arrow = ui.a.getDrawable(R.drawable.ic_back)!!.mutate()
        arrow.setTint(ui.accent)
        arrow.setBounds(0, 0, ui.dp(22), ui.dp(22))
        setCompoundDrawablesRelative(arrow, null, null, null)
        compoundDrawablePadding = ui.dp(8)
        gravity = Gravity.START or Gravity.CENTER_VERTICAL
        minHeight = big(52)
        textSize = 17f * k
        visibility = View.GONE
    }

    /** Fuori dal menu principale in cima compare «Indietro», che resta fermo mentre il resto scorre. */
    var canGoBack: Boolean
        get() = back.visibility == View.VISIBLE
        set(v) { back.visibility = if (v) View.VISIBLE else View.GONE }

    /** In alto a destra c'è il pulsante per uscire dal tutto schermo: titolo e «Indietro» gli lasciano il posto. */
    var cornerBusy = false
        set(v) {
            if (field == v) return
            field = v
            back.layoutParams = ui.lp(l = 12, t = 12, r = if (v) 60 else 12)
            rebuild()
        }

    init {
        orientation = VERTICAL
        setBackgroundColor(ui.bg)
        isClickable = true // i tocchi non devono arrivare al terminale coperto
        descendantFocusability = ViewGroup.FOCUS_BLOCK_DESCENDANTS
        body.setPadding(ui.dp(12), ui.dp(12), ui.dp(12), ui.dp(12))
        scroll.addView(body)
        addView(back, ui.lp(l = 12, t = 12, r = 12))
        addView(scroll, ui.lp(h = 0, weight = 1f))

        field.apply {
            background = ui.ripple(ui.shape(ui.surface, 12).also { it.setStroke(ui.dp(2), ui.accent) })
            setPadding(ui.dp(14), ui.dp(8), ui.dp(14), ui.dp(8))
            minimumHeight = big(60)
            setOnClickListener { on.openKeyboard() }
        }
        val enter = ui.button(ui.a.getString(R.string.enter), primary = true) { on.key(Key.ENTER) }.apply { minHeight = big(60); textSize = buttonSp; setPadding(ui.dp(14), 0, ui.dp(14), 0) }
        val esc = ui.button("Esc", color = ui.ink) { on.key(Key.ESC) }.apply { minHeight = big(60); textSize = buttonSp; setPadding(ui.dp(14), 0, ui.dp(14), 0) }
        val bottom = ui.column(
            keys,
            ui.row(
                esc.apply { layoutParams = ui.lp(ViewGroup.LayoutParams.WRAP_CONTENT, r = 8) },
                field.apply { layoutParams = ui.lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f, r = 8) },
                enter.apply { layoutParams = ui.lp(ViewGroup.LayoutParams.WRAP_CONTENT) },
            ),
        ).apply { setPadding(ui.dp(12), ui.dp(8), ui.dp(12), ui.dp(12)); setBackgroundColor(ui.bg) }
        addView(View(ui.a).apply { setBackgroundColor(ui.line) }, ui.lp(h = 1))
        addView(bottom)
    }

    fun show(s: GuidedScreen) {
        val old = shown
        if (s == old) return
        shown = s
        showValue(s)
        // Mentre si scrive cambia solo il valore: il resto non va ricostruito.
        if (old != null && old.copy(value = s.value, prompt = s.prompt) == s) return
        build(s)
        if (old?.title != s.title || old.options != s.options) scroll.scrollTo(0, 0)
    }

    fun forget() { shown = null }

    /** Ridisegna dopo un cambio di nome o icona. */
    fun rebuild() { shown?.let { build(it) } }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        // Colonne e tabelle dipendono dalla larghezza.
        if (w != oldw) post { shown?.let { showValue(it); build(it) } }
    }

    /** Larghezza in pixel di un testo in grassetto, con la misura in sp dei testi dell'app. */
    private fun measure(s: String, sp: Float, face: Typeface): Float =
        TextPaint().apply { typeface = face; textSize = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, sp, resources.displayMetrics) }.measureText(s)

    private fun showValue(s: GuidedScreen) {
        label.text = if (s.prompt.isEmpty()) ui.a.getString(R.string.type_here) else ScreenReader.readable(s.prompt)
        val secret = Regex("(?i)passw|\\bpin\\b|\\bpwd\\b").containsMatchIn(s.prompt)
        // Il server non rimanda indietro le password: senza questo avviso il campo sembrerebbe bloccato.
        value.typeface = if (secret && s.value.isEmpty()) Typeface.DEFAULT else bold
        // Un codice a barre lungo si rimpicciolisce invece di andare a capo.
        val room = (field.width - field.paddingLeft - field.paddingRight) * 0.96f
        val need = measure(s.value + "▏", VALUE, bold)
        // In pixel: da Android 14 le misure in sp non crescono tutte in proporzione.
        val full = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, if (secret && s.value.isEmpty()) 16f else VALUE, resources.displayMetrics)
        value.setTextSize(TypedValue.COMPLEX_UNIT_PX, if (room <= 0 || need <= room) full else maxOf(full * room / need, ui.fixedPx(11f)))
        value.setTextColor(if (secret && s.value.isEmpty()) ui.muted else ui.ink)
        value.text = if (secret && s.value.isEmpty()) ui.a.getString(R.string.hidden_typing) else s.value + "▏"
        field.contentDescription = "${label.text}: ${s.value}"
    }

    private fun build(s: GuidedScreen) {
        body.removeAllViews()
        if (s.title.isNotEmpty()) body.addView(ui.text(s.title, 22f, bold = true).apply { layoutParams = ui.lp(l = 4, t = 4, r = if (cornerBusy && !canGoBack) 52 else 4, b = 12) })
        if (s.lines.isNotEmpty()) body.addView(details(s.lines))
        if (s.options.isNotEmpty()) {
            // Più colonne solo se nessuna parola si spezza e ogni voce sta in due righe.
            val face = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            val names = s.options.map { name(it) }
            val word = names.flatMap { it.split(' ') }.maxOf { measure(it, OPTION * k, face) }
            val whole = names.maxOf { measure(it, OPTION * k, face) }
            fun fits(n: Int): Boolean { val w = (room() - ui.dp(8) * (n - 1)) / n - ui.dp(30); return word <= w && whole <= w * 1.7f }
            val cols = if (room() >= big(560) && fits(3)) 3 else if (fits(2)) 2 else 1
            for (group in s.options.chunked(cols)) {
                val row = LinearLayout(ui.a)
                // Una voce rimasta sola occupa tutta la riga.
                val n = if (group.size == 1) 1 else cols
                for (i in 0 until n) {
                    val o = group.getOrNull(i)
                    val v = if (o != null) tile(o, n == 1) else View(ui.a)
                    // Le mattonelle della stessa riga restano alte uguali anche se un'etichetta va a capo.
                    row.addView(v, ui.lp(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f, r = if (i < n - 1) 8 else 0))
                }
                body.addView(row, ui.lp(b = 8))
            }
        }
        keys.removeAllViews()
        keys.setPadding(0, 0, 0, if (s.functionKeys.isEmpty()) 0 else ui.dp(8))
        val last = s.functionKeys.take(4).lastOrNull()
        for (k in s.functionKeys.take(4)) keys.addView(ui.button(k.key + "  " + ScreenReader.readable(k.label), color = ui.ink) { on.key(Key.valueOf(k.key)) }.apply {
            setPadding(ui.dp(6), ui.dp(8), ui.dp(6), ui.dp(8))
            layoutParams = ui.lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f, r = if (k === last) 0 else 8)
        })
    }

    /** Larghezza utile della pagina. */
    private fun room() = (if (width > 0) width else resources.displayMetrics.widthPixels) - ui.dp(24)

    private fun name(o: GuidedScreen.Option) = Store.entry(o.label)?.name?.ifBlank { null } ?: ScreenReader.readable(o.label)

    /** [wide]: occupa tutta la riga, quindi numero e testo stanno affiancati e nello schermo entrano più voci. */
    private fun tile(o: GuidedScreen.Option, wide: Boolean): View {
        val badge = ui.text(o.key, OPTION * k, ui.accent, bold = true)
        val own = Store.entry(o.label)
        val icon = if (own == null || own.icon.isEmpty()) iconFor(o.label) else CHOICES.firstOrNull { it.first == own.icon }?.second ?: 0
        val label = name(o)
        val name = ui.text(label, OPTION * k, bold = true).apply { maxLines = 3; layoutParams = if (wide) ui.lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f, l = 12, r = 8) else ui.lp(t = 6) }
        val top = ui.row(badge.apply { layoutParams = if (wide) ui.lp(ViewGroup.LayoutParams.WRAP_CONTENT) else ui.lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f) })
        if (wide) top.addView(name)
        if (icon != 0) top.addView(ImageView(ui.a).apply {
            setImageResource(icon)
            imageTintList = android.content.res.ColorStateList.valueOf(ui.muted)
            layoutParams = ui.lp(big(24), big(24))
        })
        return (if (wide) top else ui.column(top, name)).apply {
            background = ui.ripple(ui.shape(ui.surface, 12, ui.line))
            setPadding(ui.dp(14), ui.dp(12), ui.dp(14), ui.dp(12))
            minimumHeight = big(if (wide) 56 else 80)
            contentDescription = "${o.key}, $label"
            setOnLongClickListener { on.edit(o); true }
            setOnClickListener { performHapticFeedback(android.view.HapticFeedbackConstants.KEYBOARD_TAP); on.choose(o) }
        }
    }

    private fun details(lines: List<GuidedScreen.Line>): View {
        val card = ui.card()
        val free = lines.filter { it.label.isEmpty() }.map { it.text }
        // Spazi doppi o cornici: è una tabella e serve la larghezza fissa. Il resto è una frase e si legge meglio come tale.
        val table = free.any { TABLE.containsMatchIn(it) }
        // La tabella è grande quanto permette la riga più lunga, ma mai più piccola del terminale.
        val longest = measure(free.maxByOrNull { it.length } ?: "", FREE, Typeface.MONOSPACE)
        val most = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, FREE, resources.displayMetrics)
        val cell = if (longest <= 0f) most else (most * minOf(1f, (room() - ui.dp(34)) / longest)).coerceAtLeast(minOf(most, ui.fixedPx(Store.fontSize)))
        for (l in lines) {
            val bad = ScreenReader.ERROR.containsMatchIn(l.label.ifEmpty { l.text })
            if (l.label.isEmpty() || bad) {
                val text = if (l.label.isEmpty()) l.text else l.label + ": " + l.text
                val mono = table && !bad
                card.addView(ui.text(if (bad) ScreenReader.readable(text) else text, FREE, if (bad) ui.danger else ui.ink, bold = !mono, mono = mono).apply {
                    if (mono) setTextSize(TypedValue.COMPLEX_UNIT_PX, cell)
                    layoutParams = ui.lp(t = 3, b = 3)
                })
            } else card.addView(ui.row(
                ui.text(ScreenReader.readable(l.label), 16f, ui.muted).apply { layoutParams = ui.lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 2f, r = 8) },
                ui.text(l.text, FREE, bold = true).apply { layoutParams = ui.lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 3f) },
            ).apply { setGravity(Gravity.TOP); layoutParams = ui.lp(t = 4, b = 4) })
        }
        return card
    }

    internal companion object {
        /** Misure in sp, prima dell'ingrandimento scelto nelle impostazioni. */
        private const val OPTION = 18f
        private const val FREE = 18f
        private const val VALUE = 22f
        private val TABLE = Regex("\\S\\s{2,}\\S|[─═│║|]")
        /** Vale la prima riga che corrisponde: prima le azioni, poi le cose su cui si agisce. */
        val ICONS = listOf(
            "esci|uscire|uscita$|fine|exit|quit|logout" to R.drawable.ic_close,
            "cerca|ricerc|interrog|search|query|find" to R.drawable.ic_m_search,
            "stamp|ristamp|print|etichett|label" to R.drawable.ic_m_print,
            "spost|trasfer|moviment|move|transfer" to R.drawable.ic_m_move,
            "inventar|cont[ae]\\b|contegg|count" to R.drawable.ic_m_list,
            "accett|ricev|entrat|arriv|receiv" to R.drawable.ic_m_inbox,
            "sped|consegn|ship|vettor|uscit" to R.drawable.ic_m_truck,
            "ubicaz|posizion|scaffal|location" to R.drawable.ic_m_pin,
            "deposit|warehouse" to R.drawable.ic_m_depot,
            "operator|utent|user|login" to R.drawable.ic_m_user,
            "magazz|giacen|stock|articol|prodott|contenitor|colli\\b|collo\\b|pallet|bancal|item" to R.drawable.ic_m_box,
            "util|impost|config|setup|setting" to R.drawable.ic_settings,
            "visualizz|consult|view|show" to R.drawable.ic_m_eye,
        ).map { Regex("(?i)\\b(?:" + it.first + ")") to it.second }
        /** Icone fra cui scegliere, con il nome che finisce nell'archivio. */
        val CHOICES = listOf("search" to R.drawable.ic_m_search, "box" to R.drawable.ic_m_box, "depot" to R.drawable.ic_m_depot, "pin" to R.drawable.ic_m_pin,
            "move" to R.drawable.ic_m_move, "truck" to R.drawable.ic_m_truck, "inbox" to R.drawable.ic_m_inbox, "list" to R.drawable.ic_m_list,
            "print" to R.drawable.ic_m_print, "eye" to R.drawable.ic_m_eye, "user" to R.drawable.ic_m_user, "settings" to R.drawable.ic_settings, "close" to R.drawable.ic_close, "none" to 0)
        fun iconFor(s: String): Int = ICONS.firstOrNull { it.first.containsMatchIn(s) }?.second ?: 0
    }
}
