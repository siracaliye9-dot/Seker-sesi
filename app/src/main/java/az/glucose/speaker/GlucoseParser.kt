package az.glucose.speaker

/** Bildiriş mətnindən qlükoza dəyərini çıxarır. Nəticə həmişə mmol/L-dədir. */
object GlucoseParser {

    data class Reading(val mmol: Double)

    // "6.8 mmol/L", "6,8mmol", "123 mg/dL"
    private val withUnit = Regex(
        """(?<![\d.,])(\d{1,3}(?:[.,]\d{1,2})?)\s*(mmol|mg)""",
        RegexOption.IGNORE_CASE
    )

    // Vahidsiz onluq ədəd: "6.8", "6,8↑". Saat (14:05), tarix (15.12.2026) və faizlər istisna.
    private val decimal = Regex("""(?<![\d.,:/])(\d{1,2}[.,]\d)(?![\d:/%.,])""")

    // Vahidsiz tam ədəd (yalnız mg/dL seçilibsə): "123"
    private val integer = Regex("""(?<![\d.,:/])(\d{2,3})(?![\d.,:/%])""")

    fun parse(text: String, preferMg: Boolean): Reading? {
        if (text.isBlank()) return null

        withUnit.find(text)?.let { m ->
            val v = num(m.groupValues[1]) ?: return@let
            val isMg = m.groupValues[2].lowercase().startsWith("mg")
            make(v, isMg)?.let { return it }
        }

        if (preferMg) {
            for (m in integer.findAll(text)) {
                val v = num(m.groupValues[1]) ?: continue
                if (v in 30.0..600.0) return make(v, true)
            }
        }

        for (m in decimal.findAll(text)) {
            val v = num(m.groupValues[1]) ?: continue
            if (v in 1.0..33.3) return Reading(v)
        }
        return null
    }

    private fun make(v: Double, isMg: Boolean): Reading? {
        val mmol = if (isMg) v / AppSettings.MG_PER_MMOL else v
        return if (mmol in 1.0..33.3) Reading(mmol) else null
    }

    private fun num(s: String) = s.replace(',', '.').toDoubleOrNull()
}
