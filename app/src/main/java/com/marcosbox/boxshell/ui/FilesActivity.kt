package com.marcosbox.boxshell.ui

import android.app.AlertDialog
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import android.text.format.DateUtils
import android.text.format.Formatter
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.ProgressBar
import com.jcraft.jsch.ChannelSftp
import com.jcraft.jsch.SftpATTRS
import com.jcraft.jsch.SftpException
import com.marcosbox.boxshell.R
import com.marcosbox.boxshell.session.Sessions
import com.marcosbox.boxshell.session.TermSession
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.util.concurrent.Executors

/** File del server: sfoglia, scarica, carica, rinomina, elimina. Usa la connessione già aperta del terminale. */
class FilesActivity : BaseActivity() {
    private lateinit var ui: Ui
    private lateinit var list: LinearLayout
    private lateinit var where: android.widget.TextView
    private var session: TermSession? = null
    private val worker = Executors.newSingleThreadExecutor { r -> Thread(r, "sftp") }
    /** Si tocca solo dal thread di lavoro. */
    private var channel: ChannelSftp? = null
    private var path = ""
    private var pending: Entry? = null

    private class Entry(val name: String, val dir: Boolean, val link: Boolean, val size: Long, val time: Long)

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        ui = Ui(this)
        session = Sessions.current
        val up = ui.button(getString(R.string.upload), primary = true) { pick() }.apply { layoutParams = ui.lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f, r = 8) }
        val folder = ui.button(getString(R.string.new_folder)) { newFolder() }.apply { layoutParams = ui.lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f) }
        val body = ui.page(ui.header(getString(R.string.files)), ui.row(up, folder).apply { layoutParams = ui.lp(l = 16, t = 8, r = 16, b = 12) })
        where = ui.text("", 14f, ui.muted, mono = true).apply { layoutParams = ui.lp(l = 4, t = 4, r = 4, b = 8) }
        list = ui.column()
        body.addView(where)
        body.addView(list)
        if (session == null) { finish(); return }
        open(b?.getString("path") ?: "")
    }

    override fun onSaveInstanceState(out: Bundle) { super.onSaveInstanceState(out); out.putString("path", path) }

    override fun onDestroy() {
        super.onDestroy()
        worker.execute { channel?.disconnect() }
        worker.shutdown()
    }

    // --- lavoro in secondo piano ----------------------------------------------------

    private fun sftp(): ChannelSftp {
        channel?.takeIf { it.isConnected }?.let { return it }
        return (session ?: throw IOException("closed")).sftp().also { channel = it }
    }

    private fun run(work: (ChannelSftp) -> (() -> Unit)?) {
        worker.execute {
            val then = try { work(sftp()) } catch (e: Exception) { { fail(e) } }
            if (then != null) runOnUiThread { if (!isDestroyed) then() }
        }
    }

    private fun fail(e: Exception) {
        val msg = when {
            e is SftpException && e.id == ChannelSftp.SSH_FX_PERMISSION_DENIED -> getString(R.string.sftp_denied)
            e is SftpException && e.id == ChannelSftp.SSH_FX_NO_SUCH_FILE -> getString(R.string.sftp_missing)
            e is IOException && e.message == "closed" -> getString(R.string.sftp_closed)
            else -> e.cause?.message ?: e.message ?: e.javaClass.simpleName
        }
        AlertDialog.Builder(this).setTitle(R.string.sftp_failed).setMessage(msg).setPositiveButton(R.string.close, null).show()
        if (list.childCount == 0) list.addView(ui.button(getString(R.string.retry)) { open(path) })
    }

    // --- elenco -----------------------------------------------------------------------

    private fun open(target: String) {
        list.removeAllViews()
        list.addView(ProgressBar(this).apply { layoutParams = ui.lp(ui.dp(48), ui.dp(48), t = 24) })
        run2(target)
    }

    private fun run2(target: String) = run { c ->
        try {
            val real = if (target.isEmpty()) c.home ?: c.pwd() else c.realpath(quote(target))
            val found = ArrayList<ChannelSftp.LsEntry>()
            c.ls(quote(real)) { e -> if (e.filename != "." && e.filename != "..") found.add(e); ChannelSftp.LsEntrySelector.CONTINUE }
            // Un collegamento può puntare a una cartella: va seguito per saperlo. Solo a elenco finito,
            // perché JSch usa la stessa memoria per leggere l'elenco e per le altre richieste.
            val out = found.mapTo(ArrayList()) { e ->
                val a: SftpATTRS = e.attrs
                val dir = a.isDir || a.isLink && try { c.stat(quote(join(real, e.filename))).isDir } catch (x: SftpException) { false }
                Entry(e.filename, dir, a.isLink, a.size, a.mTime.toLong() * 1000)
            }
            out.sortWith(compareByDescending<Entry> { it.dir }.thenBy { it.name.startsWith(".") }.thenBy { it.name.lowercase() });
            { path = real; show(out) }
        } catch (e: Exception) { { list.removeAllViews(); fail(e) } }
    }

    private fun show(entries: List<Entry>) {
        where.text = path
        list.removeAllViews()
        if (path != "/") list.addView(line("..", getString(R.string.parent_folder), R.drawable.ic_folder, null) { open(path.trimEnd('/').substringBeforeLast('/').ifEmpty { "/" }) })
        if (entries.isEmpty()) list.addView(ui.note(getString(R.string.empty_folder)))
        for (e in entries.take(MAX)) {
            val date = DateUtils.formatDateTime(this, e.time, DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_TIME or DateUtils.FORMAT_ABBREV_ALL)
            val info = if (e.dir) date else Formatter.formatShortFileSize(this, e.size) + " · " + date
            list.addView(line(e.name, info, if (e.dir) R.drawable.ic_folder else R.drawable.ic_file, { menu(e) }) { if (e.dir) open(join(path, e.name)) else menu(e) })
        }
        if (entries.size > MAX) list.addView(ui.note(getString(R.string.too_many_files, MAX, entries.size)))
    }

    private fun line(name: String, info: String, icon: Int, more: (() -> Unit)?, tap: () -> Unit): View {
        val img = android.widget.ImageView(this).apply {
            setImageResource(icon)
            imageTintList = android.content.res.ColorStateList.valueOf(if (icon == R.drawable.ic_folder) ui.accent else ui.muted)
            layoutParams = ui.lp(ui.dp(24), ui.dp(24), r = 14)
        }
        val texts = ui.column(ui.oneLine(ui.text(name, 16f)), ui.oneLine(ui.text(info, 13f, ui.muted))).apply { layoutParams = ui.lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f) }
        val r = ui.row(img, texts)
        if (more != null) r.addView(ui.icon(R.drawable.ic_more, R.string.menu, ui.muted) { more() })
        return r.apply {
            background = ui.ripple(null, 10)
            minimumHeight = ui.dp(56)
            setPadding(ui.dp(8), ui.dp(4), 0, ui.dp(4))
            setOnClickListener { tap() }
            if (more != null) setOnLongClickListener { more(); true }
        }
    }

    private fun menu(e: Entry) {
        val items = ArrayList<Pair<Int, () -> Unit>>()
        if (!e.dir) items.add(R.string.download to { save(e) })
        items.add(R.string.rename to { ui.ask(R.string.rename, e.name) { n -> if (valid(n) && n.trim() != e.name) change { c -> c.rename(quote(join(path, e.name)), quote(join(path, n.trim()))) } } })
        items.add(R.string.copy_path to { ui.copy(join(path, e.name)) })
        items.add(R.string.delete to {
            ui.confirm(getString(R.string.delete_file_title, e.name), getString(if (e.dir && !e.link) R.string.delete_folder_text else R.string.delete_file_text), R.string.delete) {
                change { c -> val p = quote(join(path, e.name)); if (e.dir && !e.link) c.rmdir(p) else c.rm(p) }
            }
        })
        AlertDialog.Builder(this).setTitle(e.name).setItems(items.map { getString(it.first) }.toTypedArray()) { _, i -> items[i].second() }.show()
    }

    private fun valid(n: String): Boolean {
        val ok = n.isNotBlank() && '/' !in n && n.trim() != "." && n.trim() != ".."
        if (!ok) ui.toast(R.string.bad_name)
        return ok
    }

    private fun change(work: (ChannelSftp) -> Unit) = run { c -> work(c); { open(path) } }

    private fun newFolder() = ui.ask(R.string.new_folder, "") { n -> if (valid(n)) change { c -> c.mkdir(quote(join(path, n.trim()))) } }

    // --- trasferimenti --------------------------------------------------------------------

    private fun save(e: Entry) {
        pending = e
        start(Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("application/octet-stream").putExtra(Intent.EXTRA_TITLE, e.name), 1)
    }

    private fun pick() = start(Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*").putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true), 2)

    private fun start(i: Intent, code: Int) {
        try { @Suppress("DEPRECATION") startActivityForResult(i, code) } catch (e: android.content.ActivityNotFoundException) { ui.toast(R.string.no_picker) }
    }

    override fun onActivityResult(req: Int, res: Int, data: Intent?) {
        if (res != RESULT_OK || data == null) return
        if (req == 1) {
            val e = pending ?: return
            val uri = data.data ?: return
            val from = join(path, e.name)
            transfer(getString(R.string.downloading, e.name), R.string.downloaded) { c, p ->
                try {
                    c.get(quote(from)).use { i -> (contentResolver.openOutputStream(uri, "wt") ?: throw IOException()).use { o -> copy(i, o, e.size, p) } }
                } catch (x: Exception) {
                    // Un file a metà sembrerebbe buono: meglio toglierlo.
                    try { android.provider.DocumentsContract.deleteDocument(contentResolver, uri) } catch (_: Exception) { }
                    throw x
                }
            }
        } else if (req == 2) {
            val many = data.clipData
            val uris = if (many != null) (0 until many.itemCount).map { many.getItemAt(it).uri } else listOfNotNull(data.data)
            send(uris.map { it to about(it) })
        }
    }

    private class Local(val name: String, val size: Long)

    private fun about(uri: Uri): Local {
        var name = ""
        var size = -1L
        try { contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { c ->
            if (c.moveToFirst()) { name = c.getString(0) ?: ""; if (!c.isNull(1)) size = c.getLong(1) }
        } } catch (e: RuntimeException) { }
        return Local(name.replace('/', '_').ifBlank { "file" }, size)
    }

    private fun send(files: List<Pair<Uri, Local>>) {
        if (files.isEmpty()) return
        val dir = path
        run { c ->
            val old = files.filter { (_, f) -> try { c.lstat(quote(join(dir, f.name))); true } catch (e: SftpException) { false } }.map { it.second.name };
            { if (old.isEmpty()) upload(dir, files) else ui.confirm(getString(R.string.overwrite_title), old.joinToString("\n"), R.string.overwrite) { upload(dir, files) } }
        }
    }

    private fun upload(dir: String, files: List<Pair<Uri, Local>>) =
        transfer(if (files.size == 1) getString(R.string.uploading, files[0].second.name) else getString(R.string.uploading_n, files.size), R.string.uploaded) { c, p ->
            for ((uri, f) in files) {
                val to = join(dir, f.name)
                // Si scrive in un file provvisorio: se la linea cade, quello vecchio resta intero.
                val tmp = join(dir, ".${f.name}.boxshell")
                p.name = f.name
                try {
                    (contentResolver.openInputStream(uri) ?: throw IOException()).use { i -> c.put(quote(tmp)).use { o -> copy(i, o, f.size, p) } }
                    try { val old = c.stat(quote(to)); c.chmod(old.permissions and 4095, quote(tmp)); c.rm(quote(to)) } catch (e: SftpException) { if (e.id != ChannelSftp.SSH_FX_NO_SUCH_FILE) throw e }
                    c.rename(quote(tmp), quote(to))
                } catch (x: Exception) {
                    try { if (c.isConnected) c.rm(quote(tmp)) } catch (_: SftpException) { }
                    throw x
                }
            }
        }

    private class Progress { @Volatile var cancelled = false; @Volatile var percent = -1; @Volatile var name = "" }
    private class Cancelled : IOException()

    private fun copy(i: InputStream, o: OutputStream, size: Long, p: Progress) {
        val buf = ByteArray(32 * 1024)
        var done = 0L
        while (true) {
            if (p.cancelled) throw Cancelled()
            val n = i.read(buf)
            if (n < 0) break
            o.write(buf, 0, n)
            done += n
            p.percent = if (size > 0) (done * 100 / size).toInt().coerceAtMost(100) else -1
        }
    }

    private fun transfer(title: String, doneMessage: Int, work: (ChannelSftp, Progress) -> Unit) {
        val p = Progress()
        val bar = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply { max = 100; isIndeterminate = true }
        val label = ui.text("", 14f, ui.muted)
        val box = ui.column(bar, label).apply { setPadding(ui.dp(24), ui.dp(16), ui.dp(24), 0) }
        val d = AlertDialog.Builder(this).setTitle(title).setView(box).setCancelable(false).setNegativeButton(R.string.cancel) { _, _ -> p.cancelled = true }.show()
        val tick = object : Runnable {
            override fun run() {
                if (!d.isShowing) return
                bar.isIndeterminate = p.percent < 0
                bar.progress = maxOf(0, p.percent)
                label.text = listOf(p.name, if (p.percent >= 0) "${p.percent}%" else "").filter { it.isNotEmpty() }.joinToString("  ")
                bar.postDelayed(this, 200)
            }
        }
        window.addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        tick.run()
        fun end() { window.clearFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON); if (d.isShowing) d.dismiss(); open(path) }
        run { c ->
            try { work(c, p); { end(); ui.toast(doneMessage) } }
            catch (e: Exception) { { end(); if (!p.cancelled) fail(e) } }
        }
    }

    private companion object {
        const val MAX = 1000
        fun join(dir: String, name: String) = if (dir.endsWith("/")) dir + name else "$dir/$name"
        /** JSch interpreta * ? e \ come caratteri speciali. */
        fun quote(p: String) = p.replace("\\", "\\\\").replace("*", "\\*").replace("?", "\\?")
    }
}
