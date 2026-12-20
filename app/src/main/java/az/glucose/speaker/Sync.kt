package az.glucose.speaker

import android.content.Context
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import kotlin.concurrent.thread

/**
 * Sensor ölçülərini ailənin ortaq yaddaşına (Firebase Firestore) göndərir.
 * Firebase məlumatları saytdakı config.json-dan götürülür, ona görə tətbiqə
 * ayrıca heç nə yazmaq lazım deyil. İnternet yoxdursa, ölçülər telefonda
 * gözləyir və növbəti dəfə göndərilir.
 */
object Sync {
    const val SITE = "https://siracaliye9-dot.github.io/Seker-sesi/"
    private val lock = Any()
    @Volatile private var busy = false

    fun kick(ctx: Context) {
        if (busy) return
        val app = ctx.applicationContext
        thread {
            synchronized(lock) {
                busy = true
                try { run(app) } catch (e: Throwable) { } finally { busy = false }
            }
        }
    }

    private fun prefs(ctx: Context) = ctx.getSharedPreferences("sync", Context.MODE_PRIVATE)

    private fun run(ctx: Context) {
        val db = Db.get(ctx)
        var batch = db.unsynced(100)
        if (batch.isEmpty()) return
        val cfg = config(ctx) ?: return
        val apiKey = cfg.optString("apiKey")
        val project = cfg.optString("projectId")
        if (apiKey.isBlank() || apiKey.startsWith("YAZ") || project.isBlank()) return
        var token = token(ctx, apiKey) ?: return
        while (batch.isNotEmpty()) {
            for ((ts, mmol) in batch) {
                val body = JSONObject().put("fields", JSONObject()
                    .put("ts", JSONObject().put("integerValue", ts.toString()))
                    .put("mmol", JSONObject().put("doubleValue", mmol)))
                val url = "https://firestore.googleapis.com/v1/projects/$project/databases/(default)/documents/readings?documentId=$ts"
                var code = http("POST", url, body.toString(), "application/json", token).first
                if (code == 401 || code == 403) {
                    prefs(ctx).edit().remove("id_exp").apply()
                    token = token(ctx, apiKey) ?: return
                    code = http("POST", url, body.toString(), "application/json", token).first
                }
                if (code !in 200..299 && code != 409) return // 409 = artıq var
                db.markSynced(ts)
            }
            batch = db.unsynced(100)
        }
    }

    /** config.json saytdan götürülür və 6 saat yadda saxlanır. */
    private fun config(ctx: Context): JSONObject? {
        val p = prefs(ctx)
        val cached = p.getString("cfg", null)
        if (cached != null && System.currentTimeMillis() - p.getLong("cfg_at", 0) < 6 * 3_600_000L) {
            return JSONObject(cached)
        }
        val (code, text) = http("GET", SITE + "config.json?t=" + System.currentTimeMillis(), null, null, null)
        if (code == 200) {
            return try {
                JSONObject(text).also { p.edit().putString("cfg", text).putLong("cfg_at", System.currentTimeMillis()).apply() }
            } catch (e: Exception) { null }
        }
        return cached?.let { JSONObject(it) }
    }

    /** Anonim Firebase girişi: ilk dəfə hesab açır, sonra tokeni yeniləyir. */
    private fun token(ctx: Context, apiKey: String): String? {
        val p = prefs(ctx)
        val id = p.getString("id_token", null)
        if (id != null && System.currentTimeMillis() < p.getLong("id_exp", 0)) return id
        val refresh = p.getString("refresh", null)
        if (refresh != null) {
            val (code, text) = http(
                "POST", "https://securetoken.googleapis.com/v1/token?key=" + enc(apiKey),
                "grant_type=refresh_token&refresh_token=" + enc(refresh), "application/x-www-form-urlencoded", null
            )
            if (code == 200) {
                val o = JSONObject(text)
                save(ctx, o.getString("id_token"), o.getString("refresh_token"), o.optString("expires_in", "3600"))
                return o.getString("id_token")
            }
        }
        val (code, text) = http(
            "POST", "https://identitytoolkit.googleapis.com/v1/accounts:signUp?key=" + enc(apiKey),
            "{\"returnSecureToken\":true}", "application/json", null
        )
        if (code != 200) return null
        val o = JSONObject(text)
        save(ctx, o.getString("idToken"), o.getString("refreshToken"), o.optString("expiresIn", "3600"))
        return o.getString("idToken")
    }

    private fun save(ctx: Context, id: String, refresh: String, expiresIn: String) {
        val sec = expiresIn.toLongOrNull() ?: 3600L
        prefs(ctx).edit().putString("id_token", id).putString("refresh", refresh)
            .putLong("id_exp", System.currentTimeMillis() + (sec - 300) * 1000).apply()
    }

    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")

    private fun http(method: String, url: String, body: String?, type: String?, bearer: String?): Pair<Int, String> {
        val c = URL(url).openConnection() as HttpURLConnection
        return try {
            c.requestMethod = method
            c.connectTimeout = 15_000
            c.readTimeout = 20_000
            bearer?.let { c.setRequestProperty("Authorization", "Bearer $it") }
            if (body != null) {
                c.doOutput = true
                c.setRequestProperty("Content-Type", "$type; charset=utf-8")
                c.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            }
            val code = c.responseCode
            val text = (if (code in 200..299) c.inputStream else c.errorStream)
                ?.bufferedReader(Charsets.UTF_8)?.use { it.readText() } ?: ""
            code to text
        } catch (e: Exception) {
            -1 to (e.message ?: "")
        } finally {
            c.disconnect()
        }
    }
}
