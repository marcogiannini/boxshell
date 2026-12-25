package com.marcosbox.boxshell.ui

import android.content.Context
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.VibrationEffect
import android.os.Vibrator
import com.marcosbox.boxshell.term.ScreenReader

/** Suono e vibrazione dopo l'invio di un dato: si capisce com'è andata senza guardare lo schermo. */
class Feedback(private val ctx: Context) {
    private var tone: ToneGenerator? = null

    fun play(ok: Boolean) {
        try {
            val t = tone ?: ToneGenerator(AudioManager.STREAM_MUSIC, 100).also { tone = it }
            if (ok) t.startTone(ToneGenerator.TONE_PROP_BEEP, 90) else t.startTone(ToneGenerator.TONE_SUP_ERROR, 700)
        } catch (e: RuntimeException) { /* audio occupato: resta la vibrazione */ }
        val v = ctx.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator ?: return
        v.vibrate(if (ok) VibrationEffect.createOneShot(50, 160) else VibrationEffect.createWaveform(longArrayOf(0, 220, 90, 220, 90, 220), -1))
    }

    fun release() { tone?.release(); tone = null }

    /** Decide l'esito confrontando lo schermo prima e dopo l'invio. */
    class Watch(private val before: List<String>, private val sentAt: Long) {
        /** null finché non si può dire nulla: il gestionale non ha ancora risposto. */
        fun result(now: List<String>, quietFor: Long, time: Long): Boolean? {
            if (quietFor < QUIET && time - sentAt < LIMIT) return null
            if (now == before && time - sentAt < LIMIT) return null
            return !now.any { ScreenReader.ERROR.containsMatchIn(it) }
        }
    }

    companion object { const val QUIET = 300L; const val LIMIT = 2500L }
}
