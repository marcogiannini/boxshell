package com.marcosbox.boxshell.ssh

/** Quello che una scheda del terminale chiede alla sua connessione, SSH, Mosh, Telnet o locale. */
interface Connection {
    /** Blocca finché il collegamento non è pronto; lancia un'eccezione se non riesce. */
    fun connect(cols: Int, rows: Int)
    fun write(data: ByteArray)
    fun resize(cols: Int, rows: Int)
    /** Chiude senza avvisare [SshConnection.Sink.closed]. */
    fun disconnect()
}
