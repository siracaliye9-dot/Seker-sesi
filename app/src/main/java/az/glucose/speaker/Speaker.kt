package az.glucose.speaker

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import java.util.Locale

/** TextToSpeech üzərində sadə örtük. */
object Speaker {
    private var tts: TextToSpeech? = null
    private var ready = false
    private var failed = false
    private var pending: (() -> Unit)? = null
    private var appCtx: Context? = null
    private var focusRequest: AudioFocusRequest? = null

    @Volatile
    var status: String = "Hazırlanır…"
        private set

    fun init(ctx: Context) {
        if (tts != null && !failed) return
        val app = ctx.applicationContext
        appCtx = app
        ready = false
        failed = false
        tts = TextToSpeech(app) { code ->
            if (code == TextToSpeech.SUCCESS) {
                ready = true
                status = "Hazırdır"
                tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) {}
                    override fun onDone(utteranceId: String?) = releaseFocus()
                    @Deprecated("Deprecated in Java")
                    override fun onError(utteranceId: String?) = releaseFocus()
                    override fun onError(utteranceId: String?, errorCode: Int) = releaseFocus()
                })
                pending?.invoke()
                pending = null
            } else {
                failed = true
                status = "Səs mühərriki başlamadı (telefonun TTS ayarlarını yoxlayın)"
            }
        }
    }

    fun speak(ctx: Context, text: String, s: AppSettings) {
        init(ctx)
        val action = { doSpeak(text, s) }
        if (ready) action() else pending = action
    }

    private fun doSpeak(text: String, s: AppSettings) {
        val t = tts ?: return
        applyLanguage(t, s.language)
        t.setSpeechRate(s.speechRate.toFloat())

        val attrs = AudioAttributes.Builder()
            .setUsage(
                if (s.alarmStream) AudioAttributes.USAGE_ALARM
                else AudioAttributes.USAGE_ASSISTANCE_NAVIGATION_GUIDANCE
            )
            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
            .build()
        t.setAudioAttributes(attrs)
        if (s.duck) requestFocus(attrs)

        val params = Bundle().apply {
            putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, s.volume())
        }
        t.speak(text, TextToSpeech.QUEUE_ADD, params, "glucose-${System.currentTimeMillis()}")
    }

    @Suppress("DEPRECATION")
    private fun applyLanguage(t: TextToSpeech, lang: String) {
        val candidates = when (lang) {
            "az" -> listOf(Locale("az", "AZ"), Locale("az"), Locale("tr", "TR"))
            "tr" -> listOf(Locale("tr", "TR"))
            "ru" -> listOf(Locale("ru", "RU"))
            "en" -> listOf(Locale.US)
            else -> emptyList()
        } + Locale.getDefault()

        for (l in candidates) {
            val r = try { t.setLanguage(l) } catch (e: Exception) { TextToSpeech.LANG_NOT_SUPPORTED }
            if (r >= TextToSpeech.LANG_AVAILABLE) {
                status = "Hazırdır — səs: ${l.getDisplayName(Locale.getDefault())}"
                return
            }
        }
        status = "Seçilmiş dil üçün səs yoxdur — standart səs işlədilir"
    }

    private fun requestFocus(attrs: AudioAttributes) {
        val am = appCtx?.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
        val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
            .setAudioAttributes(attrs)
            .build()
        focusRequest = req
        am.requestAudioFocus(req)
    }

    private fun releaseFocus() {
        val req = focusRequest ?: return
        if (tts?.isSpeaking == true) return
        val am = appCtx?.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
        am.abandonAudioFocusRequest(req)
        focusRequest = null
    }
}
