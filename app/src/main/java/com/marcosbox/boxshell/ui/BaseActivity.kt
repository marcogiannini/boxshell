package com.marcosbox.boxshell.ui

import android.app.Activity
import android.content.Context
import android.content.res.Configuration
import com.marcosbox.boxshell.data.Store

/** Applica il tema dell'app (scuro, chiaro o come il sistema) prima che le risorse vengano lette. */
abstract class BaseActivity : Activity() {
    private var mode = ""

    override fun attachBaseContext(base: Context) {
        super.attachBaseContext(base)
        mode = Store.appTheme
        if (mode == Store.THEME_SYSTEM) return
        val c = Configuration()
        c.fontScale = 0f // zero = non modificare la dimensione dei caratteri scelta nel sistema
        c.uiMode = if (mode == Store.THEME_LIGHT) Configuration.UI_MODE_NIGHT_NO else Configuration.UI_MODE_NIGHT_YES
        applyOverrideConfiguration(c)
    }

    override fun onStart() {
        super.onStart()
        if (mode != Store.appTheme) recreate()
    }
}
