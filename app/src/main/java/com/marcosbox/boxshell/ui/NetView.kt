package com.marcosbox.boxshell.ui

import android.annotation.SuppressLint
import android.app.AlertDialog
import android.graphics.Canvas
import android.graphics.Paint
import android.view.View
import com.marcosbox.boxshell.R
import com.marcosbox.boxshell.session.Net
import com.marcosbox.boxshell.session.Sessions
import com.marcosbox.boxshell.session.State
import java.text.DateFormat
import java.util.Date

/** Icona della rete, sempre in vista: tipo, forza del Wi-Fi e, in rosso, l'assenza di linea. Toccandola si vedono i dettagli. */
@SuppressLint("ViewConstructor")
class NetView(private val ui: Ui, private val color: Int = ui.ink) : View(ui.a) {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeCap = Paint.Cap.ROUND }
    private val changed = { refresh() }
    private val tick = object : Runnable { override fun run() { refresh(); postDelayed(this, 3000) } }
    private var kind = Net.kind
    private var level = Net.level()

    init {
        background = ui.ripple(null, 24)
        layoutParams = ui.lp(ui.dp(44), ui.dp(48))
        isFocusable = true
        setOnClickListener { details() }
        contentDescription = describe()
    }

    override fun onAttachedToWindow() { super.onAttachedToWindow(); Sessions.observe(changed); tick.run() }
    override fun onDetachedFromWindow() { super.onDetachedFromWindow(); Sessions.unobserve(changed); removeCallbacks(tick) }

    private fun refresh() {
        val l = Net.level()
        if (kind == Net.kind && level == l) return
        kind = Net.kind; level = l
        contentDescription = describe()
        invalidate()
    }

    private fun describe(): String = ui.a.getString(R.string.net_is, name())

    private fun name(): String {
        val n = ui.a.getString(when (Net.kind) { Net.Kind.NONE -> R.string.net_none; Net.Kind.WIFI -> R.string.net_wifi; Net.Kind.MOBILE -> R.string.net_mobile; Net.Kind.OTHER -> R.string.net_other })
        val l = Net.level()
        return if (l < 0) n else n + ", " + ui.a.getString(when (l) { 3 -> R.string.sig_3; 2 -> R.string.sig_2; 1 -> R.string.sig_1; else -> R.string.sig_0 })
    }

    override fun onDraw(c: Canvas) {
        val u = ui.dp(24) / 24f
        c.translate(width / 2f - 12 * u, height / 2f - 12 * u)
        val off = kind == Net.Kind.NONE
        val main = if (off) 0xFFF2554F.toInt() else if (level in 0..1) 0xFFF5A524.toInt() else color
        fun paint(on: Boolean) { p.color = main; p.alpha = if (on) 255 else 70 }
        if (kind == Net.Kind.WIFI || off) {
            p.style = Paint.Style.STROKE; p.strokeWidth = 2.2f * u
            for (i in 1..3) {
                paint(!off && (level < 0 || level >= i))
                val r = i * 5f * u
                c.drawArc(12 * u - r, 19 * u - r, 12 * u + r, 19 * u + r, 225f, 90f, false, p)
            }
            p.style = Paint.Style.FILL; paint(!off)
            c.drawCircle(12 * u, 18.5f * u, 1.8f * u, p)
            if (off) { p.style = Paint.Style.STROKE; paint(true); c.drawLine(4 * u, 4 * u, 20 * u, 20 * u, p) }
        } else {
            p.style = Paint.Style.FILL; paint(true)
            for (i in 0..3) c.drawRoundRect((3 + i * 5) * u, (16 - i * 4) * u, (6 + i * 5) * u, 20 * u, u, u, p)
        }
    }

    private fun details() {
        val time = DateFormat.getTimeInstance(DateFormat.MEDIUM)
        fun at(t: Long) = time.format(Date(t))
        val t = StringBuilder(name())
        Sessions.current?.takeIf { !it.host.local }?.let { s ->
            t.append("\n\n").append(s.host.title).append(": ")
            t.append(if (s.state == State.CONNECTED) ui.a.getString(R.string.net_since, at(s.connectedAt)) else ui.a.getString(if (s.state == State.CLOSED) R.string.st_closed else R.string.st_connecting))
            if (s.recoveries > 0) t.append("\n").append(ui.a.getString(R.string.net_recovered, s.recoveries))
        }
        t.append("\n\n").append(ui.a.getString(if (Net.drops.isEmpty()) R.string.net_no_drops else R.string.net_drops))
        for (d in Net.drops.takeLast(8).reversed()) {
            t.append("\n").append(at(d.start)).append(" – ")
            if (d.end == 0L) t.append(ui.a.getString(R.string.net_ongoing)) else t.append(at(d.end)).append(" (").append((d.end - d.start + 500) / 1000).append(" s)")
        }
        AlertDialog.Builder(ui.a).setTitle(R.string.net_title).setMessage(t).setPositiveButton(R.string.close, null).show()
    }
}
