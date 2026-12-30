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
        /** Pressione lunga su «Indietro»: scelta del tasto. */
        fun backLong()
        /** Pressione lunga: nome e icona della voce. */
        fun edit(o: GuidedScreen.Option)
    }

    private val body = ui.column()
    private val scroll = ScrollView(ui.a)
    private val label = ui.text("", 14f, ui.muted)
    private val value = ui.text("", 20f, mono = true)
    private val field = ui.column(label, value)
    private val keys = ui.row()
    private var shown: GuidedScreen? = null
    /** Ingrandimento di pulsanti e testi. */
    private val k = if (Store.bigButtons) 1.3f else 1f
    private fun big(dp: Int) = ui.dp((dp * k).toInt())
    private val back = ui.button(ui.a.getString(R.string.back), color = ui.ink) { on.back() }.apply {
        val arrow = ui.a.getDrawable(R.drawable.ic_back)!!.mutate()
        arrow.setTint(ui.accent)
        arrow.setBounds(0, 0, ui.dp(22), ui.dp(22))
        setCompoundDrawablesRelative(arrow, null, null, null)
        compoundDrawablePadding = ui.dp(8)
        gravity = Gravity.START or Gravity.CENTER_VERTICAL
        minHeight = big(52)
        textSize = 15f * k
        visibility = View.GONE
        setOnLongClickListener { on.backLong(); true }
    }

    /** Fuori dal menu principale in cima compare «Indietro», che resta fermo mentre il resto scorre. */
    var canGoBack: Boolean
        get() = back.visibility == View.VISIBLE
        set(v) { back.visibility = if (v) View.VISIBLE else View.GONE }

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
        val enter = ui.button(ui.a.getString(R.string.enter), primary = true) { on.key(Key.ENTER) }.apply { minHeight = big(60); textSize = 15f * k }
        val esc = ui.button("Esc", color = ui.ink) { on.key(Key.ESC) }.apply { minHeight = big(60); textSize = 15f * k }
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

    private fun showValue(s: GuidedScreen) {
        label.text = if (s.prompt.isEmpty()) ui.a.getString(R.string.type_here) else ScreenReader.readable(s.prompt)
        val secret = Regex("(?i)passw|\\bpin\\b|\\bpwd\\b").containsMatchIn(s.prompt)
        // Il server non rimanda indietro le password: senza questo avviso il campo sembrerebbe bloccato.
        value.typeface = if (secret && s.value.isEmpty()) Typeface.DEFAULT else Typeface.MONOSPACE
        value.textSize = if (secret && s.value.isEmpty()) 15f else 20f
        value.setTextColor(if (secret && s.value.isEmpty()) ui.muted else ui.ink)
        value.text = if (secret && s.value.isEmpty()) ui.a.getString(R.string.hidden_typing) else s.value + "▏"
        field.contentDescription = "${label.text}: ${s.value}"
    }

    private fun build(s: GuidedScreen) {
        body.removeAllViews()
        if (s.title.isNotEmpty()) body.addView(ui.text(s.title, 22f, bold = true).apply { layoutParams = ui.lp(l = 4, t = 4, r = 4, b = 12) })
        if (s.lines.isNotEmpty()) body.addView(details(s.lines))
        if (s.options.isNotEmpty()) {
            val width = (if (width > 0) width else resources.displayMetrics.widthPixels) - ui.dp(24)
            val cols = when {
                s.options.any { it.label.length > (22 / k).toInt() } -> 1
                width >= big(560) -> 3
                width >= big(270) -> 2
                else -> 1
            }
            for (group in s.options.chunked(cols)) {
                val row = LinearLayout(ui.a)
                // Una voce rimasta sola occupa tutta la riga.
                val n = if (group.size == 1) 1 else cols
                for (i in 0 until n) {
                    val o = group.getOrNull(i)
                    val v = if (o != null) tile(o) else View(ui.a)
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

    private fun tile(o: GuidedScreen.Option): View {
        val badge = ui.text(o.key, 17f * k, ui.accent, bold = true)
        val own = Store.entry(o.label)
        val icon = if (own == null || own.icon.isEmpty()) iconFor(o.label) else CHOICES.firstOrNull { it.first == own.icon }?.second ?: 0
        val label = own?.name?.ifBlank { null } ?: ScreenReader.readable(o.label)
        val top = ui.row(badge.apply { layoutParams = ui.lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f) })
        if (icon != 0) top.addView(ImageView(ui.a).apply {
            setImageResource(icon)
            imageTintList = android.content.res.ColorStateList.valueOf(ui.muted)
            layoutParams = ui.lp(big(24), big(24))
        })
        val name = ui.text(label, 17f * k, bold = true).apply { maxLines = 2; layoutParams = ui.lp(t = 6) }
        return ui.column(top, name).apply {
            background = ui.ripple(ui.shape(ui.surface, 12, ui.line))
            setPadding(ui.dp(14), ui.dp(12), ui.dp(14), ui.dp(12))
            minimumHeight = big(80)
            contentDescription = "${o.key}, $label"
            setOnLongClickListener { on.edit(o); true }
            setOnClickListener { performHapticFeedback(android.view.HapticFeedbackConstants.KEYBOARD_TAP); on.choose(o) }
        }
    }

    private fun details(lines: List<GuidedScreen.Line>): View {
        val card = ui.card()
        for (l in lines) {
            val bad = ScreenReader.ERROR.containsMatchIn(l.label.ifEmpty { l.text })
            if (l.label.isEmpty() || bad) {
                val text = if (l.label.isEmpty()) l.text else l.label + ": " + l.text
                // Il testo libero può essere una tabella: larghezza fissa e stessa misura del terminale.
                card.addView(ui.text(if (bad) ScreenReader.readable(text) else text, if (bad) 17f else Store.fontSize, if (bad) ui.danger else ui.ink, bold = bad, mono = !bad).apply { layoutParams = ui.lp(t = 3, b = 3) })
            } else card.addView(ui.row(
                ui.text(ScreenReader.readable(l.label), 14f, ui.muted).apply { layoutParams = ui.lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 2f, r = 8) },
                ui.text(l.text, 17f, bold = true).apply { layoutParams = ui.lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 3f) },
            ).apply { setGravity(Gravity.TOP); layoutParams = ui.lp(t = 4, b = 4) })
        }
        return card
    }

    internal companion object {
        /** Vale la prima riga che corrisponde: prima le azioni, poi le cose su cui si agisce. */
        val ICONS = listOf(
            "esci|uscire|uscita$|fine|exit|quit|logout" to R.drawable.ic_close,
            "cerca|ricerc|interrog|search|query|find" to R.drawable.ic_m_search,
            "stamp|ristamp|print|etichett|label" to R.drawable.ic_m_print,
            "spost|trasfer|moviment|move|transfer" to R.drawable.ic_m_move,
            "inventar|inventor|cont[ae]\\b|contegg|count" to R.drawable.ic_m_list,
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
