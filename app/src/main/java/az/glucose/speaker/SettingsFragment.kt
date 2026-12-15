package az.glucose.speaker

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.PowerManager
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.preference.SwitchPreferenceCompat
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

    private val notifPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (granted) context?.let { KeepAliveService.start(it) }
            refreshStatus()
        }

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
        click("battery") { requestBatteryExemption() }
        click("notif_perm") { requestNotificationPermission() }
        findPreference<SwitchPreferenceCompat>("keep_alive")?.setOnPreferenceChangeListener { _, v ->
            val ctx = requireContext()
            if (v == true) {
                // dəyər yalnız qayıtdıqdan sonra yazılır — xidməti bir az sonra başladırıq
                view?.post { KeepAliveService.start(ctx) }
            } else {
                KeepAliveService.stop(ctx)
            }
            true
        }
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
        firstRunPrompts()
    }

    /** İlk açılışda lazımi icazələri bir dəfə özü soruşur. */
    private fun firstRunPrompts() {
        val ctx = requireContext()
        val sp = ctx.getSharedPreferences("ui", Context.MODE_PRIVATE)
        if (Build.VERSION.SDK_INT >= 33 && !hasNotifPermission(ctx) && !sp.getBoolean("asked_notif", false)) {
            sp.edit().putBoolean("asked_notif", true).apply()
            notifPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
            return
        }
        if (!isBatteryExempt(ctx) && !sp.getBoolean("asked_battery", false)) {
            sp.edit().putBoolean("asked_battery", true).apply()
            requestBatteryExemption()
        }
    }

    private fun hasNotifPermission(ctx: Context) =
        Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED

    private fun isBatteryExempt(ctx: Context): Boolean {
        val pm = ctx.getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return true
        return pm.isIgnoringBatteryOptimizations(ctx.packageName)
    }

    private fun requestNotificationPermission() {
        val ctx = requireContext()
        if (hasNotifPermission(ctx)) {
            startSafe(
                Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                    .putExtra(Settings.EXTRA_APP_PACKAGE, ctx.packageName)
            )
        } else if (Build.VERSION.SDK_INT >= 33) {
            notifPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    @android.annotation.SuppressLint("BatteryLife")
    private fun requestBatteryExemption() {
        val ctx = requireContext()
        if (isBatteryExempt(ctx)) {
            startSafe(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
            return
        }
        try {
            startActivity(
                Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:" + ctx.packageName))
            )
        } catch (e: Exception) {
            startSafe(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
        }
    }

    private fun refreshStatus() {
        val ctx = context ?: return
        val granted = NotificationManagerCompat.getEnabledListenerPackages(ctx).contains(ctx.packageName)
        findPreference<Preference>("access")?.summary =
            if (granted) "✅ İcazə verilib"
            else "❌ İcazə yoxdur — toxunun və “Şəkər Səsi”ni aktiv edin"
        findPreference<Preference>("notif_perm")?.summary =
            if (hasNotifPermission(ctx)) "✅ İcazə verilib"
            else "❌ İcazə yoxdur — toxunun (daimi bildiriş üçün lazımdır)"
        findPreference<Preference>("battery")?.summary =
            if (isBatteryExempt(ctx)) "✅ Məhdudiyyət yoxdur — arxa planda işləyə bilər"
            else "❌ Sistem tətbiqi dayandıra bilər — toxunun və “İcazə ver” seçin"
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
