package com.marcosbox.boxshell

import com.marcosbox.boxshell.term.GuidedScreen.Option
import com.marcosbox.boxshell.term.Trail
import org.junit.Assert.assertEquals
import org.junit.Test

class TrailTest {
    private val root = listOf(Option("1", "MAGAZZINO"), Option("7", "UTILITY"))
    private val depot = listOf(Option("1", "SPOSTA ARTICOLO"), Option("4", "RICERCA ARTICOLO"))
    private val ask = listOf(Option("1", "CONFERMA"), Option("2", "ANNULLA"))
    private fun Trail.keys() = path.joinToString("") { it.choice.key }

    @Test fun percorso_e_ritorno() {
        val t = Trail()
        t.seen(root); t.chosen(root, root[0], root)
        t.seen(root) // l'eco della scelta: il menu è ancora sullo schermo
        assertEquals("1", t.keys())
        t.seen(depot); t.chosen(depot, depot[1], root); t.seen(null)
        assertEquals("14", t.keys())
        t.seen(depot); assertEquals("1", t.keys())
        t.seen(root); assertEquals("", t.keys())
    }

    @Test fun dati_e_conferme_restano_fuori() {
        val t = Trail()
        t.chosen(root, root[0], root); t.seen(depot); t.chosen(depot, depot[0], root); t.seen(null)
        t.entered(); t.seen(ask); t.chosen(ask, ask[1], root)
        assertEquals("11", t.keys())
        t.seen(depot); t.chosen(depot, depot[1], root)
        assertEquals("14", t.keys())
        val u = Trail(); u.chosen(root, root[0], root); u.seen(ask); u.chosen(ask, ask[0], root); u.seen(depot); u.chosen(depot, depot[0], root)
        assertEquals("1", u.keys())
    }

    @Test fun menu_sconosciuto_non_parte() {
        val t = Trail()
        t.chosen(depot, depot[0], root)
        assertEquals("", t.keys())
        t.entered(); t.chosen(root, root[1], root)
        assertEquals("7", t.keys())
    }
}
