package com.marcosbox.boxshell.term

/** Una schermata di testo interpretata: menu numerato oppure richiesta di un dato. */
data class GuidedScreen(
    val title: String,
    val options: List<Option>,
    /** Righe che non fanno parte del menu, nell'ordine in cui compaiono. */
    val lines: List<Line>,
    /** Tasti funzione citati in fondo allo schermo, per esempio «F3=ESCI». */
    val functionKeys: List<Option>,
    /** Testo della richiesta a cui si trova il cursore, vuoto se non c'è. */
    val prompt: String,
    /** Quello che è già stato scritto dopo la richiesta. */
    val value: String,
) {
    data class Option(val key: String, val label: String)
    /** [label] vuota: testo libero. Altrimenti coppia «ETICHETTA: valore». */
    data class Line(val label: String, val text: String)
}

/**
 * Riconosce le schermate dei gestionali a caratteri.
 * Nel dubbio restituisce null, e l'app mostra il terminale così com'è.
 */
object ScreenReader {
    private val NUMBER = Regex("""^[\[(]?(\d{1,2})[\])]?\s*[.):\-=]?\s+(\p{L}.*)$""")
    private val LETTER = Regex("""^[\[(]?([A-Z])(?:[\])][.:]?|[.)=]| -)\s*(\p{L}.*)$""")
    private val FKEY = Regex("""\bF(1[0-2]|[1-9])\s*[=:\-]?\s*(\p{L}[\p{L}\p{N}./]*(?: (?!F\d)[\p{L}\p{N}./]+)*)""")
    private val PROMPT = Regex("""^(.*\S)\s*([:?])\s*(\S*)$""")
    private val PAIR = Regex("""^([\p{L}][\p{L}\p{N} ./°']{0,24}?)\s*:\s*(\S.*)$""")
    private val RULE = Regex("""^[\s\-=_*+#─═│║]+$""")

    /** Parole con cui i gestionali segnalano un problema. */
    val ERROR = Regex("(?i)\\b(errore|error|errat[oaie]|non valid[oaie]|non trovat[oaie]|inesistente|sconosciut[oaie]|rifiutat[oaie]|non ammess[oaie]|attenzione|invalid|not found|denied)\\b")

    private const val UP = "indietro|ritorn[oa]|torna|precedente|annulla|back|return|previous|cancel"
    private const val OUT = "esci|uscita|fine|exit|quit"
    /** Indicazioni nel testo come «0=ESCI» o «ESC: TORNA AL MENU». */
    private val HINT = Regex("(?i)(?<![\\p{L}\\p{N}])(ESC|F(?:1[0-2]|[1-9])|\\d{1,2}|[A-Z])\\s*[=:]\\s*(?:$UP|$OUT)\\b")

    /**
     * Come si torna alla schermata precedente: nome di un [Key] oppure il testo da scrivere.
     * Vale quello che dice lo schermo; se non dice nulla si prova Esc.
     */
    fun back(s: GuidedScreen): String {
        for (words in listOf(UP, OUT)) {
            val r = Regex("(?i)\\b(?:$words)\\b")
            (s.functionKeys + s.options).firstOrNull { r.containsMatchIn(it.label) }?.let { return it.key }
        }
        val text = s.lines.map { if (it.label.isEmpty()) it.text else it.label + ": " + it.text } + s.prompt
        return text.firstNotNullOfOrNull { HINT.find(it) }?.groupValues?.get(1)?.uppercase() ?: Key.ESC.name
    }

    fun read(screen: List<String>, cursorX: Int, cursorY: Int): GuidedScreen? {
        // Richiesta: la parte della riga del cursore che lo precede.
        var prompt = ""
        var value = ""
        val cur = screen.getOrElse(cursorY) { "" }
        val before = cur.take(cursorX).trim()
        // Il prompt di una shell (utente@host:~$) non è una domanda.
        if (before.isNotEmpty() && before.last() in "$#>%") return null
        PROMPT.find(before)?.let { m ->
            prompt = m.groupValues[1].trim()
            value = m.groupValues[3]
        }

        val options = ArrayList<GuidedScreen.Option>()
        val rows = ArrayList<Pair<String, List<GuidedScreen.Option>>>()
        val keys = ArrayList<GuidedScreen.Option>()
        for ((y, raw) in screen.withIndex()) {
            if (y == cursorY && prompt.isNotEmpty()) continue
            val s = raw.trim()
            if (s.isEmpty() || RULE.matches(s)) continue
            val f = FKEY.findAll(s).toList()
            if (f.isNotEmpty() && f[0].range.first == 0) {
                f.mapTo(keys) { GuidedScreen.Option("F" + it.groupValues[1], it.groupValues[2].trim()) }
                continue
            }
            // Un menu può stare su due colonne separate da spazi.
            val parts = s.split(Regex("""\s{2,}(?=[\[(]?(?:\d{1,2}|[A-Z][\]).=])\s*[\]).:\-=]?\s*\p{L})"""))
            val found = parts.map { option(it.trim()) }
            rows.add(s to if (found.all { it != null }) found.filterNotNull() else emptyList())
        }
        rows.forEach { options.addAll(it.second) }

        // È un menu se le voci sono almeno due, tutte diverse e in ordine; altrimenti sono dati qualsiasi.
        val ordered = options.map { it.key.toIntOrNull() ?: (100 + it.key[0].code) }.sorted()
        val column = rows.filter { it.second.isNotEmpty() }.map { it.second[0].key.toIntOrNull() ?: (100 + it.second[0].key[0].code) }
        val zeroLast = column.filter { it != 0 }
        val menu = options.size >= 2 && ordered.distinct().size == ordered.size && zeroLast == zeroLast.sorted()
        if (!menu && prompt.isEmpty()) return null

        val rest = rows.filter { !menu || it.second.isEmpty() }.map { it.first }.toMutableList()
        val title = if (rest.isNotEmpty() && screen.firstOrNull { it.isNotBlank() }?.trim() == rest[0] && PAIR.find(rest[0]) == null) rest.removeAt(0) else ""
        return GuidedScreen(title, if (menu) options else emptyList(), rest.map { l ->
            val p = PAIR.find(l)
            if (p != null) GuidedScreen.Line(p.groupValues[1].trim(), p.groupValues[2].trim()) else GuidedScreen.Line("", l)
        }, keys, prompt, value)
    }

    private fun option(s: String): GuidedScreen.Option? {
        val m = NUMBER.find(s) ?: LETTER.find(s) ?: return null
        val label = m.groupValues[2].trim()
        return if (label.length > 40) null else GuidedScreen.Option(m.groupValues[1], label)
    }

    /** «SPED DIRETTA» diventa «Sped diretta»; sigle con punti o cifre restano come sono. */
    fun readable(s: String): String {
        if (s.any { it.isLowerCase() }) return s
        val t = s.split(' ').joinToString(" ") { w -> if (w.any { it.isDigit() || it == '.' } || w.length < 2) w else w.lowercase() }
        return t.replaceFirstChar { it.uppercase() }
    }
}
