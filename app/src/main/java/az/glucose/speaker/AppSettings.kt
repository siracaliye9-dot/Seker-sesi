package az.glucose.speaker

import android.content.Context
import android.content.SharedPreferences
import androidx.preference.PreferenceManager
import java.util.Calendar
import java.util.Locale

/** Bütün istifadəçi ayarlarına tək giriş nöqtəsi. */
class AppSettings(context: Context) {
    private val p: SharedPreferences = PreferenceManager.getDefaultSharedPreferences(context)

    val enabled get() = p.getBoolean("enabled", true)
    val mode get() = p.getString("mode", "always") ?: "always"
    val unitMg get() = p.getString("unit", "mmol") == "mgdl"
    val low get() = num("low", if (unitMg) 70.0 else 3.9)
    val high get() = num("high", if (unitMg) 180.0 else 10.0)
    val repeatMinutes get() = num("repeat_min", 5.0)
    val announceRecovery get() = p.getBoolean("announce_recovery", true)

    val nightEnabled get() = p.getBoolean("night_enabled", true)
    val nightStart get() = p.getString("night_start", "22:00") ?: "22:00"
    val nightEnd get() = p.getString("night_end", "07:00") ?: "07:00"
    val nightVolume get() = p.getInt("night_volume", 30)
    val nightOnlyAlerts get() = p.getBoolean("night_only_alerts", false)

    val language get() = p.getString("language", "az") ?: "az"
    val speechRate get() = num("speech_rate", 1.0)
    val alarmStream get() = p.getBoolean("alarm_stream", false)
    val duck get() = p.getBoolean("duck", true)
    val tplLow get() = str("tpl_low", "Diqqət! Şəkər aşağıdır: {value}")
    val tplHigh get() = str("tpl_high", "Diqqət! Şəkər yüksəkdir: {value}")
    val tplNormal get() = str("tpl_normal", "Şəkər {value}")
    val tplRecovery get() = str("tpl_recovery", "Şəkər normala qayıtdı: {value}")

    val keepAlive get() = p.getBoolean("keep_alive", true)

    val debugAll get() = p.getBoolean("debug_all", false)

    val sourcePackages: List<String>
        get() = (p.getString("source_packages", "") ?: "")
            .split(',', ';', ' ', '\n').map { it.trim() }.filter { it.isNotEmpty() }

    fun matchesSource(pkg: String): Boolean {
        val list = sourcePackages
        if (list.isNotEmpty()) return pkg in list
        val l = pkg.lowercase(Locale.ROOT)
        return AUTO_KEYWORDS.any { l.contains(it) }
    }

    fun isNight(now: Calendar = Calendar.getInstance()): Boolean {
        if (!nightEnabled) return false
        val s = parseTime(nightStart) ?: return false
        val e = parseTime(nightEnd) ?: return false
        val m = now.get(Calendar.HOUR_OF_DAY) * 60 + now.get(Calendar.MINUTE)
        return if (s <= e) m in s until e else (m >= s || m < e)
    }

    /** TTS üçün nisbi səs səviyyəsi 0..1 */
    fun volume(): Float = if (isNight()) nightVolume.coerceIn(0, 100) / 100f else 1f

    val speechLocale: Locale get() = localeFor(language)

    private fun num(key: String, def: Double): Double =
        p.getString(key, null)?.trim()?.replace(',', '.')?.toDoubleOrNull() ?: def

    private fun str(key: String, def: String): String =
        p.getString(key, null)?.takeIf { it.isNotBlank() } ?: def

    companion object {
        private const val PREFS_VERSION = 2

        /**
         * Köhnə versiyadan yeniləyəndə istifadəçinin istəyinə uyğun yeni standartları tətbiq edir:
         * hər dəyəri desin, gecə də normal dəyərləri desin.
         */
        fun migrate(context: Context) {
            val p = PreferenceManager.getDefaultSharedPreferences(context)
            val v = p.getInt("prefs_version", 0)
            if (v >= PREFS_VERSION) return
            val e = p.edit()
            if (v < 2) {
                e.putString("mode", "always")
                e.putBoolean("night_only_alerts", false)
            }
            e.putInt("prefs_version", PREFS_VERSION).apply()
        }

        const val MG_PER_MMOL = 18.0182
        val AUTO_KEYWORDS = listOf("sibionic", "sisensing")

        fun parseTime(s: String): Int? {
            val m = Regex("""^\s*(\d{1,2})[:.](\d{2})\s*$""").find(s) ?: return null
            val h = m.groupValues[1].toInt()
            val mi = m.groupValues[2].toInt()
            if (h > 23 || mi > 59) return null
            return h * 60 + mi
        }

        @Suppress("DEPRECATION")
        fun localeFor(lang: String): Locale = when (lang) {
            "az" -> Locale("az", "AZ")
            "tr" -> Locale("tr", "TR")
            "ru" -> Locale("ru", "RU")
            "en" -> Locale.US
            else -> Locale.getDefault()
        }
    }
}
