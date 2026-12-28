package com.marcosbox.boxshell.ui

import android.app.AlertDialog
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.text.InputType
import android.view.ViewGroup
import android.widget.LinearLayout
import com.marcosbox.boxshell.R
import com.marcosbox.boxshell.data.Secrets
import com.marcosbox.boxshell.data.Store
import com.marcosbox.boxshell.data.UserKey
import com.marcosbox.boxshell.ssh.SshKeys

/** Chiavi SSH dell'utente. */
class KeysActivity : BaseActivity() {
    private lateinit var ui: Ui
    private lateinit var list: LinearLayout

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        ui = Ui(this)
        val gen = ui.button(getString(R.string.generate), primary = true) { generate() }.apply { layoutParams = ui.lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f, r = 8) }
        val imp = ui.button(getString(R.string.import_key)) { chooseImport() }.apply { layoutParams = ui.lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f) }
        val body = ui.page(ui.titleBar(getString(R.string.keys)), ui.row(gen, imp).apply { layoutParams = ui.lp(l = 16, t = 8, r = 16, b = 12) }, ui.nav(Tab.KEYS))
        list = ui.column()
        body.addView(list)
        build()
    }

    private fun build() {
        list.removeAllViews()
        val keys = Store.keys()
        if (keys.isEmpty()) list.addView(ui.column(
            ui.text(getString(R.string.no_keys_title), 20f, bold = true),
            ui.text(getString(R.string.no_keys_text), 16f, ui.muted).apply { layoutParams = ui.lp(t = 8) },
        ).apply { layoutParams = ui.lp(l = 4, t = 24, r = 4) })
        list.addView(ui.note(getString(R.string.import_formats)).apply { layoutParams = ui.lp(l = 4, t = 12, r = 4, b = 4) })
        for (k in keys) list.addView(ui.card(
            ui.text(k.name, 17f, bold = true),
            ui.text(k.type + if (k.hasPassphrase) " · " + getString(R.string.with_passphrase) else "", 14f, ui.muted),
            ui.text(k.fingerprint, 12f, ui.muted, mono = true).apply { layoutParams = ui.lp(t = 6) },
            ui.row(
                ui.button(getString(R.string.copy_public)) { ui.copy(k.publicKey) }.apply { layoutParams = ui.lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f, r = 8) },
                ui.icon(R.drawable.ic_share, R.string.share_public) {
                    startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, k.publicKey), null))
                },
                ui.icon(R.drawable.ic_delete, R.string.delete, ui.danger) {
                    ui.confirm(getString(R.string.delete_key_title, k.name), getString(R.string.delete_key_text), R.string.delete) { Store.removeKey(k.id); build() }
                },
            ).apply { layoutParams = ui.lp(t = 12) },
        ).apply { if (k === keys.first()) (layoutParams as LinearLayout.LayoutParams).topMargin = ui.dp(12) })
    }

    private fun secretField(label: Int) = ui.field(getString(label), "", InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD)

    /** Marca e modello: Android non dà alle app il nome di rete del telefono. */
    private fun deviceName(): String {
        val model = Build.MODEL.orEmpty().trim()
        val brand = Build.MANUFACTURER.orEmpty().trim().replaceFirstChar { it.uppercase() }
        return when {
            model.isEmpty() -> getString(R.string.key_default_name)
            model.startsWith(brand, true) -> model
            else -> "$brand $model"
        }
    }

    /** Aggiunge un numero se c'è già una chiave con lo stesso nome. */
    private fun freeName(base: String): String {
        val used = Store.keys().map { it.name.lowercase() }
        return if (base.lowercase() !in used) base else generateSequence(2) { it + 1 }.map { "$base $it" }.first { it.lowercase() !in used }
    }

    private fun generate() {
        var type = SshKeys.Type.ED25519
        val name = ui.field(getString(R.string.key_name), freeName(deviceName()), InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS)
        val pass = secretField(R.string.passphrase_optional)
        val again = secretField(R.string.passphrase_again)
        val box = ui.column(name.view, ui.choice(R.string.key_type, SshKeys.Type.values().map { it.name to it.label }, type.name) { type = SshKeys.Type.valueOf(it) }, pass.view, again.view, ui.note(getString(R.string.key_format_note)).apply { layoutParams = ui.lp(l = 4, t = 14) })
            .apply { setPadding(ui.dp(24), 0, ui.dp(24), 0) }
        val d = AlertDialog.Builder(this).setTitle(R.string.generate).setView(android.widget.ScrollView(this).apply { addView(box) })
            .setPositiveButton(R.string.generate, null).setNegativeButton(R.string.cancel, null).create()
        d.show()
        d.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
            val n = name.value.trim()
            if (n.isEmpty()) { name.error(getString(R.string.e_name)); return@setOnClickListener }
            if (pass.value != again.value) { again.error(getString(R.string.e_match)); return@setOnClickListener }
            val p = pass.value.ifEmpty { null }
            d.dismiss()
            work(R.string.generating) { store(n, SshKeys.generate(type, n, p), p) }
        }
    }

    /** Verifica la chiave e la salva cifrata. Va eseguito fuori dal thread principale. */
    private fun store(name: String, data: ByteArray, pass: String?) {
        val i = SshKeys.inspect(data, name, pass)
        Store.putKey(UserKey(java.util.UUID.randomUUID().toString(), name, i.type, i.publicKey, i.fingerprint, i.encrypted, Secrets.encrypt(data)))
    }

    private fun work(title: Int, onError: ((Exception) -> Unit)? = null, block: () -> Unit) {
        val wait = AlertDialog.Builder(this).setMessage(title).setCancelable(false).show()
        Thread({
            val err = try { block(); null } catch (e: Exception) { e }
            runOnUiThread {
                if (isDestroyed) return@runOnUiThread
                wait.dismiss()
                build()
                if (err != null) { if (onError != null) onError(err) else fail(err) }
            }
        }, "keys").start()
    }

    private fun fail(e: Exception) {
        AlertDialog.Builder(this).setTitle(R.string.import_failed).setMessage(getString(R.string.import_failed_text, e.message ?: "")).setPositiveButton(R.string.close, null).show()
    }

    private fun chooseImport() {
        AlertDialog.Builder(this).setTitle(R.string.import_key).setItems(arrayOf(getString(R.string.from_file), getString(R.string.from_clipboard))) { _, i ->
            if (i == 0) try {
                @Suppress("DEPRECATION")
                startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*"), 1)
            } catch (e: android.content.ActivityNotFoundException) { ui.toast(R.string.no_picker) }
            else {
                val t = ui.clipboard()
                if (t.isNullOrBlank()) ui.toast(R.string.clipboard_empty) else import(t.trim().plus("\n").toByteArray(), freeName(getString(R.string.key_imported_name)))
            }
        }.show()
    }

    override fun onActivityResult(req: Int, res: Int, data: Intent?) {
        val uri: Uri = data?.data ?: return
        if (req != 1 || res != RESULT_OK) return
        try {
            val b = (contentResolver.openInputStream(uri) ?: return).use { s ->
                val o = java.io.ByteArrayOutputStream(); val buf = ByteArray(8192)
                while (true) { val n = s.read(buf); if (n < 0) break; o.write(buf, 0, n); if (o.size() > 256 * 1024) throw java.io.IOException(getString(R.string.too_big)) }
                o.toByteArray()
            }
            import(b, freeName(fileName(uri) ?: getString(R.string.key_imported_name)))
        } catch (e: Exception) { fail(e) }
    }

    private fun fileName(uri: Uri): String? = try {
        contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c -> if (c.moveToFirst()) c.getString(0) else null }
            ?.removeSuffix(".ppk")?.removeSuffix(".pem")?.takeIf { it.isNotBlank() }
    } catch (e: RuntimeException) { null }

    private fun import(data: ByteArray, name: String, pass: String? = null) {
        work(R.string.checking, onError = { e ->
            if (e is IllegalArgumentException && e.message == "passphrase") askPassphrase(data, name, pass != null) else fail(e)
        }) { store(name, data, pass) }
    }

    private fun askPassphrase(data: ByteArray, name: String, wrong: Boolean) {
        val f = secretField(if (wrong) R.string.passphrase_wrong else R.string.passphrase_needed)
        val box = ui.column(f.view).apply { setPadding(ui.dp(24), 0, ui.dp(24), 0) }
        AlertDialog.Builder(this).setTitle(name).setView(box)
            .setPositiveButton(R.string.import_key) { _, _ -> import(data, name, f.value) }.setNegativeButton(R.string.cancel, null).show()
    }
}
