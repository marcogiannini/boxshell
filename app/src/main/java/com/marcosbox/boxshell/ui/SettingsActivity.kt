package com.marcosbox.boxshell.ui

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.TextView
import com.marcosbox.boxshell.R
import com.marcosbox.boxshell.data.Store
import com.marcosbox.boxshell.term.Style
import com.marcosbox.boxshell.term.Theme

class SettingsActivity : BaseActivity() {
    private lateinit var ui: Ui
    private lateinit var themes: LinearLayout
    private lateinit var snippets: LinearLayout
    private lateinit var known: LinearLayout
    private lateinit var sample: TextView

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        ui = Ui(this)
        val body = ui.page(ui.header(getString(R.string.settings)))

        body.addView(ui.choice(R.string.app_theme, listOf(Store.THEME_DARK to getString(R.string.theme_dark), Store.THEME_LIGHT to getString(R.string.theme_light),
            Store.THEME_SYSTEM to getString(R.string.theme_system)), Store.appTheme) { if (it != Store.appTheme) { Store.appTheme = it; recreate() } })
        body.addView(ui.section(R.string.appearance))
        sample = ui.text("marco@server:~$ ls -la\ntotale 42", Store.fontSize, mono = true).apply { setPadding(ui.dp(14), ui.dp(14), ui.dp(14), ui.dp(14)) }
        body.addView(sample)
        val size = ui.text("", 14f, ui.muted).apply { layoutParams = ui.lp(l = 4, t = 12) }
        fun label() { size.text = getString(R.string.text_size, Store.fontSize.toString().removeSuffix(".0")) }
        label()
        body.addView(size)
        body.addView(SeekBar(this).apply {
            max = 36
            progress = ((Store.fontSize - 6) * 2).toInt()
            contentDescription = getString(R.string.text_size_label)
            minimumHeight = ui.dp(48)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(s: SeekBar?, p: Int, user: Boolean) { if (user) { Store.fontSize = 6 + p / 2f; label(); sample.textSize = Store.fontSize } }
                override fun onStartTrackingTouch(s: SeekBar?) {}
                override fun onStopTrackingTouch(s: SeekBar?) {}
            })
        })
        themes = ui.row()
        body.addView(HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = false; addView(themes) })
        buildThemes()

        body.addView(ui.section(R.string.behavior))
        body.addView(ui.toggle(R.string.s_awake, R.string.n_awake, Store.keepAwake) { Store.keepAwake = it })
        body.addView(ui.toggle(R.string.s_screen, 0, Store.keepScreenOn) { Store.keepScreenOn = it })
        body.addView(ui.toggle(R.string.s_bell, 0, Store.bell) { Store.bell = it })
        body.addView(ui.toggle(R.string.s_backspace, R.string.n_backspace, !Store.backspaceDel) { Store.backspaceDel = !it })

        body.addView(ui.section(R.string.snippets))
        body.addView(ui.note(getString(R.string.snippets_note)))
        snippets = ui.column()
        body.addView(snippets)
        body.addView(ui.button(getString(R.string.add_snippet)) { ui.ask(R.string.add_snippet, "", 3) { t -> if (t.isNotBlank()) { Store.setSnippets(Store.snippets() + t.trim()); buildSnippets() } } })
        buildSnippets()

        body.addView(ui.section(R.string.known_hosts))
        body.addView(ui.note(getString(R.string.known_note)))
        known = ui.column()
        body.addView(known)
        buildKnown()

        if (resources.getBoolean(R.bool.donations)) {
            body.addView(ui.section(R.string.support))
            body.addView(ui.note(getString(R.string.support_note)))
            body.addView(ui.button(getString(R.string.support_button), primary = true) { browse(KOFI) })
        }

        body.addView(ui.section(R.string.about))
        body.addView(ui.note(getString(R.string.about_text, packageManager.getPackageInfo(packageName, 0).versionName)))
        body.addView(ui.button(getString(R.string.about_blog)) { browse(BLOG) })
        body.addView(ui.button(getString(R.string.about_mail)) { open(Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:$MAIL?subject=BoxShell")), MAIL) }.apply { layoutParams = ui.lp(t = 8) })
        body.addView(ui.button(getString(R.string.privacy_policy)) { browse(PRIVACY) }.apply { layoutParams = ui.lp(t = 8) })
    }

    private fun browse(url: String) = open(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addCategory(Intent.CATEGORY_BROWSABLE), url)

    /** Apre un link o l'app di posta; se non c'è un'app adatta, copia l'indirizzo. */
    private fun open(intent: Intent, address: String) {
        try { startActivity(intent) }
        catch (e: ActivityNotFoundException) { ui.copy(address); ui.toast(R.string.about_no_app) }
    }

    private fun buildThemes() {
        themes.removeAllViews()
        val cur = Store.theme
        for (t in Theme.ALL) {
            val on = t.id == cur.id
            val name = ui.text(t.name, 14f, t.color(Style.DEFAULT_COLOR, t.fg), bold = on)
            val swatches = ui.row().apply { for (i in 1..6) addView(View(this@SettingsActivity).apply { background = ui.shape(t.color(i, 0), 4); layoutParams = ui.lp(ui.dp(12), ui.dp(12), r = 4) }); layoutParams = ui.lp(t = 8) }
            themes.addView(ui.column(name, swatches).apply {
                background = ui.shape(t.color(Style.DEFAULT_COLOR, t.bg), 12, if (on) ui.accent else ui.line).also { if (on) it.setStroke(ui.dp(3), ui.accent) }
                setPadding(ui.dp(14), ui.dp(12), ui.dp(12), ui.dp(12))
                layoutParams = ui.lp(ViewGroup.LayoutParams.WRAP_CONTENT, r = 8)
                isSelected = on
                contentDescription = t.name
                setOnClickListener { Store.theme = t; buildThemes() }
            })
        }
        sample.setTextColor(cur.color(Style.DEFAULT_COLOR, cur.fg))
        sample.background = ui.shape(cur.color(Style.DEFAULT_COLOR, cur.bg), 12, ui.line)
    }

    private fun entry(title: String, sub: String?, mono: Boolean, onClick: (() -> Unit)?, onDelete: () -> Unit): View {
        val texts = ui.column(ui.oneLine(ui.text(title, 15f, mono = mono))).apply { layoutParams = ui.lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f) }
        if (sub != null) texts.addView(ui.text(sub, 12f, ui.muted, mono = true))
        return ui.row(texts, ui.icon(R.drawable.ic_close, R.string.delete, ui.muted) { onDelete() }).apply {
            background = ui.ripple(ui.shape(ui.surface, 10, ui.line), 10)
            setPadding(ui.dp(14), ui.dp(4), 0, ui.dp(4))
            layoutParams = ui.lp(b = 8)
            if (onClick != null) setOnClickListener { onClick() }
        }
    }

    private fun buildSnippets() {
        snippets.removeAllViews()
        Store.snippets().forEachIndexed { i, s ->
            snippets.addView(entry(s.lineSequence().first(), null, true, {
                ui.ask(R.string.edit, s, 3) { t -> if (t.isNotBlank()) { Store.setSnippets(Store.snippets().toMutableList().also { it[i] = t.trim() }); buildSnippets() } }
            }) { Store.setSnippets(Store.snippets().filterIndexed { j, _ -> j != i }); buildSnippets() })
        }
    }

    private fun buildKnown() {
        known.removeAllViews()
        val l = Store.knownHosts()
        if (l.isEmpty()) known.addView(ui.note(getString(R.string.known_empty)))
        for (k in l) known.addView(entry(k.host, k.type + "\n" + k.fingerprint, false, null) {
            ui.confirm(getString(R.string.forget_key_title, k.host), getString(R.string.forget_key_text), R.string.delete) { Store.removeKnown(k); buildKnown() }
        })
    }

    private companion object {
        const val KOFI = "https://ko-fi.com/marcosbox"
        const val BLOG = "https://www.marcosbox.com"
        const val MAIL = "info@marcosbox.com"
        const val PRIVACY = "https://github.com/marcogiannini/boxshell/blob/main/PRIVACY.md"
    }
}
