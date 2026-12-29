package com.marcosbox.boxshell.ui

import android.app.Activity
import android.content.Intent
import android.content.res.ColorStateList
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import com.marcosbox.boxshell.R

/** Le quattro sezioni dell'app, sempre raggiungibili dal basso. */
enum class Tab(val icon: Int, val label: Int, val description: Int, val screen: Class<out Activity>) {
    HOSTS(R.drawable.ic_hosts, R.string.hosts, R.string.hosts, MainActivity::class.java),
    COMMANDS(R.drawable.ic_commands, R.string.commands, R.string.commands, CommandsActivity::class.java),
    KEYS(R.drawable.ic_key, R.string.keys_short, R.string.keys, KeysActivity::class.java),
    SETTINGS(R.drawable.ic_settings, R.string.settings, R.string.settings, SettingsActivity::class.java),
}

fun Ui.nav(current: Tab): View {
    val bar = row().apply { setBackgroundColor(surface) }
    for (t in Tab.entries) {
        val on = t == current
        val color = if (on) accent else muted
        bar.addView(column(
            ImageView(a).apply { setImageResource(t.icon); imageTintList = ColorStateList.valueOf(color); layoutParams = lp(dp(24), dp(24)) },
            text(a.getString(t.label), 13f, color, bold = true).apply {
                layoutParams = lp(h = dp(24), l = 2, r = 2)
                gravity = Gravity.CENTER
                maxLines = 1 // con setSingleLine il testo non si adatterebbe alla larghezza
                // «Impostazioni» deve stare per intero anche sugli schermi stretti.
                setAutoSizeTextTypeUniformWithConfiguration(minOf(dp(10), textSize.toInt() - 1), textSize.toInt(), 1, TypedValue.COMPLEX_UNIT_PX)
            },
        ).apply {
            setGravity(Gravity.CENTER)
            background = ripple(null, 12)
            contentDescription = a.getString(t.description)
            isSelected = on
            isFocusable = true
            layoutParams = lp(0, dp(60), 1f)
            setOnClickListener { if (!on) go(t) }
        })
    }
    return column(View(a).apply { setBackgroundColor(line); layoutParams = lp(h = 1) }, bar).apply { layoutParams = lp() }
}

private fun Ui.go(t: Tab) {
    val i = Intent(a, t.screen)
    if (t == Tab.HOSTS) i.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
    a.startActivity(i)
    @Suppress("DEPRECATION") a.overridePendingTransition(0, 0)
    // La home resta sempre sotto: dalle altre sezioni si torna lì, non si accumulano schermate.
    if (a !is MainActivity) { a.finish(); @Suppress("DEPRECATION") a.overridePendingTransition(0, 0) }
}

/** Intestazione delle sezioni principali, senza freccia per tornare indietro. */
fun Ui.titleBar(title: CharSequence, vararg actions: View): LinearLayout = row(
    oneLine(text(title, 26f, bold = true)).apply { layoutParams = lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f, l = 20) },
).apply {
    minimumHeight = dp(64)
    setPadding(0, dp(8), dp(16), dp(4))
    actions.forEach { addView(it) }
}
