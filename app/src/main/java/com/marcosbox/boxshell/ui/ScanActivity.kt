package com.marcosbox.boxshell.ui

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.ImageFormat
import android.graphics.Matrix
import android.graphics.SurfaceTexture
import android.hardware.camera2.CameraAccessException
import android.hardware.camera2.CameraCaptureSession
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraDevice
import android.hardware.camera2.CameraManager
import android.hardware.camera2.CaptureRequest
import android.media.ImageReader
import android.os.Bundle
import android.os.Handler
import android.os.HandlerThread
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.util.Size
import android.view.Surface
import android.view.TextureView
import android.view.View
import android.widget.FrameLayout
import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.MultiFormatReader
import com.google.zxing.PlanarYUVLuminanceSource
import com.google.zxing.ReaderException
import com.google.zxing.common.HybridBinarizer
import com.marcosbox.boxshell.R

/** Legge un codice con la fotocamera. Accetta anche il lettore dei palmari, che scrive nel campo in basso. */
class ScanActivity : BaseActivity() {
    private lateinit var ui: Ui
    private lateinit var preview: TextureView
    private lateinit var message: android.widget.TextView
    private var thread: HandlerThread? = null
    private var handler: Handler? = null
    private var camera: CameraDevice? = null
    private var session: CameraCaptureSession? = null
    private var reader: ImageReader? = null
    private var request: CaptureRequest.Builder? = null
    private var torch = false
    private var found = false
    private var asked = false

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        ui = Ui(this)
        val qr = intent.getBooleanExtra("qr", false)
        preview = TextureView(this)
        preview.surfaceTextureListener = object : TextureView.SurfaceTextureListener {
            override fun onSurfaceTextureAvailable(s: SurfaceTexture, w: Int, h: Int) = open()
            override fun onSurfaceTextureSizeChanged(s: SurfaceTexture, w: Int, h: Int) = fit()
            override fun onSurfaceTextureDestroyed(s: SurfaceTexture) = true
            override fun onSurfaceTextureUpdated(s: SurfaceTexture) {}
        }
        message = ui.text("", 16f, -1).apply { visibility = View.GONE; setPadding(ui.dp(24), ui.dp(24), ui.dp(24), ui.dp(24)); gravity = android.view.Gravity.CENTER }
        val view = FrameLayout(this).apply {
            setBackgroundColor(0xFF000000.toInt())
            addView(preview, FrameLayout.LayoutParams(-1, -1))
            addView(message, FrameLayout.LayoutParams(-1, -1))
            layoutParams = ui.lp(h = 0, weight = 1f)
        }
        val field = ui.field(getString(R.string.scan_reader), "", InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS)
        field.edit.showSoftInputOnFocus = false
        field.edit.setOnEditorActionListener { _, _, _ -> if (field.value.isNotBlank()) result(field.value.trim()); true }
        val send = Runnable { if (field.value.isNotBlank()) result(field.value.trim()) }
        field.edit.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            // Il lettore scrive tutto in un attimo: quando si ferma il codice è completo.
            override fun afterTextChanged(s: Editable?) { field.edit.removeCallbacks(send); field.edit.postDelayed(send, 500) }
        })
        field.view.layoutParams = ui.lp(l = 16, t = 4, r = 16, b = 16)
        val light = ui.button(getString(R.string.scan_light)) { torch = !torch; light() }.apply { layoutParams = ui.lp(-2) }
        val root = ui.column(ui.header(getString(if (qr) R.string.qr_read else R.string.scan_code), light), view, field.view)
        root.setBackgroundColor(ui.bg)
        ui.setContent(root, ui.bg)
        field.edit.requestFocus()
    }

    override fun onResume() { super.onResume(); if (preview.isAvailable) open() }
    override fun onPause() { super.onPause(); closeCamera() }

    private fun result(text: String) {
        if (found) return
        found = true
        setResult(RESULT_OK, Intent().putExtra("text", text))
        finish()
    }

    private fun say(s: Int) { message.setText(s); message.visibility = View.VISIBLE }

    override fun onRequestPermissionsResult(code: Int, names: Array<out String>, results: IntArray) {
        if (results.firstOrNull() == PackageManager.PERMISSION_GRANTED) { message.visibility = View.GONE; if (preview.isAvailable) open() } else say(R.string.scan_denied)
    }

    private lateinit var size: Size
    private var turn = 90

    @SuppressLint("MissingPermission")
    private fun open() {
        if (camera != null || thread != null) return
        if (checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            if (!asked) { asked = true; requestPermissions(arrayOf(Manifest.permission.CAMERA), 1) }
            return
        }
        val m = getSystemService(Context.CAMERA_SERVICE) as CameraManager
        try {
            val ids = m.cameraIdList
            val id = ids.firstOrNull { m.getCameraCharacteristics(it).get(CameraCharacteristics.LENS_FACING) == CameraCharacteristics.LENS_FACING_BACK } ?: ids.firstOrNull()
            if (id == null) { say(R.string.scan_none); return }
            val c = m.getCameraCharacteristics(id)
            turn = c.get(CameraCharacteristics.SENSOR_ORIENTATION) ?: 90
            val sizes = c.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP)?.getOutputSizes(ImageFormat.YUV_420_888) ?: emptyArray()
            // Abbastanza nitida per i codici fitti, abbastanza piccola per leggerne molte al secondo.
            size = sizes.filter { it.width.toLong() * it.height <= 1920L * 1080 }.maxByOrNull { it.width.toLong() * it.height } ?: sizes.minByOrNull { it.width.toLong() * it.height } ?: Size(640, 480)
            val t = HandlerThread("fotocamera").apply { start() }
            thread = t
            val h = Handler(t.looper)
            handler = h
            val hints = mapOf(DecodeHintType.TRY_HARDER to true, DecodeHintType.POSSIBLE_FORMATS to if (intent.getBooleanExtra("qr", false)) listOf(BarcodeFormat.QR_CODE) else
                listOf(BarcodeFormat.EAN_13, BarcodeFormat.EAN_8, BarcodeFormat.UPC_A, BarcodeFormat.UPC_E, BarcodeFormat.CODE_128, BarcodeFormat.CODE_39, BarcodeFormat.CODE_93,
                    BarcodeFormat.ITF, BarcodeFormat.CODABAR, BarcodeFormat.QR_CODE, BarcodeFormat.DATA_MATRIX))
            val decoder = MultiFormatReader().apply { setHints(hints) }
            var frame = 0
            reader = ImageReader.newInstance(size.width, size.height, ImageFormat.YUV_420_888, 2).apply {
                setOnImageAvailableListener({ r ->
                    val img = try { r.acquireLatestImage() } catch (e: IllegalStateException) { null } ?: return@setOnImageAvailableListener
                    val text = try {
                        val p = img.planes[0]
                        val data = ByteArray(p.buffer.remaining()).also { p.buffer.get(it) }
                        // I codici a barre si leggono per righe: un fotogramma su due viene ruotato, così vanno bene in entrambi i versi.
                        Decoder.decode(decoder, data, p.rowStride, img.width, img.height, frame++ % 2 == 1)
                    } finally { img.close() }
                    if (text != null) runOnUiThread { result(text) }
                }, h)
            }
            fit()
            m.openCamera(id, object : CameraDevice.StateCallback() {
                override fun onOpened(d: CameraDevice) { camera = d; start(d) }
                override fun onDisconnected(d: CameraDevice) { d.close() }
                override fun onError(d: CameraDevice, e: Int) { d.close(); runOnUiThread { say(R.string.scan_none) } }
            }, h)
        } catch (e: CameraAccessException) { say(R.string.scan_none) } catch (e: RuntimeException) { say(R.string.scan_none) }
    }

    private fun start(d: CameraDevice) {
        val tex = preview.surfaceTexture ?: return
        val out = reader?.surface ?: return
        try {
            tex.setDefaultBufferSize(size.width, size.height)
            val screen = Surface(tex)
            val q = d.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW)
            q.addTarget(screen); q.addTarget(out)
            q.set(CaptureRequest.CONTROL_AF_MODE, CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_PICTURE)
            request = q
            @Suppress("DEPRECATION") d.createCaptureSession(listOf(screen, out), object : CameraCaptureSession.StateCallback() {
                override fun onConfigured(s: CameraCaptureSession) { session = s; light() }
                override fun onConfigureFailed(s: CameraCaptureSession) { runOnUiThread { say(R.string.scan_none) } }
            }, handler)
        } catch (e: CameraAccessException) { runOnUiThread { say(R.string.scan_none) } } catch (e: IllegalStateException) { /* chiusa nel frattempo */ }
    }

    private fun light() {
        val q = request ?: return
        q.set(CaptureRequest.FLASH_MODE, if (torch) CaptureRequest.FLASH_MODE_TORCH else CaptureRequest.FLASH_MODE_OFF)
        try { session?.setRepeatingRequest(q.build(), null, handler) } catch (e: CameraAccessException) {} catch (e: IllegalStateException) {}
    }

    /** L'anteprima riempie lo spazio senza deformarsi. */
    private fun fit() {
        if (!this::size.isInitialized || preview.width == 0) return
        val w = preview.width.toFloat(); val h = preview.height.toFloat()
        val screen = when (@Suppress("DEPRECATION") windowManager.defaultDisplay.rotation) { Surface.ROTATION_90 -> 90; Surface.ROTATION_180 -> 180; Surface.ROTATION_270 -> 270; else -> 0 }
        val side = (turn - screen + 360) % 180 == 90
        val pw = (if (side) size.height else size.width).toFloat(); val ph = (if (side) size.width else size.height).toFloat()
        val k = maxOf(w / pw, h / ph)
        val m = Matrix()
        if (screen % 180 == 0) m.setScale(pw * k / w, ph * k / h, w / 2, h / 2) else {
            // Con lo schermo girato la texture arriva comunque dritta per il verso naturale del dispositivo.
            m.postScale(ph * k / w, pw * k / h, w / 2, h / 2)
            m.postRotate((screen - 180).toFloat(), w / 2, h / 2)
        }
        preview.setTransform(m)
    }

    private fun closeCamera() {
        try { session?.close() } catch (e: RuntimeException) {}
        camera?.close(); reader?.close()
        thread?.quitSafely()
        session = null; camera = null; reader = null; thread = null; handler = null; request = null
    }

    companion object {
        fun available(c: Context) = c.packageManager.hasSystemFeature(PackageManager.FEATURE_CAMERA_ANY)
    }
}

/** Legge un codice da un fotogramma in bianco e nero. */
object Decoder {
    fun decode(r: MultiFormatReader, y: ByteArray, stride: Int, w: Int, h: Int, rotate: Boolean): String? {
        val src = if (!rotate) PlanarYUVLuminanceSource(y, stride, h, 0, 0, w, h, false) else {
            val o = ByteArray(w * h)
            for (r1 in 0 until h) { val row = r1 * stride; for (c in 0 until w) o[c * h + (h - 1 - r1)] = y[row + c] }
            PlanarYUVLuminanceSource(o, h, w, 0, 0, h, w, false)
        }
        return try { r.decodeWithState(BinaryBitmap(HybridBinarizer(src))).text } catch (e: ReaderException) { null } finally { r.reset() }
    }
}
