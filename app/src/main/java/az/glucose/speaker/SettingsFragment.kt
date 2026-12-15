package az.glucose.speaker

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.text.InputType
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.core.app.NotificationManagerCompat
import androidx.preference.EditTextPreference
import androidx.preference.ListPreference
import androidx.preference.Preference
import androidx.preference.PreferenceFragmentCompat
import java.util.Locale
import kotlin.math.roundToInt

class SettingsFragment : PreferenceFragmentCompat() {

    override fun onCreatePreferences(savedInstanceState: Bundle?, rootKey: String?) {
        setPreferencesFromResource(R.xml.preferences, rootKey)

        for (key in listOf("low", "high", "repeat_min")) {
            findPreference<EditTextPreference>(key)?.apply {
                setOnBindEditTextListener {
                    it.inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL
                    it.setSelection(it.text.length)
                }
                setOnPreferenceChangeListener { _, v ->
                    val d = (v as? String)?.trim()?.replace(',', '.')?.toDoubleOrNull()
                    val ok = d != null && d > 0
                    if (!ok) toast("Düzgün rəqəm daxil edin")
                    ok
                }
            }
        }
        findPreference<EditTextPreference>("repeat_min")?.summaryProvider =
            Preference.SummaryProvider<EditTextPreference> { "${it.text} dəqiqədən bir təkrarlayır" }

        for (key in listOf("night_start", "night_end")) {
            findPreference<EditTextPreference>(key)?.apply {
                setOnBindEditTextListener {
                    it.inputType = InputType.TYPE_CLASS_DATETIME or InputType.TYPE_DATETIME_VARIATION_TIME
                }
                setOnPreferenceChangeListener { _, v ->
                    val ok = AppSettings.parseTime(v as? String ?: "") != null
                    if (!ok) toast("Vaxtı SS:DD formatında yazın, məs. 22:00")
                    ok
                }
            }
        }

        // Vahid dəyişəndə hədləri avtomatik çevir
        findPreference<ListPreference>("unit")?.setOnPreferenceChangeListener { _, v ->
            val toMg = v == "mgdl"
            if (toMg != AppSettings(requireContext()).unitMg) {
                for (key in listOf("low", "high")) {
                    val p = findPreference<EditTextPreference>(key) ?: continue
                    val cur = p.text?.trim()?.replace(',', '.')?.toDoubleOrNull() ?: continue
                    p.text = if (toMg) (cur * AppSettings.MG_PER_MMOL).roundToInt().toString()
                    else String.format(Locale.US, "%.1f", cur / AppSettings.MG_PER_MMOL)
                }
            }
            true
        }

        // Ayar dəyişəndə növbəti oxunuş dərhal qiymətləndirilsin
        for (key in listOf("mode", "low", "high")) {
            val pref = findPreference<Preference>(key) ?: continue
            val old = pref.onPreferenceChangeListener
            pref.setOnPreferenceChangeListener { p, v ->
                val ok = old?.onPreferenceChange(p, v) ?: true
                if (ok) Announcer.reset(requireContext())
                ok
            }
        }

        click("access") { startSafe(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) }
        click("last") { refreshStatus() }
        click("test") { testSpeak() }
        click("tts_settings") { startSafe(Intent("com.android.settings.TTS_SETTINGS")) }
        click("battery") { startSafe(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)) }
        click("app_info") {
            startSafe(
                Intent(
                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.parse("package:" + requireContext().packageName)
                )
            )
        }
        click("debug_show") { showDebug() }
    }

    override fun onResume() {
        super.onResume()
        refreshStatus()
    }

    private fun refreshStatus() {
        val ctx = context ?: return
        val granted = NotificationManagerCompat.getEnabledListenerPackages(ctx).contains(ctx.packageName)
        findPreference<Preference>("access")?.summary =
            if (granted) "✅ İcazə verilib"
            else "❌ İcazə yoxdur — toxunun və “Şəkər Səsi”ni aktiv edin"
        findPreference<Preference>("last")?.summary = Status.lastSummary(ctx, AppSettings(ctx))
        findPreference<Preference>("test")?.summary = "Səs mühərriki: ${Speaker.status}"
    }

    private fun testSpeak() {
        val ctx = requireContext()
        val s = AppSettings(ctx)
        val text = Announcer.render(s.tplLow, 3.4, s)
        Speaker.speak(ctx, text, s)
        toast(if (s.isNight()) "Gecə rejimi: səs ${s.nightVolume}%\n$text" else text)
        view?.postDelayed({ refreshStatus() }, 1500)
    }

    private fun showDebug() {
        val ctx = requireContext()
        val lines = Status.debugLines(ctx)
        val msg = if (lines.isEmpty())
            "Siyahı boşdur.\n\n“Bütün bildirişləri qeyd et” seçimini aktiv edin, SiBionics bildirişi gələnə qədər gözləyin və yenidən baxın."
        else lines.joinToString("\n\n")
        AlertDialog.Builder(ctx)
            .setTitle("Son bildirişlər")
            .setMessage(msg)
            .setPositiveButton("Bağla", null)
            .setNeutralButton("Təmizlə") { _, _ -> Status.clearDebug(ctx) }
            .show()
    }

    private fun click(key: String, action: () -> Unit) {
        findPreference<Preference>(key)?.setOnPreferenceClickListener { action(); true }
    }

    private fun startSafe(intent: Intent) {
        try {
            startActivity(intent)
        } catch (e: Exception) {
            toast("Bu ekran telefonunuzda açılmadı")
        }
    }

    private fun toast(msg: String) = Toast.makeText(requireContext(), msg, Toast.LENGTH_LONG).show()
}
