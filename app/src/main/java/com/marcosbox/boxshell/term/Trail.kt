package com.marcosbox.boxshell.term

/**
 * Le voci di menu scelte per arrivare alla schermata attuale, a partire dal menu principale.
 * Serve a tornarci dopo una caduta di linea. Restano fuori i dati scritti e le voci che potrebbero eseguire qualcosa:
 * da lì in poi il percorso si ferma.
 */
class Trail {
    data class Step(val menu: List<GuidedScreen.Option>, val choice: GuidedScreen.Option)

    private val steps = ArrayList<Step>()
    /** Dopo l'ultima scelta è comparsa un'altra schermata. */
    private var left = false
    /** Dopo l'ultima scelta sono stati inviati dei dati: i menu successivi non si raggiungono con le sole scelte. */
    private var broken = false

    val path: List<Step> get() = steps.toList()

    fun clear() { steps.clear(); left = false; broken = false }

    fun chosen(menu: List<GuidedScreen.Option>, choice: GuidedScreen.Option, root: List<GuidedScreen.Option>?) {
        cut(steps.indexOfFirst { it.menu == menu })
        if (steps.isEmpty() && menu != root) return
        if (steps.isEmpty()) broken = false
        if (broken) return
        if (ACTION.containsMatchIn(choice.label)) { broken = true; return }
        steps.add(Step(menu, choice))
        left = false
    }

    /** Invio su una schermata che non è un menu. */
    fun entered() { broken = true }

    /** Schermata comparsa: [menu] è null se non è un menu. */
    fun seen(menu: List<GuidedScreen.Option>?) {
        val last = steps.lastOrNull() ?: return
        val i = if (menu == null) -1 else steps.indexOfFirst { it.menu == menu }
        if (i < 0) { left = true; return }
        // Subito dopo la scelta il menu è ancora lì: non vuol dire esserci tornati.
        if (steps[i] !== last || left) cut(i)
    }

    private fun cut(i: Int) {
        if (i < 0) return
        while (steps.size > i) steps.removeAt(steps.size - 1)
        left = true // la schermata attuale viene già dopo l'ultima scelta rimasta
        broken = false
    }

    private companion object {
        val ACTION = Regex("(?i)\\b(conferm\\p{L}*|salva\\p{L}*|registra\\p{L}*|stampa|ristampa|elimina\\p{L}*|cancella\\p{L}*|invia\\p{L}*|chiudi|chiusura|esegui|avvia|s[iì]|ok|yes|confirm|save|print|reprint|delete|remove|send|submit|post|close|run|start)(?!\\p{L})")
    }
}
