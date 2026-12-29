package com.marcosbox.boxshell.ui

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.os.Build
import android.view.View
import android.view.WindowManager
import com.marcosbox.boxshell.data.Store

/** Applica il tema e la dimensione dei caratteri dell'app prima che le risorse vengano lette, e tiene chiusa la schermata finché l'app è bloccata. */
abstract class BaseActivity : Activity() {
    private var mode = ""
    private var scale = 1f

    override fun attachBaseContext(base: Context) {
        super.attachBaseContext(base)
        mode = Store.appTheme
        scale = Store.textScale
        val c = Configuration()
        // Si aggiunge a quella scelta in Android, ma insieme non superano il doppio: oltre, le schermate non ci starebbero.
        val system = base.resources.configuration.fontScale
        c.fontScale = minOf(system * scale, maxOf(system, 2f))
        if (mode != Store.THEME_SYSTEM) c.uiMode = if (mode == Store.THEME_LIGHT) Configuration.UI_MODE_NIGHT_NO else Configuration.UI_MODE_NIGHT_YES
        applyOverrideConfiguration(c)
    }

    override fun onStart() {
        super.onStart()
        Lock.started()
        applySecurity()
        if (mode != Store.appTheme || scale != Store.textScale) recreate()
    }

    override fun onResume() {
        super.onResume()
        val closed = Lock.closed
        window.decorView.visibility = if (closed) View.INVISIBLE else View.VISIBLE
        if (closed) startActivity(Intent(this, LockActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_NO_ANIMATION))
        else onUnlocked()
    }

    override fun onStop() { super.onStop(); Lock.stopped() }

    /** Come [onResume], ma solo quando la schermata si può usare. */
    protected open fun onUnlocked() {}

    fun applySecurity() {
        // Da Android 13 si nasconde solo l'anteprima; prima il sistema permette soltanto di vietare anche le schermate.
        if (Build.VERSION.SDK_INT >= 33) setRecentsScreenshotEnabled(!Store.hideScreen)
        else if (Store.hideScreen) window.addFlags(WindowManager.LayoutParams.FLAG_SECURE) else window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
    }
}
