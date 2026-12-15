package az.glucose.speaker

import android.content.Context
import kotlin.math.roundToInt

/** Oxunuşa görə danışıb-danışmamağa qərar verir. */
object Announcer {
    enum class State { LOW, NORMAL, HIGH }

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
        val now = System.currentTimeMillis()

        val stateChanged = lastState != state.name
        val intervalPassed = now - lastTime >= (s.repeatMinutes * 60_000).toLong()
        val alertsOnly = s.mode == "out_of_range" || (s.isNight() && s.nightOnlyAlerts)

        val template: String? = when {
            state == State.LOW && (stateChanged || intervalPassed) -> s.tplLow
            state == State.HIGH && (stateChanged || intervalPassed) -> s.tplHigh
            state == State.NORMAL && !alertsOnly && (stateChanged || intervalPassed) -> s.tplNormal
            state == State.NORMAL && stateChanged && s.announceRecovery &&
                (lastState == State.LOW.name || lastState == State.HIGH.name) -> s.tplRecovery
            else -> null
        }

        if (template == null) {
            if (stateChanged) st.edit().putString("state", state.name).apply()
            return
        }

        Speaker.speak(ctx, render(template, r.mmol, s), s)
        st.edit().putString("state", state.name).putLong("time", now).apply()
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
