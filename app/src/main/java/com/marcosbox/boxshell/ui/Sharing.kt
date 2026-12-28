package com.marcosbox.boxshell.ui

import android.app.AlertDialog
import android.graphics.Bitmap
import android.view.Gravity
import android.view.ViewGroup
import android.widget.ImageView
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import com.marcosbox.boxshell.R
import com.marcosbox.boxshell.data.Share
import com.marcosbox.boxshell.data.Store

/** Configurazione tramite QR: si mostra su un dispositivo e si legge sugli altri. */
object Sharing {
    fun qr(text: String): Bitmap {
        val m = QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, 0, 0, mapOf(EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.L, EncodeHintType.MARGIN to 3))
        val px = IntArray(m.width * m.height) { if (m.get(it % m.width, it / m.width)) 0xFF000000.toInt() else -1 }
        return Bitmap.createBitmap(px, m.width, m.height, Bitmap.Config.ARGB_8888)
    }

    fun choose(ui: Ui) {
        val hosts = Store.hosts()
        if (hosts.isEmpty()) { ui.toast(R.string.empty_title); return }
        val on = BooleanArray(hosts.size) { true }
        AlertDialog.Builder(ui.a).setTitle(R.string.qr_choose)
            .setMultiChoiceItems(hosts.map { it.title }.toTypedArray(), on) { _, i, v -> on[i] = v }
            .setPositiveButton(R.string.qr_show) { _, _ ->
                val text = Share.encode(hosts.filterIndexed { i, _ -> on[i] }, Store.shared())
                if (text.length > Share.MAX) message(ui, R.string.qr_too_big) else show(ui, text)
            }.setNegativeButton(R.string.cancel, null).show()
    }

    private fun show(ui: Ui, text: String) {
        val bmp = qr(text)
        val m = ui.a.resources.displayMetrics
        val side = minOf(m.widthPixels - ui.dp(96), m.heightPixels - ui.dp(260), ui.dp(420))
        val image = ImageView(ui.a).apply {
            setImageDrawable(android.graphics.drawable.BitmapDrawable(resources, bmp).apply { isFilterBitmap = false })
            scaleType = ImageView.ScaleType.FIT_XY
            contentDescription = ui.a.getString(R.string.qr_config)
            layoutParams = ui.lp(side, side).apply { gravity = Gravity.CENTER_HORIZONTAL }
        }
        val d = AlertDialog.Builder(ui.a).setTitle(R.string.qr_config)
            .setView(ui.column(image, ui.text(ui.a.getString(R.string.qr_hint), 14f, ui.muted).apply { layoutParams = ui.lp(l = 24, t = 12, r = 24) }).apply { setPadding(0, ui.dp(12), 0, 0) })
            .setPositiveButton(R.string.close, null).show()
        // Schermo al massimo: gli altri dispositivi lo leggono meglio.
        d.window?.let { w -> w.attributes = w.attributes.apply { screenBrightness = 1f } }
    }

    private fun message(ui: Ui, text: Int) { AlertDialog.Builder(ui.a).setMessage(text).setPositiveButton(R.string.ok, null).show() }

    /** Mostra che cosa si sta per aggiungere: un QR può venire da chiunque. */
    fun import(ui: Ui, text: String, done: () -> Unit) {
        val c = Share.decode(text)
        if (c == null) { message(ui, R.string.qr_not); return }
        val names = c.hosts.joinToString("\n") { "• " + if (it.name.isBlank()) it.address else it.name + "  (" + it.address + ")" }
        ui.confirm(ui.a.getString(R.string.qr_add), names + "\n\n" + ui.a.getString(R.string.qr_add_note), R.string.qr_add_ok) {
            Store.import(c)
            ui.toast(R.string.qr_done)
            done()
        }
    }
}
