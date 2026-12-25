package com.remote.cheques

import android.annotation.SuppressLint
import android.app.KeyguardManager
import android.content.ActivityNotFoundException
import android.net.Uri
import android.os.Bundle
import android.os.SystemClock
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.webkit.JavascriptInterface
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.biometric.BiometricManager.Authenticators
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import org.json.JSONObject
import java.io.File
import java.util.concurrent.Executors

/** The cheque ledger: a page stored in the app, behind the phone's own lock, over an encrypted file. */
class MainActivity : AppCompatActivity() {

    private lateinit var web: WebView
    private lateinit var cover: LinearLayout
    private lateinit var coverText: TextView

    private val cheques by lazy { SecureFile(File(filesDir, "cheques.bin")) }
    private val apiKey by lazy { SecureFile(File(filesDir, "key.bin")) }
    private val reader = ChequeReader()
    private val worker = Executors.newSingleThreadExecutor()

    private var unlocked = false
    private var prompting = false
    private var loaded = false
    private var leftAt = 0L
    /** True while the camera, the gallery or the file picker is open for us. */
    private var picking = false

    private var fileCallback: ValueCallback<Array<Uri>>? = null
    private var csv: Pair<Int, String>? = null

    private val photoDir by lazy { File(cacheDir, "photos") }
    private var photo: Uri? = null

