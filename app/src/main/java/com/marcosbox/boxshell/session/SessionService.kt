package com.marcosbox.boxshell.session

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import com.marcosbox.boxshell.R
import com.marcosbox.boxshell.data.Store
import com.marcosbox.boxshell.ui.TerminalActivity

/** Servizio in primo piano: impedisce ad Android di chiudere le connessioni quando l'app non è visibile. */
class SessionService : Service() {
    private var lock: PowerManager.WakeLock? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        show()
        if (intent?.action == CLOSE_ALL) Sessions.removeAll()
        if (Sessions.all.isEmpty()) stop() else running = this
        return START_NOT_STICKY
    }

    private fun show() {
        val n = notification()
        try {
            if (Build.VERSION.SDK_INT >= 34) startForeground(ID, n, SPECIAL_USE) else startForeground(ID, n)
        } catch (e: RuntimeException) {
            // Android può negare il primo piano: le sessioni restano aperte finché l'app è visibile.
        }
        updateLock()
    }

    private var shown = ""

    /** Ridisegna la notifica solo se è cambiato qualcosa: Android limita gli aggiornamenti ravvicinati. */
    private fun refresh() {
        val now = Sessions.all.joinToString("|") { it.host.title + (it.prompt != null) + (it.state != State.CLOSED) }
        if (now == shown) return
        shown = now
        show()
    }

    private fun updateLock() {
        val need = Store.keepAwake && Sessions.all.any { it.state != State.CLOSED }
        val l = lock
        if (need && l == null) {
            lock = (getSystemService(Context.POWER_SERVICE) as PowerManager)
                .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "boxshell:sessioni").apply { setReferenceCounted(false); acquire() }
        } else if (!need && l != null) { l.release(); lock = null }
    }

    private fun stop() {
        if (running === this) running = null
        stopForeground(true)
        stopSelf()
    }

    private fun notification(): Notification {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val ch = NotificationChannel(CHANNEL, getString(R.string.channel_sessions), IMPORTANCE_LOW)
        ch.setShowBadge(false)
        nm.createNotificationChannel(ch)
        val list = Sessions.all
        val asking = list.firstOrNull { it.prompt != null }
        val open = PendingIntent.getActivity(this, 0,
            Intent(this, TerminalActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val close = PendingIntent.getService(this, 1, Intent(this, SessionService::class.java).setAction(CLOSE_ALL),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        return Notification.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat)
            .setContentTitle(resources.getQuantityString(R.plurals.open_sessions, list.size, list.size))
            .setContentText(if (asking != null) getString(R.string.needs_answer, asking.host.title) else list.joinToString(", ") { it.host.title })
            .setContentIntent(open)
            .setOngoing(true)
            .setShowWhen(false)
            .addAction(Notification.Action.Builder(null, getString(R.string.close_all), close).build())
            .build()
    }

    override fun onDestroy() {
        lock?.release()
        lock = null
        if (running === this) running = null
        super.onDestroy()
    }

    companion object {
        private const val ID = 1
        /** NotificationManager.IMPORTANCE_LOW: visibile ma senza suono. */
        private const val IMPORTANCE_LOW = 2
        private const val CHANNEL = "sessioni"
        private const val CLOSE_ALL = "com.marcosbox.boxshell.CLOSE_ALL"
        private const val SPECIAL_USE = 1 shl 30
        private var running: SessionService? = null

        /** Allinea servizio e notifica all'elenco delle sessioni. */
        fun sync(ctx: Context) {
            val r = running
            if (Sessions.all.isEmpty()) { r?.stop(); return }
            if (r != null) { r.refresh(); return }
            try { ctx.startForegroundService(Intent(ctx, SessionService::class.java)) } catch (e: RuntimeException) { }
        }
    }
}
