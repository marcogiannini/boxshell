package com.marcosbox.boxshell.local

/** Pseudo-terminale di Android: il codice è in src/main/jni/pty.c. */
internal object Pty {
    init { System.loadLibrary("pty") }

    /** Avvia [shell] e restituisce il descrittore del terminale, non bloccante, oppure un errore di sistema in negativo. */
    @JvmStatic external fun start(shell: String, dir: String, env: Array<String>, cols: Int, rows: Int, pid: IntArray): Int
    @JvmStatic external fun resize(fd: Int, cols: Int, rows: Int)
    /** Blocca fino alla fine del processo e ne restituisce il codice di uscita. */
    @JvmStatic external fun waitFor(pid: Int): Int
}
