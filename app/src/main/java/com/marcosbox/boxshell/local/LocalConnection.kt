package com.marcosbox.boxshell.local

import android.content.Context
import android.os.ParcelFileDescriptor
import android.system.ErrnoException
import android.system.Os
import android.system.OsConstants
import android.system.StructPollfd
import com.marcosbox.boxshell.ssh.CancelledException
import com.marcosbox.boxshell.ssh.Connection
import com.marcosbox.boxshell.ssh.SshConnection
import java.io.File
import java.io.FileDescriptor
import java.io.IOException
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.RejectedExecutionException
import java.util.concurrent.TimeUnit

/** La shell di Android su questo dispositivo, con i permessi dell'app e senza passare dalla rete. */
class LocalConnection(private val ctx: Context, private val sink: SshConnection.Sink) : Connection {
    private val writer = Executors.newSingleThreadExecutor { r -> Thread(r, "local-write").apply { isDaemon = true } }
    private val exited = CountDownLatch(1)
    @Volatile private var exitCode = 0
    @Volatile private var closing = false
    private lateinit var pty: ParcelFileDescriptor

    /** Un byte qui sveglia chi aspetta sul terminale: non viene mai letto, quindi vale per tutti e per sempre. */
    private var wake: Array<FileDescriptor>? = null

    override fun connect(cols: Int, rows: Int) {
        val home = File(ctx.filesDir, "home").apply { mkdirs() }
        val env = HashMap(System.getenv())
        env["TERM"] = "xterm-256color"
        env["COLORTERM"] = "truecolor"
        env["HOME"] = home.path
        env["TMPDIR"] = ctx.cacheDir.path
        env["SHELL"] = SHELL
        if (env["PATH"].isNullOrEmpty()) env["PATH"] = "/system/bin:/system/xbin:/vendor/bin"
        val pipe = Os.pipe()
        val pid = IntArray(1)
        val fd = Pty.start(SHELL, home.path, env.map { "${it.key}=${it.value}" }.toTypedArray(), cols, rows, pid)
        if (fd < 0) {
            pipe.forEach { Os.close(it) }
            writer.shutdown()
            throw IOException("$SHELL: " + Os.strerror(-fd))
        }
        pty = ParcelFileDescriptor.adoptFd(fd)
        synchronized(this) { wake = pipe }
        Thread({ exitCode = Pty.waitFor(pid[0]); exited.countDown(); wakeUp() }, "local-wait").apply { isDaemon = true }.start()
        Thread({ read(pipe[0]) }, "local-read").apply { isDaemon = true }.start()
        if (closing) { wakeUp(); throw CancelledException() }
    }

    private fun wakeUp() = synchronized(this) {
        wake?.let { try { Os.write(it[1], byteArrayOf(1), 0, 1) } catch (_: Exception) { } }
        Unit
    }

    /** Aspetta che il terminale sia pronto per [event]; false se nel frattempo è arrivata la sveglia. */
    private fun ready(event: Int, alarm: FileDescriptor): Boolean {
        val p = StructPollfd().apply { fd = pty.fileDescriptor; events = event.toShort() }
        val w = StructPollfd().apply { fd = alarm; events = OsConstants.POLLIN.toShort() }
        while (true) {
            try { Os.poll(arrayOf(p, w), -1) } catch (e: ErrnoException) { if (e.errno == OsConstants.EINTR) continue else throw e }
            return w.revents.toInt() == 0
        }
    }

    private fun read(alarm: FileDescriptor) {
        val buf = ByteArray(32 * 1024)
        var last = 256
        try {
            while (!closing) {
                val awake = !ready(OsConstants.POLLIN, alarm)
                // Finita la shell si consegna quello che resta da leggere, senza inseguire i programmi lasciati in background.
                if (awake && last-- == 0) break
                val n = try { Os.read(pty.fileDescriptor, buf, 0, buf.size) } catch (e: ErrnoException) {
                    if (e.errno == OsConstants.EINTR) continue
                    if (e.errno == OsConstants.EAGAIN && !awake) continue
                    break // EIO: nessuno ha più il terminale aperto
                }
                if (n <= 0) break
                if (!closing) sink.data(buf, 0, n)
            }
        } catch (_: Exception) { }
        // Chi sta scrivendo si ferma prima che i descrittori vengano chiusi: il sistema potrebbe riusarne il numero.
        wakeUp()
        writer.shutdown()
        try { writer.awaitTermination(5, TimeUnit.SECONDS) } catch (_: InterruptedException) { }
        // Chiudendo il terminale Android manda SIGHUP alla shell e al programma in uso.
        try { pty.close() } catch (_: Exception) { }
        exited.await()
        synchronized(this) { wake?.forEach { try { Os.close(it) } catch (_: Exception) { } }; wake = null }
        if (!closing) sink.closed(exitCode)
    }

    override fun write(data: ByteArray) = submit {
        val alarm = synchronized(this) { wake?.get(0) } ?: return@submit
        var off = 0
        while (off < data.size && ready(OsConstants.POLLOUT, alarm)) {
            off += try { Os.write(pty.fileDescriptor, data, off, data.size - off) } catch (e: ErrnoException) {
                if (e.errno == OsConstants.EAGAIN || e.errno == OsConstants.EINTR) 0 else throw e
            }
        }
    }

    override fun resize(cols: Int, rows: Int) = submit { if (this::pty.isInitialized) Pty.resize(pty.fd, cols, rows) }

    private fun submit(block: () -> Unit) {
        try {
            writer.execute { try { block() } catch (_: Exception) { /* la chiusura arriva dal thread di lettura */ } }
        } catch (_: RejectedExecutionException) { }
    }

    override fun disconnect() {
        closing = true
        wakeUp()
    }

    private companion object { const val SHELL = "/system/bin/sh" }
}
