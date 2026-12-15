package az.glucose.speaker

import android.content.Context
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Son tutulan bildiriş və diaqnostika qeydləri (yalnız telefonda saxlanır). */
object Status {
    private const val SEP = "\u001e"
    private const val MAX_DEBUG = 20

    private fun p(ctx: Context) = ctx.getSharedPreferences("status", Context.MODE_PRIVATE)

    fun saveLast(ctx: Context, pkg: String, text: String, r: GlucoseParser.Reading?) {
        p(ctx).edit()
            .putString("last_pkg", pkg)
            .putString("last_text", text.take(300))
            .putFloat("last_mmol", r?.mmol?.toFloat() ?: -1f)
            .putLong("last_time", System.currentTimeMillis())
            .apply()
    }

    fun lastSummary(ctx: Context, s: AppSettings): String {
        val sp = p(ctx)
        val time = sp.getLong("last_time", 0L)
        if (time == 0L) return "Hələ SiBionics bildirişi tutulmayıb"
        val df = SimpleDateFormat("dd.MM HH:mm", Locale.getDefault())
        val mmol = sp.getFloat("last_mmol", -1f)
        val value = if (mmol > 0) {
            Announcer.formatValue(mmol.toDouble(), s) + if (s.unitMg) " mg/dL" else " mmol/L"
        } else "dəyər tapılmadı"
        return "${df.format(Date(time))} — $value\n${sp.getString("last_pkg", "")}\n“${sp.getString("last_text", "")}”"
    }

    /** Daimi bildiriş üçün qısa mətn: "6,8 mmol/L · 14:05" */
    fun shortValue(ctx: Context, s: AppSettings): String? {
        val sp = p(ctx)
        val time = sp.getLong("last_time", 0L)
        val mmol = sp.getFloat("last_mmol", -1f)
        if (time == 0L || mmol <= 0) return null
        val df = SimpleDateFormat("HH:mm", Locale.getDefault())
        val unit = if (s.unitMg) "mg/dL" else "mmol/L"
        return "${Announcer.formatValue(mmol.toDouble(), s)} $unit · ${df.format(Date(time))}"
    }

    fun addDebug(ctx: Context, pkg: String, text: String) {
        val df = SimpleDateFormat("HH:mm:ss", Locale.getDefault())
        val line = "${df.format(Date())}  $pkg\n${text.take(200)}"
        val list = debugLines(ctx).toMutableList()
        list.add(0, line)
        p(ctx).edit().putString("debug", list.take(MAX_DEBUG).joinToString(SEP)).apply()
    }

    fun debugLines(ctx: Context): List<String> =
        (p(ctx).getString("debug", "") ?: "").split(SEP).filter { it.isNotBlank() }

    fun clearDebug(ctx: Context) = p(ctx).edit().remove("debug").apply()
}
