package az.glucose.speaker

import android.annotation.SuppressLint
import android.content.ActivityNotFoundException
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Environment
import android.print.PrintAttributes
import android.print.PrintManager
import android.provider.MediaStore
import android.util.Base64
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognizerIntent
import android.webkit.JavascriptInterface
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.preference.PreferenceManager
import org.json.JSONObject

/**
 * Əsas ekran: ailənin ortaq gündəliyi (sayt) tətbiqin içində açılır.
 * Tətbiq sayta səsli qeyd, paylaşma və ayarlar üçün körpü verir.
 */
class MainActivity : AppCompatActivity() {

    private lateinit var web: WebView
    private val main = Handler(Looper.getMainLooper())

    private val voice = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { res ->
        val text = res.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
        js("onVoice", JSONObject.quote(text ?: ""))
    }

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        AppSettings.migrate(this)
        PreferenceManager.setDefaultValues(this, R.xml.preferences, false)
        supportActionBar?.hide()
        web = WebView(this)
        web.settings.javaScriptEnabled = true
        web.settings.domStorageEnabled = true
        web.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView, req: WebResourceRequest): Boolean {
                val u = req.url.toString()
                if (u.startsWith(Sync.SITE)) return false
                try { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(u))) } catch (e: Exception) { }
                return true
            }

            override fun onReceivedError(view: WebView, req: WebResourceRequest, err: WebResourceError) {
                if (req.isForMainFrame) {
                    view.loadDataWithBaseURL(
                        null,
                        "<html><body style='font:18px sans-serif;padding:24px;background:#0f1419;color:#eee'>" +
                            "<h2>İnternet yoxdur</h2><p>Gündəlik internetlə açılır. Sensor ölçüləri yenə də telefonda " +
                            "yadda saxlanır və internet gələndə göndəriləcək.</p>" +
                            "<p><a style='color:#ff6b8b' href='${Sync.SITE}'>Yenidən cəhd et</a></p></body></html>",
                        "text/html", "utf-8", null
                    )
                }
            }
        }
        web.addJavascriptInterface(Bridge(), "App")
        web.loadUrl(Sync.SITE)
        setContentView(web)
        Speaker.init(this)

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                web.evaluateJavascript("window.goBack?goBack():false") { r ->
                    if (r != "true") {
                        isEnabled = false
                        onBackPressedDispatcher.onBackPressed()
                        isEnabled = true
                    }
                }
            }
        })
    }

    override fun onResume() {
        super.onResume()
        KeepAliveService.start(this)
        KeepAliveService.rebindListenerIfNeeded(this)
        Sync.kick(this)
    }

    private fun js(fn: String, arg: String) = main.post {
        if (::web.isInitialized) web.evaluateJavascript("window.$fn&&$fn($arg)", null)
    }

    inner class Bridge {
        @JavascriptInterface
        fun voice() = main.post {
            val i = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE, "az-AZ")
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "az-AZ")
                .putExtra(RecognizerIntent.EXTRA_PROMPT, "Danışın: şəkər, insulin, yemək…")
            try {
                voice.launch(i)
            } catch (e: ActivityNotFoundException) {
                Toast.makeText(this@MainActivity, "Səs tanıma yoxdur — Google tətbiqini yeniləyin", Toast.LENGTH_LONG).show()
                js("onVoice", "\"\"")
            }
        }

        @JavascriptInterface
        fun share(text: String) = main.post {
            val i = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
            startActivity(Intent.createChooser(i, "Göndər"))
        }

        /** Həkim cədvəlini Android çap pəncərəsi ilə çap et və ya PDF kimi saxla. */
        @JavascriptInterface
        fun print(title: String) = main.post {
            val pm = getSystemService(Context.PRINT_SERVICE) as PrintManager
            pm.print(title, web.createPrintDocumentAdapter(title),
                PrintAttributes.Builder().setMediaSize(PrintAttributes.MediaSize.ISO_A4).build())
        }

        /** PNG şəkli Qalereyaya (Pictures/Şəkər Səsi) yazır. */
        @JavascriptInterface
        fun saveImage(base64: String, name: String) {
            try {
                val bytes = Base64.decode(base64, Base64.DEFAULT)
                if (Build.VERSION.SDK_INT >= 29) {
                    val v = ContentValues().apply {
                        put(MediaStore.Images.Media.DISPLAY_NAME, name)
                        put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                        put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/Şəkər Səsi")
                    }
                    val uri = contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, v) ?: return
                    contentResolver.openOutputStream(uri)?.use { it.write(bytes) }
                } else {
                    val dir = getExternalFilesDir(Environment.DIRECTORY_PICTURES) ?: return
                    java.io.File(dir, name).writeBytes(bytes)
                }
            } catch (e: Exception) {
                main.post { Toast.makeText(this@MainActivity, "Şəkli saxlamaq olmadı", Toast.LENGTH_LONG).show() }
            }
        }

        @JavascriptInterface
        fun openSettings() = main.post {
            startActivity(Intent(this@MainActivity, SettingsActivity::class.java))
        }
    }
}
