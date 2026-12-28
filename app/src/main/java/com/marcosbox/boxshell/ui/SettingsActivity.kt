package com.marcosbox.boxshell.ui

import android.content.ActivityNotFoundException
import android.text.InputType
import android.app.AlertDialog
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
import com.marcosbox.boxshell.data.Backup
import com.marcosbox.boxshell.data.Snippet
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

        body.addView(ui.choice(R.string.s_view, listOf("guided" to getString(R.string.view_guided), "classic" to getString(R.string.view_classic)),
            if (Store.classic) "classic" else "guided") { Store.classic = it == "classic" })
        body.addView(ui.note(getString(R.string.n_view)).apply { layoutParams = ui.lp(l = 4, t = 6, b = 8) })
        body.addView(ui.toggle(R.string.s_fullscreen, R.string.n_fullscreen, Store.fullscreen) { Store.fullscreen = it })
        body.addView(ui.toggle(R.string.s_sounds, R.string.n_sounds, Store.sounds) { Store.sounds = it; if (it) Feedback(this).play(true) })

        body.addView(ui.section(R.string.security))
        lateinit var lockSwitch: android.widget.Switch
        val lockRow = ui.toggle(R.string.s_lock, R.string.n_lock, Store.lock) {
            if (it && !Lock.available(this)) { ui.toast(R.string.lock_unavailable); lockSwitch.isChecked = false }
            else { if (it) Lock.unlock(); Store.lock = it }
        } as LinearLayout
        lockSwitch = lockRow.getChildAt(1) as android.widget.Switch
        body.addView(lockRow)
        body.addView(ui.toggle(R.string.s_hide, if (android.os.Build.VERSION.SDK_INT >= 33) 0 else R.string.n_hide_old, Store.hideScreen) { Store.hideScreen = it; applySecurity() })

        body.addView(ui.section(R.string.backup))
        body.addView(ui.note(getString(R.string.backup_note)))
        body.addView(ui.button(getString(R.string.backup_create)) { exportBackup() })
        body.addView(ui.button(getString(R.string.backup_restore)) {
            start(Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*"), 2)
        }.apply { layoutParams = ui.lp(t = 8) })

        body.addView(ui.section(R.string.snippets))
        body.addView(ui.note(getString(R.string.snippets_note)))
        snippets = ui.column()
        body.addView(snippets)
        body.addView(ui.button(getString(R.string.add_snippet)) { editSnippet(-1) })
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
            val host = Store.host(s.hostId)?.title
            val sub = listOfNotNull(s.text.lineSequence().first().takeIf { s.name.isNotBlank() }, host?.let { getString(R.string.snippet_only, it) }).joinToString("\n")
            snippets.addView(entry(s.title, sub.ifEmpty { null }, s.name.isBlank(), { editSnippet(i) }) {
                Store.setSnippets(Store.snippets().filterIndexed { j, _ -> j != i }); buildSnippets()
            })
        }
    }

    private fun editSnippet(i: Int) {
        val old = Store.snippets().getOrNull(i)
        var host = old?.hostId ?: ""
        val name = ui.field(getString(R.string.snippet_name), old?.name ?: "", InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES)
        val text = ui.field(getString(R.string.snippet_text), old?.text ?: "", InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS or InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD, "df -h", lines = 2, mono = true)
        val where = ui.choice(R.string.snippet_where, listOf("" to getString(R.string.snippet_all)) + Store.hosts().map { it.id to it.title }, host) { host = it }
        dialog(R.string.add_snippet.takeIf { old == null } ?: R.string.edit, ui.column(name.view, text.view, where), R.string.save) {
            if (text.value.isBlank()) { text.error(getString(R.string.e_snippet)); return@dialog false }
            val s = Snippet(name.value.trim(), text.value.trim(), host)
            Store.setSnippets(Store.snippets().toMutableList().also { if (i >= 0) it[i] = s else it.add(s) })
            buildSnippets()
            true
        }
    }

    /** Finestra con un modulo: si chiude solo se [onOk] accetta i dati. */
    private fun dialog(title: Int, form: LinearLayout, action: Int, onOk: () -> Boolean) {
        form.setPadding(ui.dp(24), 0, ui.dp(24), 0)
        val d = AlertDialog.Builder(this).setTitle(title).setView(android.widget.ScrollView(this).apply { addView(form) })
            .setPositiveButton(action, null).setNegativeButton(R.string.cancel, null).create()
        d.show()
        d.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener { if (onOk()) d.dismiss() }
    }

    // --- backup -------------------------------------------------------------------------

    /** Password scelta per il file che si sta per creare. Resta solo in memoria. */
    private var password = ""

    private fun secret(label: Int) = ui.field(getString(label), "", InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD)

    private fun exportBackup() {
        val p = secret(R.string.backup_password)
        val again = secret(R.string.backup_again)
        dialog(R.string.backup_create, ui.column(ui.note(getString(R.string.backup_warning)), p.view, again.view), R.string.continue_) {
            when {
                p.value.length < 8 -> { p.error(getString(R.string.e_backup_short)); false }
                p.value != again.value -> { again.error(getString(R.string.e_backup_match)); false }
                else -> {
                    password = p.value
                    val day = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.ROOT).format(java.util.Date())
                    start(Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("application/octet-stream").putExtra(Intent.EXTRA_TITLE, "BoxShell-$day.boxshell"), 1)
                    true
                }
            }
        }
    }

    private fun start(i: Intent, code: Int) {
        try { @Suppress("DEPRECATION") startActivityForResult(i, code) } catch (e: ActivityNotFoundException) { ui.toast(R.string.no_picker) }
    }

    override fun onActivityResult(req: Int, res: Int, data: Intent?) {
        val uri = data?.data ?: return
        if (res != RESULT_OK) return
        if (req == 1) {
            val p = password
            password = ""
            if (p.isEmpty()) { ui.toast(R.string.backup_retry); return }
            work({
                val b = Backup.seal(Store.export().toString().toByteArray(), p)
                (contentResolver.openOutputStream(uri, "wt") ?: throw java.io.IOException()).use { it.write(b) }
            }) { message(R.string.backup_done, getString(R.string.backup_done_text)) }
        } else if (req == 2) {
            var file = ByteArray(0)
            work({
                file = (contentResolver.openInputStream(uri) ?: throw java.io.IOException()).use { s ->
                    val o = java.io.ByteArrayOutputStream(); val buf = ByteArray(8192)
                    while (true) { val n = s.read(buf); if (n < 0) break; o.write(buf, 0, n); if (o.size() > 16 shl 20) throw Backup.NotABackup() }
                    o.toByteArray()
                }
            }) { askRestore(file, false) }
        }
    }

    private fun askRestore(file: ByteArray, wrong: Boolean) {
        val p = secret(if (wrong) R.string.backup_wrong else R.string.backup_password)
        dialog(R.string.backup_restore, ui.column(p.view, ui.note(getString(R.string.backup_merge)).apply { layoutParams = ui.lp(l = 4, t = 12) }), R.string.backup_restore) {
            var r: Store.Restored? = null
            work({ r = Store.restore(org.json.JSONObject(String(Backup.open(file, p.value)))) }, { e -> if (e is Backup.WrongPassword) { askRestore(file, true); true } else false }) {
                AlertDialog.Builder(this).setTitle(R.string.backup_restored).setMessage(getString(R.string.backup_restored_text, r?.hosts ?: 0, r?.keys ?: 0))
                    .setPositiveButton(R.string.ok, null).setOnDismissListener { recreate() }.show()
            }
            true
        }
    }

    private fun message(title: Int, text: String) { AlertDialog.Builder(this).setTitle(title).setMessage(text).setPositiveButton(R.string.ok, null).show() }

    private fun work(block: () -> Unit, onError: (Exception) -> Boolean = { false }, done: () -> Unit) {
        val wait = AlertDialog.Builder(this).setMessage(R.string.please_wait).setCancelable(false).show()
        Thread({
            val err = try { block(); null } catch (e: Exception) { e }
            runOnUiThread {
                if (isDestroyed) return@runOnUiThread
                wait.dismiss()
                if (err == null) done() else if (!onError(err))
                    message(R.string.backup_failed, if (err is Backup.NotABackup) getString(R.string.backup_not) else err.message ?: err.javaClass.simpleName)
            }
        }, "backup").start()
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