    private val camera = registerForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        picked(if (ok) listOfNotNull(photo) else emptyList())
    }
    private val gallery = registerForActivityResult(ActivityResultContracts.GetMultipleContents()) { picked(it) }
    private val saveCsv = registerForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        picking = false
        val (id, text) = csv ?: return@registerForActivityResult
        csv = null
        val ok = uri != null && runCatching {
            contentResolver.openOutputStream(uri, "wt")!!.use { it.write(text.toByteArray()) }
        }.isSuccess
        reply(id, if (ok) null else "cancelled", "null")
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // No screenshots, and nothing to see in the list of recent apps.
        window.setFlags(WindowManager.LayoutParams.FLAG_SECURE, WindowManager.LayoutParams.FLAG_SECURE)
        photoDir.deleteRecursively()
        web = WebView(this).apply { visibility = View.INVISIBLE }
        cover = buildCover()
        setContentView(FrameLayout(this).apply {
            addView(web, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
            addView(cover, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        })
        setUpWeb()
    }

    override fun onStart() {
        super.onStart()
        val away = SystemClock.elapsedRealtime() - leftAt
        if (unlocked && picking && away < PICK_GRACE_MS) show() else if (!prompting) unlock()
    }

    override fun onStop() {
        super.onStop()
        leftAt = SystemClock.elapsedRealtime()
        hide()
        if (!picking) unlocked = false
    }

    override fun onDestroy() {
        reader.cancel()
        worker.shutdown()
        web.destroy()
        super.onDestroy()
    }

    // Lock

    private fun hide() {
        web.visibility = View.INVISIBLE
        cover.visibility = View.VISIBLE
    }

    private fun show() {
        unlocked = true
        cover.visibility = View.GONE
        web.visibility = View.VISIBLE
        if (!loaded) {
            loaded = true
            web.loadUrl(PAGE)
        }
    }

    private fun unlock() {
        unlocked = false
        hide()
        if (!getSystemService(KeyguardManager::class.java).isDeviceSecure) {
            coverText.setText(R.string.no_lock)
            return
        }
        coverText.setText(R.string.locked)
        prompting = true
        BiometricPrompt(this, ContextCompat.getMainExecutor(this), object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                prompting = false
                show()
            }

            override fun onAuthenticationError(code: Int, message: CharSequence) {
                prompting = false
            }
        }).authenticate(
            BiometricPrompt.PromptInfo.Builder()
                .setTitle(getString(R.string.app_name))
                .setSubtitle(getString(R.string.unlock_hint))
                .setAllowedAuthenticators(Authenticators.BIOMETRIC_WEAK or Authenticators.DEVICE_CREDENTIAL)
                .build()
        )
    }

    private fun buildCover() = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        gravity = Gravity.CENTER
        setBackgroundColor(0xFF00A862.toInt())
        isClickable = true
        val pad = (28 * resources.displayMetrics.density).toInt()
        setPadding(pad, pad, pad, pad)
        coverText = TextView(context).apply {
            textSize = 22f
            gravity = Gravity.CENTER
            setTextColor(0xFF0B0B10.toInt())
        }
        addView(coverText)
        addView(Button(context).apply {
            setText(R.string.unlock)
            setOnClickListener { unlock() }
        }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            topMargin = pad
        })
    }

    // Page

    @SuppressLint("SetJavaScriptEnabled")
    private fun setUpWeb() {
        web.settings.apply {
            javaScriptEnabled = true
            // The page itself never touches the network; only ChequeReader does.
            blockNetworkLoads = true
            allowFileAccess = false
            setGeolocationEnabled(false)
        }
        web.isSaveEnabled = false
        web.addJavascriptInterface(Bridge(), "Phone")
        web.webViewClient = object : WebViewClient() {
            // The page has no links: refuse to go anywhere else, where Phone would be exposed.
            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest) = true
        }
        web.webChromeClient = object : WebChromeClient() {
            override fun onShowFileChooser(
                view: WebView, callback: ValueCallback<Array<Uri>>, params: FileChooserParams
            ): Boolean {
                fileCallback?.onReceiveValue(null)
                fileCallback = callback
                if (params.acceptTypes.any { it.startsWith("image/") }) choosePhotos() else pick { gallery.launch("*/*") }
                return true
            }
        }
    }

    private fun choosePhotos() {
        AlertDialog.Builder(this)
            .setItems(arrayOf(getString(R.string.camera), getString(R.string.gallery))) { _, which ->
                if (which == 1) pick { gallery.launch("image/*") } else pick {
                    photoDir.mkdirs()
                    val file = File.createTempFile("cheque", ".jpg", photoDir)
                    val uri = FileProvider.getUriForFile(this, "com.remote.cheques.photos", file)
                    photo = uri
                    camera.launch(uri)
                }
            }
            .setOnCancelListener { picked(emptyList()) }
            .show()
    }

    private fun pick(launch: () -> Unit) {
        picking = true
        try {
            launch()
        } catch (e: ActivityNotFoundException) {
            picked(emptyList())
        }
    }

    private fun picked(uris: List<Uri>) {
        picking = false
        fileCallback?.onReceiveValue(uris.toTypedArray())
        fileCallback = null
    }

    private fun reply(id: Int, error: String?, json: String) = runOnUiThread {
        if (!isDestroyed) web.evaluateJavascript("phoneReply($id,${JSONObject.quote(error ?: "")},$json)", null)
    }

    /** What the page may ask of the phone. Calls arrive on a WebView thread. */
    private inner class Bridge {

        /** The saved cheques, "" when there are none yet, or "error" if they cannot be decrypted. */
        @JavascriptInterface
        fun load(): String = try { cheques.read() ?: "" } catch (e: Exception) { "error" }

        @JavascriptInterface
        fun save(json: String): Boolean = runCatching { cheques.write(json) }.isSuccess

        @JavascriptInterface
        fun read(id: Int, jpegBase64: String) {
            worker.execute {
                try {
                    val key = runCatching { apiKey.read() }.getOrNull() ?: throw ChequeReader.Failure("no_key")
                    reply(id, null, reader.read(jpegBase64, key).toString())
                } catch (e: ChequeReader.Failure) {
                    reply(id, e.code, "null")
                } finally {
                    photoDir.listFiles()?.forEach { it.delete() }
                }
            }
        }

        @JavascriptInterface
        fun cancel() = reader.cancel()

        @JavascriptInterface
        fun export(id: Int, text: String) = runOnUiThread {
            csv = id to text
            pick { saveCsv.launch("cheques.csv") }
        }

        @JavascriptInterface
        fun key() = runOnUiThread { askKey() }
    }

    /** A native dialog, so that the key never passes through the page. */
    private fun askKey() {
        val saved = runCatching { apiKey.read() }.getOrNull() != null
        val input = EditText(this).apply {
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            importantForAutofill = View.IMPORTANT_FOR_AUTOFILL_NO
            hint = if (saved) getString(R.string.key_saved) else "sk-ant-…"
            textDirection = View.TEXT_DIRECTION_LTR
        }
        val builder = AlertDialog.Builder(this)
            .setTitle(R.string.key_title)
            .setMessage(R.string.key_message)
            .setView(input)
            .setPositiveButton(R.string.save, null)
            .setNegativeButton(R.string.cancel, null)
        if (saved) builder.setNeutralButton(R.string.remove) { _, _ -> apiKey.delete() }
        val dialog = builder.create()
        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val key = input.text.toString().trim()
                // Printable ASCII only: anything else is not a key and would break the request header.
                val ok = key.startsWith("sk-ant-") && key.all { it in '!'..'~' }
                if (ok && runCatching { apiKey.write(key) }.isSuccess) dialog.dismiss()
                else input.error = getString(R.string.key_bad)
            }
        }
        dialog.window?.setFlags(WindowManager.LayoutParams.FLAG_SECURE, WindowManager.LayoutParams.FLAG_SECURE)
        dialog.show()
    }

    private companion object {
        const val PAGE = "file:///android_asset/index.html"
        const val PICK_GRACE_MS = 3 * 60_000L
    }
}
