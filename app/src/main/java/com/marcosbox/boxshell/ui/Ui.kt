package com.marcosbox.boxshell.ui

import android.app.Activity
import android.app.AlertDialog
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.os.Build
import android.text.InputType
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import android.widget.EditText
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import com.marcosbox.boxshell.App
import com.marcosbox.boxshell.R

/** Mattoni dell'interfaccia: viste native, nessuna libreria grafica da caricare. */
class Ui(val a: Activity) {
    val bg = a.getColor(R.color.bg)
    val surface = a.getColor(R.color.surface)
    val ink = a.getColor(R.color.ink)
    val muted = a.getColor(R.color.muted)
    val accent = a.getColor(R.color.accent)
    val onAccent = a.getColor(R.color.on_accent)
    val line = a.getColor(R.color.line)
    val danger = a.getColor(R.color.danger)
    val live = a.getColor(R.color.live)

    fun dp(v: Int): Int = (v * a.resources.displayMetrics.density + 0.5f).toInt()

    fun column(vararg v: View): LinearLayout = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL; v.forEach { addView(it) } }
    fun row(vararg v: View): LinearLayout = LinearLayout(a).apply { setGravity(Gravity.CENTER_VERTICAL); v.forEach { addView(it) } }

    fun lp(w: Int = ViewGroup.LayoutParams.MATCH_PARENT, h: Int = ViewGroup.LayoutParams.WRAP_CONTENT, weight: Float = 0f,
           l: Int = 0, t: Int = 0, r: Int = 0, b: Int = 0) =
        LinearLayout.LayoutParams(w, h, weight).apply { setMargins(dp(l), dp(t), dp(r), dp(b)) }

    fun text(s: CharSequence, sp: Float = 16f, color: Int = ink, bold: Boolean = false, mono: Boolean = false): TextView = TextView(a).apply {
        text = s
        setTextSize(TypedValue.COMPLEX_UNIT_SP, sp)
        setTextColor(color)
        typeface = if (mono) Typeface.MONOSPACE else if (bold) Typeface.create("sans-serif-medium", Typeface.NORMAL) else Typeface.DEFAULT
    }

    /** Misura in pixel del testo del terminale: segue Android, non l'ingrandimento dell'app, così le colonne non cambiano. */
    fun fixedPx(sp: Float): Float = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, sp, App.instance.resources.displayMetrics)

    fun oneLine(t: TextView): TextView = t.apply { setSingleLine(true); ellipsize = TextUtils.TruncateAt.END }

    fun section(s: Int): TextView = text(a.getString(s), 14f, accent, bold = true).apply { layoutParams = lp(l = 4, t = 24, b = 8) }

    fun note(s: CharSequence): TextView = text(s, 14f, muted).apply { layoutParams = lp(l = 4, t = 4, r = 4, b = 8) }

    fun shape(color: Int, radius: Int = 12, stroke: Int = 0): GradientDrawable = GradientDrawable().apply {
        setColor(color)
        setCornerRadius(dp(radius).toFloat())
        if (stroke != 0) setStroke(maxOf(1, dp(1)), stroke)
    }

    fun ripple(content: GradientDrawable?, radius: Int = 12): RippleDrawable =
        RippleDrawable(ColorStateList.valueOf((ink and 0xFFFFFF) or 0x22000000), content, shape(-1, radius))

    fun card(vararg v: View): LinearLayout = column(*v).apply {
        background = shape(surface, 12, line)
        setPadding(dp(16), dp(14), dp(16), dp(14))
        layoutParams = lp(b = 8)
    }

    fun button(label: CharSequence, primary: Boolean = false, color: Int = accent, onClick: () -> Unit): TextView =
        text(label, 15f, if (primary) onAccent else color, bold = true).apply {
            gravity = Gravity.CENTER
            minHeight = dp(48)
            setPadding(dp(18), dp(10), dp(18), dp(10))
            background = ripple(if (primary) shape(color, 10) else shape(0, 10, line), 10)
            isClickable = true
            isFocusable = true
            setOnClickListener { onClick() }
        }

    fun icon(res: Int, description: Int, tint: Int = ink, onClick: () -> Unit): ImageButton = ImageButton(a).apply {
        setImageResource(res)
        imageTintList = ColorStateList.valueOf(tint)
        background = ripple(null, 24)
        contentDescription = a.getString(description)
        layoutParams = lp(dp(48), dp(48))
        setOnClickListener { onClick() }
    }

    /** Campo con etichetta sempre visibile sopra. */
    fun field(label: CharSequence, value: String, type: Int = InputType.TYPE_CLASS_TEXT, hint: String = "", lines: Int = 1, mono: Boolean = false): Field {
        val e = EditText(a).apply {
            inputType = if (lines > 1) type or InputType.TYPE_TEXT_FLAG_MULTI_LINE else type
            setText(value)
            this.hint = hint
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
            setTextColor(ink)
            setHintTextColor(muted)
            typeface = if (mono) Typeface.MONOSPACE else Typeface.DEFAULT
            background = shape(surface, 10, line)
            setPadding(dp(14), dp(12), dp(14), dp(12))
            minHeight = dp(48)
            if (lines > 1) { minLines = lines; gravity = Gravity.TOP } else setSingleLine(true)
            layoutParams = lp()
        }
        // Cambiare la riga singola azzera la trasformazione che nasconde le password: va reimpostata.
        if (type and InputType.TYPE_TEXT_VARIATION_PASSWORD != 0 && type and InputType.TYPE_MASK_CLASS == InputType.TYPE_CLASS_TEXT && type and InputType.TYPE_MASK_VARIATION == InputType.TYPE_TEXT_VARIATION_PASSWORD)
            e.transformationMethod = android.text.method.PasswordTransformationMethod.getInstance()
        val box = column(text(label, 14f, muted).apply { layoutParams = lp(l = 4, b = 4) }, e).apply { layoutParams = lp(t = 12) }
        return Field(box, e)
    }

    class Field(val view: LinearLayout, val edit: EditText) {
        val value: String get() = edit.text.toString()
        fun error(msg: String) { edit.error = msg; edit.requestFocus() }
    }

    fun toggle(label: Int, note: Int, on: Boolean, change: (Boolean) -> Unit): View {
        val sw = Switch(a).apply { isChecked = on; setOnCheckedChangeListener { _, v -> change(v) }; contentDescription = a.getString(label) }
        val texts = column(text(a.getString(label), 16f)).apply { layoutParams = lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f, r = 12) }
        if (note != 0) texts.addView(text(a.getString(note), 14f, muted))
        return row(texts, sw).apply { minimumHeight = dp(56); setPadding(dp(4), dp(6), dp(4), dp(6)); isClickable = true; setOnClickListener { sw.toggle() } }
    }

    /** Riga che apre un elenco di scelte. */
    fun choice(label: Int, options: List<Pair<String, String>>, selected: String, change: (String) -> Unit): View {
        var cur = selected
        val v = text("", 16f)
        fun show() { v.text = options.firstOrNull { it.first == cur }?.second ?: options.first().second }
        show()
        v.apply {
            background = ripple(shape(surface, 10, line), 10)
            setPadding(dp(14), dp(12), dp(14), dp(12))
            minHeight = dp(48)
            gravity = Gravity.CENTER_VERTICAL
            isFocusable = true
            setOnClickListener {
                AlertDialog.Builder(a).setTitle(label)
                    .setSingleChoiceItems(options.map { it.second }.toTypedArray(), options.indexOfFirst { it.first == cur }) { d, i ->
                        cur = options[i].first; show(); change(cur); d.dismiss()
                    }.setNegativeButton(R.string.cancel, null).show()
            }
        }
        return column(text(a.getString(label), 14f, muted).apply { layoutParams = lp(l = 4, b = 4) }, v).apply { layoutParams = lp(t = 12) }
    }

    fun header(title: CharSequence, vararg actions: View): LinearLayout = row().apply {
        setPadding(dp(4), dp(4), dp(4), dp(4))
        addView(icon(R.drawable.ic_back, R.string.back) { a.finish() })
        addView(oneLine(text(title, 20f, bold = true)).apply { layoutParams = lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f, l = 8) })
        actions.forEach { addView(it) }
    }

    /** Pagina con intestazione fissa e contenuto che scorre. Restituisce il contenitore da riempire. */
    fun page(header: View, vararg footer: View): LinearLayout {
        val body = column().apply { setPadding(dp(16), 0, dp(16), dp(24)) }
        val scroll = ScrollView(a).apply { addView(body); isFillViewport = true; clipToPadding = false }
        val root = column(header, scroll.apply { layoutParams = lp(h = 0, weight = 1f) }, *footer)
        root.setBackgroundColor(bg)
        setContent(root, bg)
        return body
    }

    /** Barre di Android nascoste: il loro posto non va lasciato libero. Alcune versioni lo riservano comunque. */
    var barsHidden = false

    /** Disegna da bordo a bordo su tutte le versioni di Android, tenendo conto di barre, tastiera e notch. */
    fun setContent(root: View, background: Int) {
        val w = a.window
        w.statusBarColor = 0
        w.navigationBarColor = 0
        var flags = View.SYSTEM_UI_FLAG_LAYOUT_STABLE or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
        if (isLight(background)) flags = flags or View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or 0x10 /* barra di navigazione chiara */
        w.decorView.systemUiVisibility = flags
        root.setOnApplyWindowInsetsListener { v, i ->
            var l = i.systemWindowInsetLeft; var t = i.systemWindowInsetTop; var r = i.systemWindowInsetRight; var b = i.systemWindowInsetBottom
            if (barsHidden) { l = 0; t = 0; r = 0; if (b < dp(100)) b = 0 } // più alto è la tastiera, che va rispettata
            if (Build.VERSION.SDK_INT >= 28) i.displayCutout?.let {
                l = maxOf(l, it.safeInsetLeft); t = maxOf(t, it.safeInsetTop); r = maxOf(r, it.safeInsetRight); b = maxOf(b, it.safeInsetBottom)
            }
            v.setPadding(l, t, r, b)
            i.consumeSystemWindowInsets()
        }
        a.setContentView(root)
        root.requestApplyInsets()
    }

    fun isLight(c: Int): Boolean = (c shr 16 and 255) * 299 + (c shr 8 and 255) * 587 + (c and 255) * 114 > 140_000

    fun toast(s: Int) = Toast.makeText(a, s, Toast.LENGTH_SHORT).show()

    fun copy(s: String) {
        try {
            (a.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(ClipData.newPlainText("BoxShell", s))
            // Da Android 13 il sistema mostra già la sua conferma.
            if (Build.VERSION.SDK_INT < 33) toast(R.string.copied)
        } catch (e: RuntimeException) { toast(R.string.copy_failed) }
    }

    fun clipboard(): String? {
        val c = (a.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).primaryClip ?: return null
        return if (c.itemCount > 0) c.getItemAt(0).coerceToText(a)?.toString() else null
    }

    fun confirm(title: CharSequence, message: CharSequence, action: Int, onOk: () -> Unit) {
        AlertDialog.Builder(a).setTitle(title).setMessage(message)
            .setPositiveButton(action) { _, _ -> onOk() }.setNegativeButton(R.string.cancel, null).show()
    }

    /** Finestra con un campo di testo. */
    fun ask(title: Int, value: String, lines: Int = 1, onOk: (String) -> Unit) {
        val f = field("", value, InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS, lines = lines, mono = lines > 1)
        val box = column(f.edit.also { f.view.removeView(it) }).apply { setPadding(dp(24), dp(12), dp(24), 0) }
        AlertDialog.Builder(a).setTitle(title).setView(box)
            .setPositiveButton(R.string.ok) { _, _ -> onOk(f.value) }.setNegativeButton(R.string.cancel, null).show()
        f.edit.requestFocus()
    }

    fun entry(title: String, sub: String?, mono: Boolean, onClick: (() -> Unit)?, onDelete: () -> Unit): View {
        val texts = column(oneLine(text(title, 15f, mono = mono))).apply { layoutParams = lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f) }
        if (sub != null) texts.addView(text(sub, 13f, muted, mono = true))
        return row(texts, icon(R.drawable.ic_close, R.string.delete, muted) { onDelete() }).apply {
            background = ripple(shape(surface, 10, line), 10)
            setPadding(dp(14), dp(4), 0, dp(4))
            layoutParams = lp(b = 8)
            if (onClick != null) setOnClickListener { onClick() }
        }
    }

    /** Finestra con un modulo: si chiude solo se [onOk] accetta i dati. */
    fun form(title: Int, form: LinearLayout, action: Int, onOk: () -> Boolean) {
        form.setPadding(dp(24), 0, dp(24), 0)
        val d = AlertDialog.Builder(a).setTitle(title).setView(android.widget.ScrollView(a).apply { addView(form) })
            .setPositiveButton(action, null).setNegativeButton(R.string.cancel, null).create()
        d.show()
        d.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener { if (onOk()) d.dismiss() }
    }

    companion object {
        /** Colori con cui distinguere gli host, per esempio produzione e prova. */
        val TAGS = intArrayOf(0xFFC2410C.toInt(), 0xFF2F6FCB.toInt(), 0xFF2E8540.toInt(), 0xFF9A6700.toInt(), 0xFFC62828.toInt(), 0xFF7A4FB5.toInt())
        fun tagIndex(i: Int) = ((i % TAGS.size) + TAGS.size) % TAGS.size
        fun tag(i: Int) = TAGS[tagIndex(i)]
    }
}
