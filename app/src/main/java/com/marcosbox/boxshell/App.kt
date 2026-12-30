package com.marcosbox.boxshell

import android.app.Application
import com.marcosbox.boxshell.data.Store
import com.marcosbox.boxshell.session.Sessions
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter

class App : Application() {
    override fun onCreate() {
        super.onCreate()
        instance = this
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { t, e ->
            // Salva l'errore sul telefono: all'avvio successivo l'utente può copiarlo. Non viene inviato nulla.
            try {
                val w = StringWriter()
                w.append("BoxShell ${packageManager.getPackageInfo(packageName, 0).versionName}, Android ${android.os.Build.VERSION.RELEASE}, ${android.os.Build.MODEL}\n")
                e.printStackTrace(PrintWriter(w, true))
                crashFile(this).writeText(w.toString())
            } catch (_: Throwable) { }
            previous?.uncaughtException(t, e)
        }
        Store.init(this)
        Sessions.init(this)
        com.marcosbox.boxshell.session.Net.init(this)
    }

    companion object {
        lateinit var instance: App; private set
        fun crashFile(app: android.content.Context) = File(app.filesDir, "ultimo-errore.txt")
    }
}
