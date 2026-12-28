package com.marcosbox.boxshell.ui

/** Ultimi codici letti, dal più recente. Restano in memoria finché l'app è aperta. */
object Codes {
    private val list = ArrayList<String>()
    val recent: List<String> get() = list.toList()

    fun add(c: String) { list.remove(c); list.add(0, c); while (list.size > 15) list.removeAt(list.size - 1) }

    /** Un codice non ha spazi e contiene almeno una cifra: così le parole della tastiera non vengono scambiate per letture. */
    fun looksLikeCode(s: String): Boolean = s.length >= 4 && s.all { it in '!'..'~' } && s.any { it.isDigit() }
}
