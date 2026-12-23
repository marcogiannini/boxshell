package com.marcosbox.boxshell.session

import android.content.Context
import android.os.Handler
import android.os.Looper
import com.marcosbox.boxshell.data.Host

/** Elenco delle sessioni aperte. Si modifica solo dal thread principale. */
object Sessions {
    val main = Handler(Looper.getMainLooper())
    private val list = ArrayList<TermSession>()
    private val observers = LinkedHashSet<() -> Unit>()
    private lateinit var ctx: Context
    var current: TermSession? = null

    val all: List<TermSession> get() = list.toList()

    fun init(c: Context) { ctx = c }

    fun open(host: Host): TermSession {
        val s = TermSession(host)
        list.add(s)
        current = s
        s.connect()
        return s
    }

    fun remove(s: TermSession) {
        val i = list.indexOf(s)
        if (i < 0) return
        list.removeAt(i)
        s.dispose()
        if (current === s) current = list.getOrNull(minOf(i, list.size - 1))
        changed()
    }

    fun removeAll() {
        val l = all
        list.clear()
        current = null
        l.forEach { it.dispose() }
        changed()
    }

    fun observe(o: () -> Unit) { observers.add(o) }
    fun unobserve(o: () -> Unit) { observers.remove(o) }

    private val notify = Runnable {
        SessionService.sync(ctx)
        observers.toList().forEach { it() }
    }

    /** Si può chiamare da qualsiasi thread; più richieste vicine vengono accorpate. */
    fun changed() {
        main.removeCallbacks(notify)
        main.post(notify)
    }
}
