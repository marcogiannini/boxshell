package com.marcosbox.boxshell.ui

import android.app.Activity
import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.hardware.biometrics.BiometricPrompt
import android.os.Build
import android.os.Bundle
import android.os.CancellationSignal
import android.os.SystemClock
import android.view.Gravity
import android.view.ViewGroup
import android.widget.ImageView
import com.marcosbox.boxshell.R
import com.marcosbox.boxshell.data.Store

/** Stato del blocco: l'app si richiude da sola se resta fuori vista per più di [GRACE]. */
object Lock {
    private const val GRACE = 30_000L
    private var open = false
    private var visible = 0
    private var leftAt = 0L

    val closed: Boolean get() = Store.lock && !open

    fun unlock() { open = true; leftAt = SystemClock.elapsedRealtime() }

    fun started() {
        // Il breve margine serve quando si passa per la scelta di un file o per la richiesta di un permesso.
        if (visible++ == 0 && open && SystemClock.elapsedRealtime() - leftAt > GRACE) open = false
    }

    fun stopped() { if (--visible == 0) leftAt = SystemClock.elapsedRealtime() }

    fun available(c: Context) = (c.getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager).isDeviceSecure
}

/** Chiede impronta, volto o PIN del telefono prima di mostrare l'app. */
class LockActivity : Activity() {
    private var asking = false
    private var cancel: CancellationSignal? = null

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        val ui = Ui(this)
        val root = ui.column(
            ImageView(this).apply { setImageResource(R.drawable.ic_lock); imageTintList = android.content.res.ColorStateList.valueOf(ui.accent); layoutParams = ui.lp(ui.dp(64), ui.dp(64)) },
            ui.text(getString(R.string.locked), 20f, bold = true).apply { layoutParams = ui.lp(ViewGroup.LayoutParams.WRAP_CONTENT, t = 16, b = 24) },
            ui.button(getString(R.string.unlock), primary = true) { ask() }.apply { layoutParams = ui.lp(ui.dp(220)) },
        )
        root.setGravity(Gravity.CENTER)
        root.setBackgroundColor(ui.bg)
        ui.setContent(root, ui.bg)
    }

    override fun onResume() {
        super.onResume()
        if (!Lock.closed) { finish(); return }
        if (!asked) { asked = true; ask() }
    }

    private var asked = false

    override fun onStop() { super.onStop(); if (!isChangingConfigurations) asked = false }

    private fun ask() {
        if (asking) return
        // Senza più un blocco schermo sul telefono non c'è nulla da chiedere: tenere fuori l'utente non aiuterebbe.
        if (!Lock.available(this)) { done(); return }
        if (Build.VERSION.SDK_INT < 29) {
            @Suppress("DEPRECATION")
            val i = (getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager).createConfirmDeviceCredentialIntent(getString(R.string.app_name), getString(R.string.unlock_why))
            if (i == null) done() else { asking = true; startActivityForResult(i, 1) }
            return
        }
        asking = true
        val p = BiometricPrompt.Builder(this).setTitle(getString(R.string.app_name)).setSubtitle(getString(R.string.unlock_why))
        if (Build.VERSION.SDK_INT >= 30) p.setAllowedAuthenticators(WEAK or CREDENTIAL) else @Suppress("DEPRECATION") p.setDeviceCredentialAllowed(true)
        cancel = CancellationSignal()
        p.build().authenticate(cancel!!, mainExecutor, object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(r: BiometricPrompt.AuthenticationResult?) { asking = false; done() }
            override fun onAuthenticationError(code: Int, msg: CharSequence?) { asking = false }
        })
    }

    override fun onActivityResult(req: Int, res: Int, data: Intent?) { asking = false; if (res == RESULT_OK) done() }

    private fun done() { Lock.unlock(); finish() }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() { moveTaskToBack(true) }

    override fun onDestroy() { cancel?.cancel(); super.onDestroy() }

    private companion object { const val WEAK = 255; const val CREDENTIAL = 32768 }
}
