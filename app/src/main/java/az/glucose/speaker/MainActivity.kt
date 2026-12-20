package az.glucose.speaker

import android.annotation.SuppressLint
import android.content.ActivityNotFoundException
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognizerIntent
import android.webkit.JavascriptInterface
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.NotificationManagerCompat
import androidx.preference.PreferenceManager
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.concurrent.thread

/** Əsas ekran: gündəlik, səsli qeyd, AI agent və hesabat (assets/gundelik.html). */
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
        web.webViewClient = WebViewClient()
        web.addJavascriptInterface(Bridge(), "App")
        web.loadUrl("file:///android_asset/gundelik.html")
        setContentView(web)
        Speaker.init(this)

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                web.evaluateJavascript("window.goBack&&goBack()") { r ->
                    if (r != "true") { isEnabled = false; onBackPressedDispatcher.onBackPressed() }
                }
            }
        })
    }

    override fun onResume() {
        super.onResume()
        KeepAliveService.start(this)
        KeepAliveService.rebindListenerIfNeeded(this)
        js("refresh")
    }

    private fun js(fn: String, vararg args: String) = main.post {
        if (::web.isInitialized) web.evaluateJavascript("window.$fn&&$fn(${args.joinToString(",")})", null)
    }

    private fun prefs() = PreferenceManager.getDefaultSharedPreferences(this)

    inner class Bridge {
        @JavascriptInterface
        fun data(days: Int): String {
            val s = AppSettings(this@MainActivity)
            val p = prefs()
            return Db.get(this@MainActivity).dump(days.coerceIn(1, 400))
                .put("settings", JSONObject()
                    .put("unitMg", s.unitMg)
                    .put("low", s.low).put("high", s.high)
                    .put("rap", p.getString("rap_name", "") ?: "")
                    .put("lng", p.getString("lng_name", "") ?: "")
                    .put("hasKey", !p.getString("ai_key", "").isNullOrBlank())
                    .put("listener", NotificationManagerCompat.getEnabledListenerPackages(this@MainActivity)
                        .contains(packageName)))
                .toString()
        }

        @JavascriptInterface
        fun saveEntry(json: String): Boolean = try {
            Db.get(this@MainActivity).saveEntry(JSONObject(json)); true
        } catch (e: Exception) { false }

        @JavascriptInterface
        fun deleteEntry(id: String) = Db.get(this@MainActivity).deleteEntry(id)

        @JavascriptInterface
        fun deleteReading(ts: String) { ts.toLongOrNull()?.let { Db.get(this@MainActivity).deleteReading(it) } }

        @JavascriptInterface
        fun saveJournal(json: String) {
            val o = JSONObject(json)
            prefs().edit()
                .putString("rap_name", o.optString("rap").trim())
                .putString("lng_name", o.optString("lng").trim())
                .apply {
                    if (o.has("key")) putString("ai_key", o.optString("key").trim())
                }
                .apply()
        }

        /** AI ilə oxu. Nəticə JS-də onParsed(obj) və ya onParseError(mesaj) ilə gəlir. */
        @JavascriptInterface
        fun parse(text: String) {
            val p = prefs()
            val key = p.getString("ai_key", "") ?: ""
            if (key.isBlank()) { js("onParseError", JSONObject.quote("nokey")); return }
            val rap = p.getString("rap_name", "").orEmpty().ifBlank { "NovoRapid" }
            val lng = p.getString("lng_name", "").orEmpty().ifBlank { "Tresiba" }
            val now = SimpleDateFormat("HH:mm", Locale.US).format(Date())
            thread {
                try {
                    val r = Ai.parse(key, text, rap, lng, now)
                    js("onParsed", r.toString())
                } catch (e: Exception) {
                    js("onParseError", JSONObject.quote(e.message ?: "xəta"))
                }
            }
        }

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
                Toast.makeText(this@MainActivity, "Telefonda səs tanıma yoxdur — Google tətbiqini yeniləyin", Toast.LENGTH_LONG).show()
                js("onVoice", "\"\"")
            }
        }

        @JavascriptInterface
        fun share(text: String) = main.post {
            val i = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
            startActivity(Intent.createChooser(i, "Hesabatı göndər"))
        }

        @JavascriptInterface
        fun openSettings() = main.post {
            startActivity(Intent(this@MainActivity, SettingsActivity::class.java))
        }
    }
}
