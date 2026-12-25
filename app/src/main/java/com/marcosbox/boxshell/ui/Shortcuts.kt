package com.marcosbox.boxshell.ui

import android.content.Context
import android.content.Intent
import android.content.pm.ShortcutInfo
import android.content.pm.ShortcutManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.drawable.Icon
import com.marcosbox.boxshell.data.Host
import com.marcosbox.boxshell.data.Store

/** Ultimi host usati, raggiungibili tenendo premuta l'icona dell'app. */
object Shortcuts {
    const val OPEN = "com.marcosbox.boxshell.OPEN_HOST"
    private var shown = ""

    fun update(ctx: Context) {
        val last = Store.hosts().filter { it.lastUsed > 0 }.take(4)
        val now = last.joinToString("|") { it.id + it.title + it.color }
        if (now == shown) return
        try {
            val m = ctx.getSystemService(ShortcutManager::class.java) ?: return
            m.dynamicShortcuts = last.mapIndexed { i, h ->
                ShortcutInfo.Builder(ctx, h.id).setShortLabel(h.title).setRank(i).setIcon(icon(h))
                    .setIntent(Intent(ctx, MainActivity::class.java).setAction(OPEN).putExtra("id", h.id).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP))
                    .build()
            }
            shown = now
        } catch (e: RuntimeException) { /* Android limita gli aggiornamenti: si riprova la volta dopo */ }
    }

    private fun icon(h: Host): Icon {
        val b = Bitmap.createBitmap(216, 216, Bitmap.Config.ARGB_8888)
        val c = Canvas(b)
        c.drawColor(Ui.tag(h.color))
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = -1; textSize = 92f; textAlign = Paint.Align.CENTER; typeface = Typeface.DEFAULT_BOLD }
        c.drawText(h.title.trim().removePrefix("telnet://").take(1).uppercase(), 108f, 108f - (p.ascent() + p.descent()) / 2, p)
        return Icon.createWithAdaptiveBitmap(b)
    }
}
