package com.marcosbox.boxshell.ui

import android.os.Bundle
import android.text.InputType
import android.widget.LinearLayout
import com.marcosbox.boxshell.R
import com.marcosbox.boxshell.data.Snippet
import com.marcosbox.boxshell.data.Store

/** Comandi rapidi da richiamare nel terminale. */
class CommandsActivity : BaseActivity() {
    private lateinit var ui: Ui
    private lateinit var list: LinearLayout

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        ui = Ui(this)
        val add = ui.button(getString(R.string.add_snippet), primary = true) { edit(-1) }.apply { layoutParams = ui.lp(l = 16, t = 8, r = 16, b = 12) }
        val body = ui.page(ui.titleBar(getString(R.string.snippets)), add, ui.nav(Tab.COMMANDS))
        body.addView(ui.note(getString(R.string.snippets_note)))
        body.addView(ui.note(getString(R.string.snippet_fields)))
        list = ui.column().apply { layoutParams = ui.lp(t = 8) }
        body.addView(list)
        build()
    }

    private fun build() {
        list.removeAllViews()
        Store.snippets().forEachIndexed { i, s ->
            val host = Store.host(s.hostId)?.title
            val sub = listOfNotNull(s.text.lineSequence().first().takeIf { s.name.isNotBlank() }, host?.let { getString(R.string.snippet_only, it) }).joinToString("\n")
            list.addView(ui.entry(s.title, sub.ifEmpty { null }, s.name.isBlank(), { edit(i) }) {
                Store.setSnippets(Store.snippets().filterIndexed { j, _ -> j != i }); build()
            })
        }
    }

    private fun edit(i: Int) {
        val old = Store.snippets().getOrNull(i)
        var host = old?.hostId ?: ""
        val name = ui.field(getString(R.string.snippet_name), old?.name ?: "", InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES)
        val text = ui.field(getString(R.string.snippet_text), old?.text ?: "", InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS or InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD, "df -h", lines = 2, mono = true)
        val where = ui.choice(R.string.snippet_where, listOf("" to getString(R.string.snippet_all)) + Store.hosts().map { it.id to it.title }, host) { host = it }
        ui.form(R.string.add_snippet.takeIf { old == null } ?: R.string.edit, ui.column(name.view, text.view, where), R.string.save) {
            if (text.value.isBlank()) { text.error(getString(R.string.e_snippet)); return@form false }
            val s = Snippet(name.value.trim(), text.value.trim(), host)
            Store.setSnippets(Store.snippets().toMutableList().also { if (i >= 0) it[i] = s else it.add(s) })
            build()
            true
        }
    }
}
