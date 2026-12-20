package az.glucose.speaker

import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/**
 * AI agent: valideynin səsli/yazılı qeydini Google Gemini ilə oxuyub
 * şəkər, insulin və yeməyə ayırır, karbohidratı təxmin edir.
 * Yalnız qeydin mətni göndərilir. Doza tövsiyəsi vermir.
 */
object Ai {

    private val MODELS = listOf("gemini-flash-latest", "gemini-2.5-flash", "gemini-2.0-flash")

    fun prompt(text: String, rapName: String, lngName: String, now: String) = """
Sən 1-ci tip diabetli 7 yaşlı uşağın ailə gündəliyi üçün qeydləri oxuyan köməkçisən. Valideynlər Azərbaycan dilində qısa, bəzən səhv yazılmış və ya səsdən mətnə çevrilmiş qeyd yazır. Qeydi oxu və YALNIZ JSON qaytar.
Qaydalar:
- Şəkər: "şəkər", "seker", "qlükoza", "ölçdük" yanındakı rəqəm. 30-dan böyükdürsə unit "mg", 2–33 arası onluq rəqəmdirsə unit "mmol".
- "vh", "vahid", "ed", "ədəd", "unit" = insulin vahidi. Qısa təsirli insulin: "$rapName". Uzun təsirli: "$lngName".
- İnsulin adları tez-tez səhv yazılır: "novrper", "novorapid", "novrapid", "novo", "nova", "humalog", "apidra", "fiasp", "aktrapid" və bənzərləri QISA təsirlidir; "lantus", "tresiba", "levemir", "toujeo", "basaglar" və bənzərləri UZUN təsirlidir. Adın yanındakı rəqəm vahid sayıdır ("novrper 4" = 4 vahid qısa).
- Növ deyilməyibsə və yemək və ya şəkər düzəlişi ilədirsə qısa təsirli say; "gecə", "uzun", "bazal" deyilibsə uzun təsirli.
- "free"/"fri" = kartof fri. "kola" = şəkərli kola ("zero"/"light" deyilməyibsə).
- Hər yeməyin karbohidratını qramla təxmin et. Miqdar yoxdursa 7 yaşlı uşaq porsiyası götür və amount-da "porsiya" yaz.
- İndiki vaxt $now. Qeyddə vaxt deyilibsə ("səhər 8-də", "saat 13:30") onu HH:MM yaz, yoxsa null.
- Heç vaxt doza tövsiyəsi vermə. Bilmədiyini null qoy.
Format: {"glucose":number|null,"unit":"mg"|"mmol"|null,"rapid":number|null,"long":number|null,"foods":[{"name":string,"amount":string,"carbs":number}],"time":string|null,"note":string}
Qeyd: ""${'"'}$text""${'"'}
""".trimIndent()

    /** Bloklayan çağırış — arxa plan axınında çağırın. Uğursuz olsa istisna atır. */
    fun parse(key: String, text: String, rapName: String, lngName: String, now: String): JSONObject {
        val body = JSONObject()
            .put("contents", JSONArray().put(JSONObject().put("role", "user")
                .put("parts", JSONArray().put(JSONObject().put("text", prompt(text, rapName, lngName, now))))))
            .put("generationConfig", JSONObject().put("responseMimeType", "application/json").put("temperature", 0.1))
            .toString()
        var last: Exception? = null
        for (model in MODELS) {
            try {
                val raw = post(model, key, body)
                val out = JSONObject(raw).getJSONArray("candidates").getJSONObject(0)
                    .getJSONObject("content").getJSONArray("parts").getJSONObject(0).getString("text")
                return JSONObject(out.trim().removePrefix("```json").removePrefix("```").removeSuffix("```").trim())
            } catch (e: NotFound) {
                last = e // bu model yoxdur — növbətini yoxla
            }
        }
        throw last ?: Exception("model tapılmadı")
    }

    private class NotFound(msg: String) : Exception(msg)

    private fun post(model: String, key: String, body: String): String {
        val url = URL(
            "https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent?key=" +
                URLEncoder.encode(key, "UTF-8")
        )
        val c = url.openConnection() as HttpURLConnection
        try {
            c.requestMethod = "POST"
            c.connectTimeout = 15_000
            c.readTimeout = 45_000
            c.doOutput = true
            c.setRequestProperty("Content-Type", "application/json; charset=utf-8")
            c.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            val code = c.responseCode
            val text = (if (code in 200..299) c.inputStream else c.errorStream)
                ?.bufferedReader(Charsets.UTF_8)?.use { it.readText() } ?: ""
            if (code == 404) throw NotFound("404 $model")
            if (code !in 200..299) {
                val msg = try {
                    JSONObject(text).getJSONObject("error").getString("message")
                } catch (e: Exception) { text.take(120) }
                throw Exception("$code: $msg")
            }
            return text
        } finally {
            c.disconnect()
        }
    }
}
