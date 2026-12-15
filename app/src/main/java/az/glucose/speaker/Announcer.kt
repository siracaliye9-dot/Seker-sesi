package az.glucose.speaker

import android.content.Context
import kotlin.math.roundToInt

/** Oxunuşa görə danışıb-danışmamağa qərar verir. */
object Announcer {
    enum class State { LOW, NORMAL, HIGH }

    /** Eyni bildirişin qısa müddətdə bir neçə dəfə yenilənməsi təkrar danışığa səbəb olmasın. */
    private const val MIN_GAP_MS = 20_000L

    fun handle(ctx: Context, s: AppSettings, r: GlucoseParser.Reading) {
        val display = if (s.unitMg) r.mmol * AppSettings.MG_PER_MMOL else r.mmol
        val state = when {
            display < s.low -> State.LOW
            display > s.high -> State.HIGH
            else -> State.NORMAL
        }

        val st = ctx.getSharedPreferences("announcer", Context.MODE_PRIVATE)
        val lastState = st.getString("state", null)
        val lastTime = st.getLong("time", 0L)
        val lastValue = st.getString("value", null)
        val now = System.currentTimeMillis()

        val shown = formatValue(r.mmol, s)
        val elapsed = now - lastTime
        val stateChanged = lastState != state.name
        val valueChanged = lastValue != shown
        val intervalPassed = elapsed >= (s.repeatMinutes * 60_000).toLong()
        // Yeni dəyər — dərhal; eyni dəyər — təkrar intervalı keçəndə
        val due = intervalPassed || ((valueChanged || stateChanged) && elapsed >= MIN_GAP_MS)
        val alertsOnly = s.mode == "out_of_range" || (s.isNight() && s.nightOnlyAlerts)

        val template: String? = when {
            state == State.LOW && (due || (stateChanged && lastState != null)) -> s.tplLow
            state == State.HIGH && (due || (stateChanged && lastState != null)) -> s.tplHigh
            state == State.NORMAL && !alertsOnly && due -> s.tplNormal
            state == State.NORMAL && alertsOnly && stateChanged && s.announceRecovery &&
                (lastState == State.LOW.name || lastState == State.HIGH.name) -> s.tplRecovery
            else -> null
        }

        if (template == null) {
            if (stateChanged && alertsOnly) st.edit().putString("state", state.name).apply()
            return
        }

        Speaker.speak(ctx, render(template, r.mmol, s), s)
        st.edit()
            .putString("state", state.name)
            .putString("value", shown)
            .putLong("time", now)
            .apply()
    }

    fun render(template: String, mmol: Double, s: AppSettings): String =
        template.replace("{value}", formatValue(mmol, s))
            .replace("{unit}", if (s.unitMg) "mg" else "mmol")

    fun formatValue(mmol: Double, s: AppSettings): String =
        if (s.unitMg) (mmol * AppSettings.MG_PER_MMOL).roundToInt().toString()
        else String.format(s.speechLocale, "%.1f", mmol)

    fun reset(ctx: Context) =
        ctx.getSharedPreferences("announcer", Context.MODE_PRIVATE).edit().clear().apply()

}
